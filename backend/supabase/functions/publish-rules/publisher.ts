// What the publisher does, without Supabase: the Store interface hides the database and
// bucket so this runs the same in tests (in-memory store) and in the Edge Function.
//
// Every publish: build the new rules, run the phone's update checks, sign, then write
//   rules/v<N>/rules.json            the signed file (never changed again)
//   rules/manifest.json              {"version", "rules", "signature", "sha256"}: written last
// Phones read manifest.json, download the file it names and check the signature themselves.

import {
  applyChanges, type Change, checkChanges, contentProblems, keywordCount, parseRules, type RuleSet,
  sha256Hex, signRawBase64, toV2Json,
} from "../_shared/rules.ts";

export interface Blocklist { domains: string[]; senders: string[] }

export interface VersionRow {
  version: number;
  file_path: string;
  sha256: string;
  signature: string;
  keyword_count: number;
  category_count: number;
  proposal_id: string | null;
  notes: string;
  published_by: string | null;
}

export interface Store {
  latestVersion(): Promise<VersionRow | null>;
  version(version: number): Promise<VersionRow | null>;
  readFile(path: string): Promise<Uint8Array<ArrayBuffer>>;
  writeFile(path: string, bytes: Uint8Array<ArrayBuffer>, contentType: string, cacheControl: string): Promise<void>;
  insertVersion(row: VersionRow): Promise<void>; // must fail if the version already exists
  proposal(id: string): Promise<{ id: string; slug: string; status: string; changes: unknown } | null>;
  markProposalPublished(id: string, version: number, userId: string | null): Promise<void>;
  liveBlocklist(): Promise<Blocklist>;
  setBlocklist(add: Blocklist, remove: Blocklist, userId: string | null): Promise<void>;
}

export type Request =
  | { action: "bootstrap"; rules: string }
  | { action: "publish"; proposal_id: string }
  | { action: "rollback"; version: number }
  | { action: "daily" };

export type Result =
  | { ok: true; version: number; changed: true; manifest: Manifest }
  | { ok: true; changed: false; message: string }
  | { ok: false; status: number; reasons: string[] };

export interface Manifest { version: number; rules: string; signature: string; sha256: string }

export const MANIFEST_PATH = "manifest.json";
export const versionPath = (v: number) => `v${v}/rules.json`;

const sorted = (b: Blocklist): Blocklist => ({
  domains: [...new Set(b.domains)].sort(),
  senders: [...new Set(b.senders)].sort(),
});
const sameBlocklist = (a: Blocklist, b: Blocklist) => JSON.stringify(sorted(a)) === JSON.stringify(sorted(b));
const refuse = (status: number, ...reasons: string[]): Result => ({ ok: false, status, reasons });
const decode = (b: Uint8Array) => new TextDecoder().decode(b);

