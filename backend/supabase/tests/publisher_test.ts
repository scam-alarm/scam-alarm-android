// Run: deno test backend/supabase/tests/   (from the repo root)
import { assert, assertEquals, assertMatch } from "jsr:@std/assert@1";
import {
  applyChanges, checkChanges, contentProblems, parseRules, signRawBase64, toV2Json,
} from "../functions/_shared/rules.ts";
import { type Blocklist, handle, MANIFEST_PATH, type Store, type VersionRow } from "../functions/publish-rules/publisher.ts";

const bundledText = await Deno.readTextFile(new URL("../../../core/src/main/resources/scam_rules_v2.json", import.meta.url));
// The bundled rules' own version: every version below counts from it.
const B = parseRules(bundledText).version;
const pair = await crypto.subtle.generateKey({ name: "ECDSA", namedCurve: "P-256" }, false, ["sign", "verify"]);
const verify = (bytes: Uint8Array<ArrayBuffer>, sig: string) =>
  crypto.subtle.verify({ name: "ECDSA", hash: "SHA-256" }, pair.publicKey, Uint8Array.from(atob(sig), (c) => c.charCodeAt(0)), bytes);
const now = new Date("2026-12-10T09:30:00.123Z");
const decode = (b: Uint8Array) => new TextDecoder().decode(b);

class MemoryStore implements Store {
  files = new Map<string, Uint8Array<ArrayBuffer>>();
  writes: string[] = [];
  versions: VersionRow[] = [];
  proposals = new Map<string, { id: string; slug: string; status: string; changes: unknown }>();
  blocklist = new Map<string, "live" | "removed" | "pending">(); // "domain:x" -> status

  latestVersion() { return Promise.resolve(this.versions.at(-1) ?? null); }
  version(v: number) { return Promise.resolve(this.versions.find((r) => r.version === v) ?? null); }
  readFile(p: string) { return Promise.resolve(this.files.get(p)!); }
  writeFile(p: string, b: Uint8Array<ArrayBuffer>) { this.files.set(p, b); this.writes.push(p); return Promise.resolve(); }
  insertVersion(row: VersionRow) {
    if (this.versions.some((r) => r.version === row.version)) throw new Error("duplicate version");
    this.versions.push(row);
    return Promise.resolve();
  }
  proposal(id: string) { return Promise.resolve(this.proposals.get(id) ?? null); }
  markProposalPublished(id: string) { this.proposals.get(id)!.status = "published"; return Promise.resolve(); }
  liveBlocklist(): Promise<Blocklist> {
    const live = [...this.blocklist].filter(([, s]) => s === "live").map(([k]) => k.split(":"));
    return Promise.resolve({
      domains: live.filter(([k]) => k === "domain").map(([, v]) => v),
      senders: live.filter(([k]) => k === "sender").map(([, v]) => v),
    });
  }
  setBlocklist(add: Blocklist, remove: Blocklist) {
    add.domains.forEach((d) => this.blocklist.set(`domain:${d}`, "live"));
    add.senders.forEach((s) => this.blocklist.set(`sender:${s}`, "live"));
    remove.domains.forEach((d) => this.blocklist.set(`domain:${d}`, "removed"));
    remove.senders.forEach((s) => this.blocklist.set(`sender:${s}`, "removed"));
    return Promise.resolve();
  }
  manifest() { return JSON.parse(decode(this.files.get(MANIFEST_PATH)!)); }
  published() { return parseRules(decode(this.files.get(this.manifest().rules)!)); }
}

async function bootstrapped() {
  const s = new MemoryStore();
  const r = await handle({ action: "bootstrap", rules: bundledText }, s, pair.privateKey, "jon", now, verify);
  assert(r.ok && r.changed, JSON.stringify(r));
  return s;
}

Deno.test("reading and writing the bundled rules gives the same bytes as Kotlin wrote", () => {
  assertEquals(toV2Json(parseRules(bundledText)), bundledText);
});

Deno.test("bootstrap publishes the bundled rules at their own version with a valid signature", async () => {
  const s = await bootstrapped();
  const m = s.manifest();
  assertEquals(m.version, B);
  assertEquals(m.rules, `v${B}/rules.json`);
  assert(await verify(s.files.get(`v${B}/rules.json`)!, m.signature));
  assertEquals(s.published().publishedAt, "2026-12-10T09:30:00Z");
  assertEquals(s.writes.at(-1), MANIFEST_PATH); // manifest last
});

Deno.test("bootstrap is refused once rules exist", async () => {
  const s = await bootstrapped();
  const r = await handle({ action: "bootstrap", rules: bundledText }, s, pair.privateKey, "jon", now, verify);
  assertEquals(r.ok, false);
});

Deno.test("an approved proposal is published as the next version and marked published", async () => {
  const s = await bootstrapped();
  s.proposals.set("p1", { id: "p1", slug: "steam", status: "approved", changes: [
    { op: "add_keywords", category: "gift_card_scam", keywords: ["Steam Card Codes"] },
    { op: "blocklist_add", domains: ["Bad.Example"], senders: [] },
  ] });
  const r = await handle({ action: "publish", proposal_id: "p1" }, s, pair.privateKey, "jon", now, verify);
  assert(r.ok && r.changed);
  assertEquals(s.manifest().version, B + 1);
  const rules = s.published();
  assert(rules.categories.find((c) => c.id === "gift_card_scam")!.keywords.includes("steam card codes"));
  assertEquals(rules.blocklist.domains, ["bad.example"]);
  assertEquals(s.blocklist.get("domain:bad.example"), "live");
  assertEquals(s.proposals.get("p1")!.status, "published");
  assertEquals(s.versions.at(-1)!.proposal_id, "p1");
});

