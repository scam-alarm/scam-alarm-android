// TypeScript copy of `rules-cli evaluate`: how a proposal does on the test set.
// The admin site shows this on the Review screen and stores it in proposals.evaluation.
// tools/publisher-parity/check.sh checks the printed lines match Kotlin's.
import { applyChanges, type Change, contentProblems, type RuleSet } from "./rules.ts";
import { MobileScorer, type RiskLevel } from "./scorer.ts";

export interface TestMessage { id: string; kind: "scam" | "harmless"; text: string; note?: string }

export interface Outcome { id: string; isScam: boolean; score: number; level: RiskLevel; flagged: boolean }

export interface Totals { scamsFound: number; scams: number; mistakes: number; everyday: number }

export interface ChangeRow { id: string; before: { score: number; level: RiskLevel }; after: { score: number; level: RiskLevel } }

/** Stored in proposals.evaluation (JSON). */
export interface Evaluation {
  rulesVersion: number;
  now: Totals;
  after: Totals;
  newlyFound: ChangeRow[];
  newlyFlagged: ChangeRow[];
  noLongerFound: ChangeRow[];
  mistakesFixed: ChangeRow[];
  stillMissed: ChangeRow[];
  scoreChanged: ChangeRow[];
  /** Messages that were right before and wrong after. More than 0 means "don't publish as is". */
  regressions: number;
  problems: string[];
  pass: boolean;
}

export function parseTestSet(text: string): TestMessage[] {
  const root = JSON.parse(text);
  if (!root || !Array.isArray(root.messages)) throw new Error("A test set is an object with a 'messages' list");
  return root.messages.map((m: TestMessage) => {
    if (m.kind !== "scam" && m.kind !== "harmless") throw new Error(`Message ${m.id}: kind must be scam or harmless`);
    return { id: m.id, kind: m.kind, text: m.text, note: m.note ?? "" };
  });
}

export function scoreAll(rules: RuleSet, messages: TestMessage[]): Outcome[] {
  const scorer = new MobileScorer(rules);
  return messages.map((m) => {
    const r = scorer.score(m.text);
    return { id: m.id, isScam: m.kind === "scam", score: r.displayScore, level: r.level, flagged: r.level !== "low" };
  });
}

export function totals(outcomes: Outcome[]): Totals {
  const scams = outcomes.filter((o) => o.isScam);
  const everyday = outcomes.filter((o) => !o.isScam);
  return {
    scamsFound: scams.filter((o) => o.flagged).length, scams: scams.length,
    mistakes: everyday.filter((o) => o.flagged).length, everyday: everyday.length,
  };
}

export function evaluateChanges(rules: RuleSet, changes: Change[], messages: TestMessage[]): Evaluation {
  const proposed = applyChanges(rules, changes);
  const problems = contentProblems({ ...proposed, version: rules.version + 1 }, rules);
  const now = scoreAll(rules, messages);
  const after = scoreAll(proposed, messages);
  const pairs = now.map((a, i) => [a, after[i]] as const);
  const row = ([a, b]: readonly [Outcome, Outcome]): ChangeRow =>
    ({ id: a.id, before: { score: a.score, level: a.level }, after: { score: b.score, level: b.level } });
  const pick = (f: (a: Outcome, b: Outcome) => boolean) => pairs.filter(([a, b]) => f(a, b)).map(row);
  const correct = (o: Outcome) => o.flagged === o.isScam;
  const regressions = pairs.filter(([a, b]) => correct(a) && !correct(b)).length;
  return {
    rulesVersion: rules.version,
    now: totals(now),
    after: totals(after),
    newlyFound: pick((a, b) => a.isScam && !a.flagged && b.flagged),
    newlyFlagged: pick((a, b) => !a.isScam && !a.flagged && b.flagged),
    noLongerFound: pick((a, b) => a.isScam && a.flagged && !b.flagged),
    mistakesFixed: pick((a, b) => !a.isScam && a.flagged && !b.flagged),
    stillMissed: pick((_, b) => b.isScam && !b.flagged),
    scoreChanged: pick((a, b) => a.flagged === b.flagged && a.score !== b.score),
    regressions,
    problems,
    pass: problems.length === 0 && regressions === 0,
  };
}

const summary = (label: string, t: Totals) =>
  `${label}: found ${t.scamsFound} of ${t.scams} scams; flagged ${t.mistakes} of ${t.everyday} everyday messages by mistake`;

/** The same lines `rules-cli evaluate <rules> <testset> <proposal>` prints. */
export function evaluationLines(e: Evaluation, proposal: { id: string; summary: string }): string[] {
  const out = [summary("Current rules", e.now), "", `Proposal ${proposal.id}: ${proposal.summary}`, summary("With proposal", e.after)];
  const section = (title: string, rows: ChangeRow[]) => {
    out.push("", `${title} (${rows.length}):`);
    if (rows.length === 0) out.push("  none");
    rows.forEach((r) => out.push(`  ${r.id}: ${r.before.score} ${r.before.level} -> ${r.after.score} ${r.after.level}`));
  };
  section("Newly found scams", e.newlyFound);
  section("Newly flagged by mistake", e.newlyFlagged);
  section("Scams no longer found", e.noLongerFound);
  section("Mistakes fixed", e.mistakesFixed);
  section("Still missed", e.stillMissed);
  section("Score changed, same result", e.scoreChanged);
  out.push("");
  if (e.problems.length === 0) out.push("Update checks: pass");
  else out.push("Update checks: FAIL", ...e.problems.map((p) => `  - ${p}`));
  return out;
}
