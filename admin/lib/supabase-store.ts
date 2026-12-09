// The real project. Reads and writes go through row-level security (admins only, signed in
// with email link and passkey); publishing goes through the publish-rules Edge Function,
// which signs with a key this site never sees.
import type { SupabaseClient } from "@supabase/supabase-js";
import { BUNDLED_RULES_TEXT, type Change } from "./shared.ts";
import type { Store } from "./store.ts";
import type { BlocklistEntry, BlocklistKind, LiveRules, Proposal, RuleVersion } from "./types.ts";

const BUCKET = "rules";

interface ProposalRow {
  id: string; slug: string; summary: string; source: Proposal["source"]; changes: Change[];
  evidence: Proposal["evidence"]; evaluation: Proposal["evaluation"]; status: Proposal["status"];
  created_at: string; reviewed_at: string | null; review_note: string | null;
}
interface BlocklistRow {
  id: string; kind: BlocklistKind; value: string; source: BlocklistEntry["source"]; feed_name: string | null;
  household_reports: number; status: BlocklistEntry["status"]; created_at: string;
}
interface VersionRow {
  version: number; file_path: string; keyword_count: number; category_count: number;
  proposal_id: string | null; notes: string; published_by: string | null; published_at: string;
}

function ok<T>(r: { data: T; error: { message: string } | null }): T {
  if (r.error) throw new Error(r.error.message);
  return r.data;
}

export class SupabaseStore implements Store {
  readonly practice = false;

  constructor(private db: SupabaseClient) {}

  private async publish(body: Record<string, unknown>): Promise<number> {
    const { data, error } = await this.db.functions.invoke("publish-rules", { body });
    if (error) {
      // The function answers {"reasons": [...]} when it refuses.
      let reasons = error.message;
      try {
        const res = (error as { context?: Response }).context;
        if (res) reasons = ((await res.json()).reasons ?? [reasons]).join(" ");
      } catch { /* keep the plain message */ }
      throw new Error(reasons);
    }
    if (!data?.changed) throw new Error(data?.message ?? "Nothing was published");
    return data.version as number;
  }

  private async download(path: string): Promise<string> {
    const blob = ok(await this.db.storage.from(BUCKET).download(path)) as Blob;
    return blob.text();
  }

  async liveRules(): Promise<LiveRules | null> {
    const rows = ok(await this.db.from("rule_versions").select("version, file_path").order("version", { ascending: false }).limit(1)) as VersionRow[];
    if (rows.length === 0) return null;
    return { version: rows[0].version, text: await this.download(rows[0].file_path) };
  }

  private toProposal(r: ProposalRow, published: Map<string, number>): Proposal {
    return {
      id: r.id, slug: r.slug, summary: r.summary, source: r.source, changes: r.changes, evidence: r.evidence ?? [],
      evaluation: r.evaluation, status: r.status, createdAt: r.created_at, reviewedAt: r.reviewed_at,
      reviewNote: r.review_note, publishedVersion: published.get(r.id) ?? null,
    };
  }

  private async publishedVersions(): Promise<Map<string, number>> {
    const rows = ok(await this.db.from("rule_versions").select("version, proposal_id").not("proposal_id", "is", null)) as VersionRow[];
    return new Map(rows.map((r) => [r.proposal_id!, r.version]));
  }

  async listProposals() {
    const rows = ok(await this.db.from("proposals").select("*").order("created_at", { ascending: false }).limit(200)) as ProposalRow[];
    const published = await this.publishedVersions();
    return rows.map((r) => this.toProposal(r, published));
  }

  async getProposal(id: string) {
    const rows = ok(await this.db.from("proposals").select("*").eq("id", id).limit(1)) as ProposalRow[];
    return rows[0] ? this.toProposal(rows[0], await this.publishedVersions()) : null;
  }

  async saveDraft(summary: string, changes: Change[], evaluation: Proposal["evaluation"]) {
    const slug = `draft-${new Date().toISOString().slice(0, 10)}-${crypto.randomUUID().slice(0, 4)}`;
    const row = ok(await this.db.from("proposals")
      .insert({ slug, summary, source: "jon", changes, evaluation, status: "draft" }).select("id").single()) as { id: string };
    return row.id;
  }

  private async userId(): Promise<string | null> {
    return (await this.db.auth.getUser()).data.user?.id ?? null;
  }

  async approveAndPublish(id: string, note: string) {
    const before = await this.getProposal(id);
    if (!before) throw new Error("No such proposal");
    ok(await this.db.from("proposals").update({
      status: "approved", review_note: note || null, reviewed_by: await this.userId(), reviewed_at: new Date().toISOString(),
    }).eq("id", id));
    try {
      return await this.publish({ action: "publish", proposal_id: id });
    } catch (e) {
      // Not published: put it back as it was, so it doesn't sit as "approved".
      await this.db.from("proposals").update({ status: before.status }).eq("id", id).eq("status", "approved");
      throw e;
    }
  }

  async reject(id: string, note: string) {
    ok(await this.db.from("proposals").update({
      status: "rejected", review_note: note || null, reviewed_by: await this.userId(), reviewed_at: new Date().toISOString(),
    }).eq("id", id));
  }

  async discard(id: string) {
    ok(await this.db.from("proposals").delete().eq("id", id).eq("status", "draft"));
  }

  async listBlocklist(): Promise<BlocklistEntry[]> {
    const rows = ok(await this.db.from("blocklist_entries").select("*").order("created_at", { ascending: false }).limit(1000)) as BlocklistRow[];
    return rows.map((r) => ({
      id: r.id, kind: r.kind, value: r.value, source: r.source, feedName: r.feed_name,
      householdReports: r.household_reports, status: r.status, createdAt: r.created_at,
    }));
  }

  async addBlocklist(kind: BlocklistKind, value: string) {
    const existing = ok(await this.db.from("blocklist_entries").select("id, status").eq("kind", kind).eq("value", value)) as BlocklistRow[];
    if (existing[0]?.status === "removed") throw new Error(`${value} was removed before. Removed entries stay removed.`);
    if (existing[0]) ok(await this.db.from("blocklist_entries").update({ status: "live" }).eq("id", existing[0].id));
    else ok(await this.db.from("blocklist_entries").insert({ kind, value, source: "jon", status: "live" }));
  }

  async makeLive(id: string) {
    ok(await this.db.from("blocklist_entries").update({ status: "live" }).eq("id", id).eq("status", "pending"));
  }

  async remove(id: string) {
    ok(await this.db.from("blocklist_entries").update({ status: "removed", removed_by: await this.userId() }).eq("id", id));
  }

  async listVersions(): Promise<RuleVersion[]> {
    const rows = ok(await this.db.from("rule_versions").select("*").order("version", { ascending: false }).limit(50)) as VersionRow[];
    // The blocklist size is only in each file. Files never change, so this is cached by the browser.
    const counts = await Promise.all(rows.map(async (r) => {
      try {
        const b = JSON.parse(await this.download(r.file_path)).blocklist;
        return b.domains.length + b.senders.length;
      } catch {
        return 0;
      }
    }));
    return rows.map((r, i) => ({
      version: r.version, keywordCount: r.keyword_count, categoryCount: r.category_count, blocklistCount: counts[i],
      proposalId: r.proposal_id, notes: r.notes, by: r.published_by ? "admin" : "daily", publishedAt: r.published_at,
    }));
  }

  bootstrap() { return this.publish({ action: "bootstrap", rules: BUNDLED_RULES_TEXT }); }
  rollback(version: number) { return this.publish({ action: "rollback", version }); }
}
