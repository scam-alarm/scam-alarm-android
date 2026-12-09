import type { Change } from "./shared.ts";
import type { BlocklistEntry, BlocklistKind, LiveRules, Proposal, RuleVersion } from "./types.ts";

/**
 * Everything the screens read and change. Two versions: SupabaseStore (the real
 * project, through row-level security and the publish-rules function) and
 * PracticeStore (pretend data in this browser, for trying the site out).
 */
export interface Store {
  readonly practice: boolean;

  /** The rules phones have now, or null before the first publish. */
  liveRules(): Promise<LiveRules | null>;

  listProposals(): Promise<Proposal[]>;
  getProposal(id: string): Promise<Proposal | null>;
  /** Saves Rules-screen edits as a draft proposal from Jon. Returns its id. */
  saveDraft(summary: string, changes: Change[], evaluation: Proposal["evaluation"]): Promise<string>;
  /** Marks approved, then publishes it as the next version. Returns the new version. */
  approveAndPublish(id: string, note: string): Promise<number>;
  reject(id: string, note: string): Promise<void>;
  discard(id: string): Promise<void>;

  listBlocklist(): Promise<BlocklistEntry[]>;
  /** Jon's own entries go live straight away. */
  addBlocklist(kind: BlocklistKind, value: string): Promise<void>;
  makeLive(id: string): Promise<void>;
  /** A removed entry stays removed, even if a feed sends it again. */
  remove(id: string): Promise<void>;

  listVersions(): Promise<RuleVersion[]>;
  /** First publish: the rules built into the app. */
  bootstrap(): Promise<number>;
  /** Sends an old version's rules again as a new version, with today's blocklist. */
  rollback(version: number): Promise<number>;
}

/** "+44 7700 900123" -> "+447700900123"; "Fake-Parcel.com/" -> "fake-parcel.com". */
export function cleanBlocklistValue(raw: string): { kind: BlocklistKind; value: string } | null {
  const s = raw.trim().toLowerCase();
  if (s === "") return null;
  const phone = s.replace(/[\s()-]/g, "");
  if (/^\+?[0-9]{3,15}$/.test(phone)) return { kind: "sender", value: phone };
  if (s.includes("@")) return /^[^@\s]+@[a-z0-9.-]+\.[a-z]{2,}$/.test(s) ? { kind: "sender", value: s } : null;
  const host = s.replace(/^https?:\/\//, "").replace(/^www\./, "").split(/[/?#]/)[0].replace(/\.$/, "");
  return /^([a-z0-9-]+\.)+[a-z]{2,}$/.test(host) ? { kind: "domain", value: host } : null;
}
