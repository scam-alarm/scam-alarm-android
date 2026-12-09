// Plain words for the screens.
import type { Change, Evaluation, RuleSet } from "./shared.ts";
import type { Proposal } from "./types.ts";

/** "gift_card_scam" -> "Gift card scam". */
export const categoryName = (id: string) => {
  const s = id.replace(/_/g, " ");
  return s.charAt(0).toUpperCase() + s.slice(1);
};

const plural = (n: number, one: string, many = one + "s") => `${n} ${n === 1 ? one : many}`;

export const number = (n: number) => n.toLocaleString("en-GB");

/** "MON 15 DEC" */
export const shortDay = (iso: string) =>
  new Date(iso).toLocaleDateString("en-GB", { weekday: "short", day: "numeric", month: "short" }).replace(",", "").toUpperCase();

/** "15 Dec 06:17" */
export const dayAndTime = (iso: string) => {
  const d = new Date(iso);
  return `${d.toLocaleDateString("en-GB", { day: "numeric", month: "short" })} ${d.toLocaleTimeString("en-GB", { hour: "2-digit", minute: "2-digit" })}`;
};
export const dayMonth = (iso: string) => new Date(iso).toLocaleDateString("en-GB", { day: "numeric", month: "short" });

export const sourceLabel = (s: Proposal["source"]) => ({ jon: "YOU", agent: "AI AGENT", households: "HOUSEHOLDS" })[s];

/** A summary "Title: more words" or "Title. More words" -> title and the rest. */
export function splitSummary(summary: string): { title: string; body: string } {
  const m = summary.match(/^(.{3,90}?)(?::\s|\.\s)(.+)$/s);
  return m ? { title: m[1], body: m[2] } : { title: summary, body: "" };
}

export function describeChange(c: Change, rules: RuleSet): { title: string; detail?: string; keywords?: string[] } {
  switch (c.op) {
    case "add_category":
      return {
        title: `New category: ${categoryName(c.category)}`,
        detail: `Weight ${c.weight} · ${c.hard_signal ? "counts as money, codes or logins" : "not a money signal, so on its own it stops at medium"}`,
        keywords: c.keywords,
      };
    case "add_keywords":
      return { title: `Add ${plural(c.keywords.length, "keyword")} to ${categoryName(c.category)}`, keywords: c.keywords };
    case "remove_keywords":
      return { title: `Remove ${plural(c.keywords.length, "keyword")} from ${categoryName(c.category)}`, keywords: c.keywords };
    case "set_weight": {
      const now = rules.categories.find((x) => x.id === c.category)?.weight;
      return { title: `${categoryName(c.category)}: weight ${now ?? "?"} → ${c.weight}` };
    }
    case "demote":
      return { title: `Turn down “${c.phrase}” on phones`, detail: c.weight === 0 ? "Ignored" : `${c.weight} points` };
    case "blocklist_add":
      return { title: "Add to the blocklist", keywords: [...(c.domains ?? []), ...(c.senders ?? [])] };
    case "blocklist_remove":
      return { title: "Remove from the blocklist", keywords: [...(c.domains ?? []), ...(c.senders ?? [])] };
  }
}

/** One line for a draft: "1 keyword added, 1 removed in Gift card scam". */
export function draftSummary(changes: Change[]): string {
  const parts: string[] = [];
  const keywordEdits = new Map<string, { added: number; removed: number }>();
  for (const c of changes) {
    if (c.op === "add_keywords" || c.op === "remove_keywords") {
      const e = keywordEdits.get(c.category) ?? { added: 0, removed: 0 };
      if (c.op === "add_keywords") e.added += c.keywords.length; else e.removed += c.keywords.length;
      keywordEdits.set(c.category, e);
    }
  }
  for (const c of changes) {
    if (c.op === "add_category") parts.push(`New category ${categoryName(c.category)}`);
    else if (c.op === "set_weight") parts.push(`${categoryName(c.category)} weight ${c.weight}`);
    else if (c.op === "demote") parts.push(c.weight === 0 ? `“${c.phrase}” ignored` : `“${c.phrase}” turned down to ${c.weight}`);
    else if (c.op === "blocklist_add" || c.op === "blocklist_remove") parts.push("Blocklist change");
  }
  for (const [category, { added, removed }] of keywordEdits) {
    const bits = [added ? `${plural(added, "keyword")} added` : "", removed ? `${added ? removed : plural(removed, "keyword")} removed` : ""].filter(Boolean);
    parts.unshift(`${bits.join(", ")} in ${categoryName(category)}`);
  }
  return parts.length ? parts.join("; ") : "No changes";
}

/** Chips for a proposal in the list. */
export function resultChips(e: Evaluation): { text: string; tone: "good" | "warn" | "plain" }[] {
  const found = e.after.scamsFound - e.now.scamsFound;
  const newMistakes = e.newlyFlagged.length;
  const chips: { text: string; tone: "good" | "warn" | "plain" }[] = [];
  if (found === 0 && newMistakes === 0 && e.mistakesFixed.length === 0 && e.noLongerFound.length === 0) {
    chips.push({ text: "No change on test set", tone: "plain" });
  } else {
    if (found > 0) chips.push({ text: `+${plural(found, "scam")} found`, tone: "good" });
    if (found < 0) chips.push({ text: `${plural(-found, "scam")} no longer found`, tone: "warn" });
    if (e.mistakesFixed.length) chips.push({ text: `${plural(e.mistakesFixed.length, "mistake")} fixed`, tone: "good" });
    chips.push({ text: `${newMistakes === 0 ? "0 new mistakes" : plural(newMistakes, "new mistake")}`, tone: newMistakes ? "warn" : "plain" });
  }
  chips.push(e.problems.length ? { text: "Checks fail", tone: "warn" } : { text: "Checks pass", tone: "plain" });
  return chips;
}

