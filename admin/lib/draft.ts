// Rules-screen edits before they become a proposal. Kept in this browser until Jon
// checks them on the test set (which saves a draft proposal) or discards them.
import type { Change, RuleSet } from "./shared.ts";

export interface NewCategory {
  id: string;
  description: string;
  weight: number;
  hardSignal: boolean;
  keywords: string[];
}

export interface Draft {
  added: Record<string, string[]>;
  removed: Record<string, string[]>;
  weights: Record<string, number>;
  demotes: Record<string, number>;
  newCategories: NewCategory[];
}

export const emptyDraft = (): Draft => ({ added: {}, removed: {}, weights: {}, demotes: {}, newCategories: [] });

/** Same cleaning as the rules code: trim, single spaces, lowercase. */
export const cleanKeyword = (k: string) => k.trim().replace(/\s+/g, " ").toLowerCase();

/** "a, b\nc" -> ["a", "b", "c"], cleaned, no blanks or repeats. */
export function splitKeywords(input: string): string[] {
  return [...new Set(input.split(/[,\n]/).map(cleanKeyword).filter((k) => k !== ""))];
}

const without = (list: string[] | undefined, k: string) => (list ?? []).filter((x) => x !== k);

export function addKeywords(d: Draft, rules: RuleSet, category: string, keywords: string[]): Draft {
  const nc = d.newCategories.find((c) => c.id === category);
  if (nc) {
    return { ...d, newCategories: d.newCategories.map((c) => c === nc ? { ...c, keywords: [...new Set([...c.keywords, ...keywords])] } : c) };
  }
  const existing = rules.categories.find((c) => c.id === category)?.keywords ?? [];
  const added = [...(d.added[category] ?? [])];
  let removed = d.removed[category] ?? [];
  for (const k of keywords) {
    if (removed.includes(k)) removed = without(removed, k); // adding back an undone removal
    else if (!existing.includes(k) && !added.includes(k)) added.push(k);
  }
  return { ...d, added: { ...d.added, [category]: added }, removed: { ...d.removed, [category]: removed } };
}

/** Removes a keyword, or undoes adding it. */
export function removeKeyword(d: Draft, category: string, k: string): Draft {
  const nc = d.newCategories.find((c) => c.id === category);
  if (nc) return { ...d, newCategories: d.newCategories.map((c) => c === nc ? { ...c, keywords: without(c.keywords, k) } : c) };
  if (d.added[category]?.includes(k)) return { ...d, added: { ...d.added, [category]: without(d.added[category], k) } };
  return { ...d, removed: { ...d.removed, [category]: [...(d.removed[category] ?? []), k] } };
}

/** Undoes a removal ("Keep"). */
export function keepKeyword(d: Draft, category: string, k: string): Draft {
  return { ...d, removed: { ...d.removed, [category]: without(d.removed[category], k) } };
}

export function setWeight(d: Draft, rules: RuleSet, category: string, weight: number): Draft {
  const nc = d.newCategories.find((c) => c.id === category);
  if (nc) return { ...d, newCategories: d.newCategories.map((c) => c === nc ? { ...c, weight } : c) };
  const weights = { ...d.weights };
  if (rules.categories.find((c) => c.id === category)?.weight === weight) delete weights[category];
  else weights[category] = weight;
  return { ...d, weights };
}

export function setDemote(d: Draft, rules: RuleSet, phrase: string, weight: number): Draft {
  const demotes = { ...d.demotes };
  if (rules.mobileProfile?.demotedPhrases.get(phrase) === weight) delete demotes[phrase];
  else demotes[phrase] = weight;
  return { ...d, demotes };
}

/** A category id from a name: "Subscription call-back" -> "subscription_call_back". */
export const categoryId = (name: string) =>
  name.trim().toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_+|_+$/g, "");

export function addCategory(d: Draft, rules: RuleSet, c: NewCategory): Draft {
  if (!/^[a-z][a-z0-9_]*$/.test(c.id)) throw new Error("Give the category a name made of letters and numbers");
  if (rules.categories.some((x) => x.id === c.id) || d.newCategories.some((x) => x.id === c.id)) {
    throw new Error("There is already a category with that name");
  }
  return { ...d, newCategories: [...d.newCategories, c] };
}

/** The draft as proposal changes, in a fixed order. */
export function toChanges(d: Draft): Change[] {
  const out: Change[] = [];
  for (const c of d.newCategories) {
    out.push({ op: "add_category", category: c.id, weight: c.weight, description: c.description, hard_signal: c.hardSignal, keywords: c.keywords });
  }
  for (const [category, keywords] of Object.entries(d.added)) if (keywords.length) out.push({ op: "add_keywords", category, keywords });
  for (const [category, keywords] of Object.entries(d.removed)) if (keywords.length) out.push({ op: "remove_keywords", category, keywords });
  for (const [category, weight] of Object.entries(d.weights)) out.push({ op: "set_weight", category, weight });
  for (const [phrase, weight] of Object.entries(d.demotes)) out.push({ op: "demote", phrase, weight });
  return out;
}

export const isEmpty = (d: Draft) => toChanges(d).length === 0;

/** Other categories that already have this keyword. */
export function whereElse(rules: RuleSet, keyword: string, notIn: string): string[] {
  return rules.categories.filter((c) => c.id !== notIn && c.keywords.includes(keyword)).map((c) => c.id);
}
