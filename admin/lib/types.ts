import type { Change, Evaluation } from "./shared.ts";

export type ProposalStatus = "draft" | "pending" | "approved" | "rejected" | "published";
export type ProposalSource = "jon" | "agent" | "households";

export interface Proposal {
  id: string;
  slug: string;
  summary: string;
  source: ProposalSource;
  changes: Change[];
  /** Web links and notes on why. */
  evidence: { url?: string; note: string }[];
  evaluation: Evaluation | null;
  status: ProposalStatus;
  createdAt: string;
  reviewedAt: string | null;
  reviewNote: string | null;
  /** Set once published. */
  publishedVersion?: number | null;
}

export type BlocklistKind = "domain" | "sender";
export type BlocklistSource = "trusted_feed" | "households" | "jon" | "agent";

export interface BlocklistEntry {
  id: string;
  kind: BlocklistKind;
  value: string;
  source: BlocklistSource;
  feedName: string | null;
  householdReports: number;
  status: "pending" | "live" | "removed";
  createdAt: string;
}

export interface RuleVersion {
  version: number;
  keywordCount: number;
  categoryCount: number;
  blocklistCount: number;
  proposalId: string | null;
  notes: string;
  /** "jon" for a signed-in admin, "daily" for the daily job. */
  by: "admin" | "daily";
  publishedAt: string;
}

export interface LiveRules {
  version: number;
  text: string;
}
