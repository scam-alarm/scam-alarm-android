// Practice mode: pretend data kept in this browser only. Publishing runs the real
// publisher code (backend/supabase/functions/publish-rules/publisher.ts) against an
// in-memory bucket, signed with a throwaway key, so it behaves like the real thing.
import {
  type Blocklist, handle, type Store as PublisherStore, type VersionRow,
} from "../../backend/supabase/functions/publish-rules/publisher.ts";
import { BUNDLED_RULES_TEXT, type Change } from "./shared.ts";
import type { Store } from "./store.ts";
import type { BlocklistEntry, BlocklistKind, LiveRules, Proposal, RuleVersion } from "./types.ts";

const KEY = "scam-alarm-admin-practice-v1";

interface State {
  proposals: Proposal[];
  blocklist: BlocklistEntry[];
  versions: (VersionRow & { published_at: string })[];
  files: Record<string, string>;
}

const day = (offset: number) => new Date(Date.now() - offset * 86_400_000).toISOString();
const newId = () => crypto.randomUUID();

/** Made-up starting data, like the approved preview. */
export function seed(): State {
  const p = (x: Partial<Proposal> & Pick<Proposal, "slug" | "summary" | "source" | "changes" | "status">): Proposal => ({
    id: newId(), evidence: [], evaluation: null, createdAt: day(1), reviewedAt: null, reviewNote: null, ...x,
  });
  const b = (kind: BlocklistKind, value: string, source: BlocklistEntry["source"], status: BlocklistEntry["status"], reports = 0, ago = 1): BlocklistEntry =>
    ({ id: newId(), kind, value, source, feedName: source === "trusted_feed" ? "Practice feed" : null, householdReports: reports, status, createdAt: day(ago) });
  return {
    proposals: [
      p({
        slug: "subscription-callback",
        summary: "Subscription call-back texts: 'your membership renews today, press 1 to cancel'. Adds a new category, not a money signal.",
        source: "agent",
        status: "pending",
        evidence: [{ note: "Practice data: a made-up example of the weekly agent's evidence." }],
        changes: [{
          op: "add_category", category: "subscription_callback", weight: 40,
          description: "Fake renewal texts that push you to call or press 1 to cancel",
          hard_signal: false,
          keywords: ["press 1 to cancel", "to cancel press 1", "membership will renew today", "renew today for", "call to cancel",
            "auto-renewal of", "your subscription will be renewed", "cancel within 24 hours", "renewal charge of"],
        }],
      }),
      p({
        slug: "steam-card-codes",
        summary: "Adds 'steam card codes' to gift card scams.",
        source: "jon",
        status: "draft",
        changes: [{ op: "add_keywords", category: "gift_card_scam", keywords: ["steam card codes"] }],
      }),
    ],
    blocklist: [
      b("domain", "royalmail-redeliver.info", "trusted_feed", "live", 0, 1),
      b("domain", "dvla-tollpay.uk", "households", "live", 3, 1),
      b("sender", "+447700900123", "households", "live", 4, 2),
      b("sender", "+447700900456", "households", "pending", 2, 1),
      b("domain", "parcel-held-fee.net", "agent", "pending", 0, 1),
      b("domain", "bt-billing-update.com", "trusted_feed", "removed", 0, 6),
    ],
    versions: [],
    files: {},
  };
}

export class PracticeStore implements Store {
  readonly practice = true;
  private state: State;
  private key: Promise<CryptoKey> | null = null;

  constructor(private storage: Pick<Storage, "getItem" | "setItem"> | null = typeof localStorage === "undefined" ? null : localStorage) {
    const saved = this.storage?.getItem(KEY);
    this.state = saved ? JSON.parse(saved) : seed();
  }

  private save() {
    this.storage?.setItem(KEY, JSON.stringify(this.state));
  }

  private signingKey(): Promise<CryptoKey> {
    this.key ??= crypto.subtle.generateKey({ name: "ECDSA", namedCurve: "P-256" }, false, ["sign", "verify"])
      .then((pair) => pair.privateKey);
    return this.key;
  }