Deno.test("proposals that are not approved are refused", async () => {
  const s = await bootstrapped();
  s.proposals.set("p2", { id: "p2", slug: "x", status: "pending", changes: [] });
  const r = await handle({ action: "publish", proposal_id: "p2" }, s, pair.privateKey, "jon", now, verify);
  assertEquals(r.ok, false);
  assertEquals(s.manifest().version, B);
});

Deno.test("a proposal failing the update checks publishes nothing", async () => {
  const s = await bootstrapped();
  const writes = s.writes.length;
  s.proposals.set("p3", { id: "p3", slug: "bad", status: "approved", changes: [
    { op: "set_weight", category: "gift_card_scam", weight: 500 },
    { op: "blocklist_add", domains: ["never.example"] },
  ] });
  const r = await handle({ action: "publish", proposal_id: "p3" }, s, pair.privateKey, "jon", now, verify);
  assert(!r.ok);
  assertEquals(r.status, 422);
  assertMatch(r.reasons.join(), /weight 500/);
  assertEquals(s.writes.length, writes);
  assertEquals(s.blocklist.has("domain:never.example"), false);
  assertEquals(s.proposals.get("p3")!.status, "approved");
});

Deno.test("a proposal that does not fit is refused with a reason", async () => {
  const s = await bootstrapped();
  s.proposals.set("p4", { id: "p4", slug: "nope", status: "approved", changes: [{ op: "set_weight", category: "nope", weight: 5 }] });
  const r = await handle({ action: "publish", proposal_id: "p4" }, s, pair.privateKey, "jon", now, verify);
  assert(!r.ok);
  assertMatch(r.reasons[0], /No category 'nope'/);
});

Deno.test("rollback republishes an old version's rules as a new version with today's blocklist", async () => {
  const s = await bootstrapped();
  s.proposals.set("p1", { id: "p1", slug: "w", status: "approved", changes: [{ op: "set_weight", category: "urgency_tactics", weight: 30 }] });
  await handle({ action: "publish", proposal_id: "p1" }, s, pair.privateKey, "jon", now, verify);
  s.blocklist.set("domain:feed.example", "live");
  const r = await handle({ action: "rollback", version: B }, s, pair.privateKey, "jon", now, verify);
  assert(r.ok && r.changed);
  assertEquals(s.manifest().version, B + 2);
  const rules = s.published();
  assertEquals(rules.categories.find((c) => c.id === "urgency_tactics")!.weight, 15);
  assertEquals(rules.blocklist.domains, ["feed.example"]);
  assertEquals(s.versions.at(-1)!.notes, `Rollback to version ${B}`);
});

Deno.test("daily publish only makes a version when the live blocklist changed", async () => {
  const s = await bootstrapped();
  const same = await handle({ action: "daily" }, s, pair.privateKey, null, now, verify);
  assertEquals(same, { ok: true, changed: false, message: "Blocklist unchanged" });
  s.blocklist.set("sender:+447700900123", "live");
  s.blocklist.set("domain:pending.example", "pending");
  const r = await handle({ action: "daily" }, s, pair.privateKey, null, now, verify);
  assert(r.ok && r.changed);
  assertEquals(s.published().blocklist, { domains: [], senders: ["+447700900123"] });
  s.blocklist.set("sender:+447700900123", "removed");
  await handle({ action: "daily" }, s, pair.privateKey, null, now, verify);
  assertEquals(s.published().blocklist.senders, []);
  assertEquals(s.manifest().version, B + 2);
});

Deno.test("a signing key that does not match the app's public key publishes nothing", async () => {
  const other = await crypto.subtle.generateKey({ name: "ECDSA", namedCurve: "P-256" }, false, ["sign", "verify"]);
  const s = new MemoryStore();
  const r = await handle({ action: "bootstrap", rules: bundledText }, s, other.privateKey, "jon", now, verify);
  assert(!r.ok);
  assertEquals(s.writes.length, 0);
});

Deno.test("checks match the phone: missing category, version, keyword drop", () => {
  const rules = parseRules(bundledText);
  const fewer = { ...rules, version: B + 1, categories: rules.categories.filter((c) => c.id !== "gift_card_scam") };
  assertMatch(contentProblems(fewer, rules).join("|"), /Required categories missing: gift_card_scam/);
  assertMatch(contentProblems(rules, rules).join("|"), new RegExp(`Version ${B} is not newer than ${B}`));
  const halved = { ...rules, version: B + 1, categories: rules.categories.map((c) => ({ ...c, keywords: c.keywords.slice(0, Math.max(1, Math.floor(c.keywords.length / 2))) })) };
  assertMatch(contentProblems(halved, rules).join("|"), /Keyword count drops from 2096 to \d+ \(more than 20%\)/);
});

Deno.test("checkChanges refuses unknown or malformed changes", () => {
  for (const bad of [[{ op: "explode" }], [{ op: "set_weight", category: "a", weight: 1.5 }], "x"]) {
    let threw = false;
    try { checkChanges(bad); } catch { threw = true; }
    assert(threw, JSON.stringify(bad));
  }
});

Deno.test("a WebCrypto signature is 64 bytes raw r||s", async () => {
  const sig = await signRawBase64(new TextEncoder().encode("x"), pair.privateKey);
  assertEquals(atob(sig).length, 64);
  assertEquals(applyChanges(parseRules(bundledText), []).version, B);
});