export async function handle(
  req: Request,
  store: Store,
  signingKey: CryptoKey,
  userId: string | null,
  now: Date,
  verify?: (bytes: Uint8Array<ArrayBuffer>, signature: string) => Promise<boolean>,
): Promise<Result> {
  const latest = await store.latestVersion();
  const current = latest ? parseRules(decode(await store.readFile(latest.file_path))) : null;
  const live = await store.liveBlocklist();

  let next: RuleSet;
  let proposalId: string | null = null;
  let notes = "";
  let blocklistAdd: Blocklist = { domains: [], senders: [] };
  let blocklistRemove: Blocklist = { domains: [], senders: [] };

  switch (req.action) {
    case "bootstrap": {
      if (current) return refuse(409, "Rules are already published: bootstrap is only for the first version");
      try {
        next = parseRules(req.rules);
      } catch (e) {
        return refuse(400, `The rules file could not be read: ${(e as Error).message}`);
      }
      next = { ...next, blocklist: sorted(live) };
      notes = "First published version (the rules bundled in the app)";
      break;
    }
    case "publish": {
      if (!current) return refuse(409, "Nothing is published yet: bootstrap first");
      const p = await store.proposal(req.proposal_id);
      if (!p) return refuse(404, "No such proposal");
      if (p.status !== "approved") return refuse(409, `The proposal is '${p.status}', not 'approved'`);
      let changes: Change[];
      try {
        changes = checkChanges(p.changes);
      } catch (e) {
        return refuse(400, `The proposal could not be read: ${(e as Error).message}`);
      }
      // Blocklist changes go into the database (it holds the blocklist); the rest into the rules.
      for (const c of changes) {
        if (c.op === "blocklist_add") {
          blocklistAdd.domains.push(...(c.domains ?? []).map((d) => d.trim().toLowerCase()));
          blocklistAdd.senders.push(...(c.senders ?? []).map((s) => s.trim().toLowerCase()));
        } else if (c.op === "blocklist_remove") {
          blocklistRemove.domains.push(...(c.domains ?? []).map((d) => d.trim().toLowerCase()));
          blocklistRemove.senders.push(...(c.senders ?? []).map((s) => s.trim().toLowerCase()));
        }
      }
      blocklistAdd = sorted(blocklistAdd);
      blocklistRemove = sorted(blocklistRemove);
      try {
        next = applyChanges(current, changes.filter((c) => c.op !== "blocklist_add" && c.op !== "blocklist_remove"));
      } catch (e) {
        return refuse(400, `The proposal does not fit the current rules: ${(e as Error).message}`);
      }
      const removed = (list: string[], gone: string[]) => list.filter((x) => !gone.includes(x));
      next = {
        ...next,
        blocklist: sorted({
          domains: removed([...live.domains, ...blocklistAdd.domains], blocklistRemove.domains),
          senders: removed([...live.senders, ...blocklistAdd.senders], blocklistRemove.senders),
        }),
      };
      proposalId = p.id;
      notes = `Proposal ${p.slug}`;
      break;
    }
    case "rollback": {
      if (!current || !latest) return refuse(409, "Nothing is published yet");
      const old = await store.version(req.version);
      if (!old) return refuse(404, `No published version ${req.version}`);
      // The old rules again, under a new version number, with today's live blocklist.
      next = { ...parseRules(decode(await store.readFile(old.file_path))), blocklist: sorted(live) };
      notes = `Rollback to version ${req.version}`;
      break;
    }
    case "daily": {
      if (!current) return { ok: true, changed: false, message: "Nothing is published yet" };
      if (sameBlocklist(current.blocklist, live)) return { ok: true, changed: false, message: "Blocklist unchanged" };
      next = { ...current, blocklist: sorted(live) };
      notes = "Daily blocklist update";
      break;
    }
    default:
      return refuse(400, "Unknown action");
  }

  if (current) next = { ...next, version: current.version + 1 };
  next = { ...next, publishedAt: now.toISOString().replace(/\.\d{3}Z$/, "Z") };

  const problems = contentProblems(next, current);
  if (problems.length) return refuse(422, ...problems);

  const bytes = new TextEncoder().encode(toV2Json(next));
  const signature = await signRawBase64(bytes, signingKey);
  if (verify && !(await verify(bytes, signature))) {
    return refuse(500, "The signing key does not match the public key in the app: nothing was published");
  }
  const sha256 = await sha256Hex(bytes);
  const path = versionPath(next.version);

  // Order matters: the versioned file first, then the version row (stops two publishes
  // taking the same number), then the database blocklist, and the manifest last.
  await store.writeFile(path, bytes, "application/json", "public, max-age=31536000, immutable");
  await store.insertVersion({
    version: next.version,
    file_path: path,
    sha256,
    signature,
    keyword_count: keywordCount(next),
    category_count: next.categories.length,
    proposal_id: proposalId,
    notes,
    published_by: userId,
  });
  if (blocklistAdd.domains.length || blocklistAdd.senders.length || blocklistRemove.domains.length || blocklistRemove.senders.length) {
    await store.setBlocklist(blocklistAdd, blocklistRemove, userId);
  }
  const manifest: Manifest = { version: next.version, rules: path, signature, sha256 };
  await store.writeFile(MANIFEST_PATH, new TextEncoder().encode(JSON.stringify(manifest, null, 2) + "\n"),
    "application/json", "public, max-age=60");
  if (proposalId) await store.markProposalPublished(proposalId, next.version, userId);
  return { ok: true, changed: true, version: next.version, manifest };
}