  private publisherStore(): PublisherStore {
    const s = this.state;
    const enc = new TextEncoder();
    const latest = () => s.versions.at(-1) ?? null;
    return {
      latestVersion: async () => latest(),
      version: async (v) => s.versions.find((r) => r.version === v) ?? null,
      readFile: async (path) => {
        const text = s.files[path];
        if (text === undefined) throw new Error(`No file ${path}`);
        return enc.encode(text) as Uint8Array<ArrayBuffer>;
      },
      writeFile: async (path, bytes) => { s.files[path] = new TextDecoder().decode(bytes); },
      insertVersion: async (row) => {
        if (s.versions.some((r) => r.version === row.version)) throw new Error(`Version ${row.version} already exists`);
        s.versions.push({ ...row, published_at: new Date().toISOString() });
      },
      proposal: async (id) => s.proposals.find((p) => p.id === id) ?? null,
      markProposalPublished: async (id, version) => {
        const p = s.proposals.find((x) => x.id === id);
        if (p) Object.assign(p, { status: "published", publishedVersion: version, reviewedAt: new Date().toISOString() });
      },
      liveBlocklist: async (): Promise<Blocklist> => ({
        domains: s.blocklist.filter((e) => e.status === "live" && e.kind === "domain").map((e) => e.value),
        senders: s.blocklist.filter((e) => e.status === "live" && e.kind === "sender").map((e) => e.value),
      }),
      setBlocklist: async (add, remove) => {
        for (const [kind, values] of [["domain", add.domains], ["sender", add.senders]] as const) {
          for (const value of values) {
            const e = s.blocklist.find((x) => x.kind === kind && x.value === value);
            if (e) e.status = "live";
            else s.blocklist.push({ id: newId(), kind, value, source: "jon", feedName: null, householdReports: 0, status: "live", createdAt: new Date().toISOString() });
          }
        }
        for (const [kind, values] of [["domain", remove.domains], ["sender", remove.senders]] as const) {
          s.blocklist.filter((x) => x.kind === kind && values.includes(x.value)).forEach((x) => { x.status = "removed"; });
        }
      },
    };
  }

  private async run(req: Parameters<typeof handle>[0]): Promise<number> {
    const result = await handle(req, this.publisherStore(), await this.signingKey(), "practice", new Date());
    this.save();
    if (!result.ok) throw new Error(result.reasons.join(" "));
    if (!result.changed) throw new Error(result.message);
    return result.version;
  }

  async liveRules(): Promise<LiveRules | null> {
    const v = this.state.versions.at(-1);
    return v ? { version: v.version, text: this.state.files[v.file_path] } : null;
  }

  async listProposals() { return [...this.state.proposals].sort((a, b) => b.createdAt.localeCompare(a.createdAt)); }
  async getProposal(id: string) { return this.state.proposals.find((p) => p.id === id) ?? null; }

  async saveDraft(summary: string, changes: Change[], evaluation: Proposal["evaluation"]) {
    const id = newId();
    this.state.proposals.push({
      id, slug: `draft-${new Date().toISOString().slice(0, 10)}-${id.slice(0, 4)}`, summary, source: "jon", changes,
      evidence: [], evaluation, status: "draft", createdAt: new Date().toISOString(), reviewedAt: null, reviewNote: null,
    });
    this.save();
    return id;
  }

  async approveAndPublish(id: string, note: string) {
    const p = this.state.proposals.find((x) => x.id === id);
    if (!p) throw new Error("No such proposal");
    const before = p.status;
    Object.assign(p, { status: "approved", reviewNote: note || null, reviewedAt: new Date().toISOString() });
    try {
      return await this.run({ action: "publish", proposal_id: id });
    } catch (e) {
      p.status = before;
      this.save();
      throw e;
    }
  }

  async reject(id: string, note: string) {
    const p = this.state.proposals.find((x) => x.id === id);
    if (p) Object.assign(p, { status: "rejected", reviewNote: note || null, reviewedAt: new Date().toISOString() });
    this.save();
  }

  async discard(id: string) {
    this.state.proposals = this.state.proposals.filter((p) => !(p.id === id && p.status === "draft"));
    this.save();
  }

  async listBlocklist() { return [...this.state.blocklist].sort((a, b) => b.createdAt.localeCompare(a.createdAt)); }

  async addBlocklist(kind: BlocklistKind, value: string) {
    const e = this.state.blocklist.find((x) => x.kind === kind && x.value === value);
    if (e?.status === "removed") throw new Error(`${value} was removed before. Removed entries stay removed.`);
    if (e) e.status = "live";
    else this.state.blocklist.push({ id: newId(), kind, value, source: "jon", feedName: null, householdReports: 0, status: "live", createdAt: new Date().toISOString() });
    this.save();
  }

  async makeLive(id: string) {
    const e = this.state.blocklist.find((x) => x.id === id);
    if (e && e.status === "pending") e.status = "live";
    this.save();
  }

  async remove(id: string) {
    const e = this.state.blocklist.find((x) => x.id === id);
    if (e) e.status = "removed";
    this.save();
  }

  async listVersions(): Promise<RuleVersion[]> {
    return [...this.state.versions].reverse().map((v) => {
      const rules = JSON.parse(this.state.files[v.file_path]);
      return {
        version: v.version, keywordCount: v.keyword_count, categoryCount: v.category_count,
        blocklistCount: rules.blocklist.domains.length + rules.blocklist.senders.length,
        proposalId: v.proposal_id, notes: v.notes, by: v.published_by ? "admin" : "daily", publishedAt: v.published_at,
      };
    });
  }

  bootstrap() { return this.run({ action: "bootstrap", rules: BUNDLED_RULES_TEXT }); }
  rollback(version: number) { return this.run({ action: "rollback", version }); }

  /** Start again from the made-up data. */
  reset() {
    this.state = seed();
    this.save();
  }
}
