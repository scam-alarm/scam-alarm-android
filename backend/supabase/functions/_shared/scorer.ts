// TypeScript copy of the phone's scoring (core: ScamScorer mobile mode, LooseMatcher,
// TextNormaliser.mobile, LinkAnalyser). Used by the admin site to show how a proposal does
// on the test set. tools/publisher-parity/check.sh checks it gives the same results as Kotlin.
// No imports from Deno or Node, so both the Deno functions and the Next.js admin site can use it.
import type { RuleSet } from "./rules.ts";

export type RiskLevel = "low" | "medium" | "high";

export type Finding =
  | { kind: "keyword"; category: string; phrase: string; weight: number; loose: boolean }
  | { kind: "check"; id: string; weight: number };

export interface ScoreResult {
  score: number;
  level: RiskLevel;
  findings: Finding[];
  displayScore: number;
  hardSignal: boolean;
}

export interface SenderInfo {
  senderDomain?: string | null;
  displayName?: string | null;
  address?: string | null;
}

export const IP_ADDRESS = "link_ip_found";
export const LINK_DOMAIN_MISMATCH = "link_domain_mismatch";
export const DISPLAY_NAME_MISMATCH = "display_vs_email_mismatch";
export const BLOCKLISTED_DOMAIN = "blocklisted_domain";
export const BLOCKLISTED_SENDER = "blocklisted_sender";
export const WEB_LINK = "web_link";
const IP_ADDRESS_WEIGHT = 30;
const LINK_DOMAIN_MISMATCH_WEIGHT = 15;
const DISPLAY_NAME_MISMATCH_WEIGHT = 25;

// ---- text -------------------------------------------------------------------------------

// Java's \s is ASCII only: [ \t\n\x0B\f\r].
const SPACE = "[ \\t\\n\\x0B\\f\\r\\p{Z}\\u0085\\uFEFF]+";
const UNICODE_SPACE = new RegExp(SPACE, "gu");
const TAG = /<[^>]*>/g;
const CURLY_APOSTROPHES = /[\u2018\u2019\u02BC\u0060\u00B4]/g;
const COMBINING_MARKS = /\p{Mn}+/gu;
const MOBILE_DISALLOWED = /[^a-z0-9_@.\- \t\n\x0B\f\r:/'%]/g;

export function normaliseMobile(text: string | null | undefined): string {
  let s = (text ?? "").toLowerCase();
  s = s.replace(TAG, " ");
  s = s.replace(CURLY_APOSTROPHES, "'");
  s = s.normalize("NFD").replace(COMBINING_MARKS, "");
  s = s.replace(UNICODE_SPACE, " ");
  s = s.replace(MOBILE_DISALLOWED, " ");
  s = s.replace(UNICODE_SPACE, " ");
  return s.replace(/^[\x00-\x20]+|[\x00-\x20]+$/g, ""); // Kotlin trim() on this text
}

// ---- links ------------------------------------------------------------------------------

const IP = /(?<![A-Za-z0-9_])[0-9]{1,3}(?:\.[0-9]{1,3}){3}(?![A-Za-z0-9_])/;
const LINK =
  /(?:https?:\/\/|www\.)[A-Za-z0-9_\-@:%._+~#=]{2,256}\/[^\s"']*|(?:https?:\/\/)?([a-z0-9\-]+\.)+[a-z]{2,6}(?:\/[^\s"']*)?/gi;

export function containsIpAddress(normalised: string): boolean {
  return IP.test(normalised);
}

/** Unique host names of links, in the order found. The Kotlin code copies what new URL() does. */
export function hostNames(normalised: string): string[] {
  const hosts: string[] = [];
  for (const m of normalised.matchAll(LINK)) {
    let candidate = m[0];
    if (!candidate.startsWith("http")) candidate = "http://" + candidate;
    let host: string | null = null;
    try {
      const u = new URL(candidate);
      if (u.protocol === "http:" || u.protocol === "https:") host = u.hostname;
    } catch { /* not a link */ }
    if (host && !hosts.includes(host)) hosts.push(host);
  }
  return hosts;
}

// ---- loose matching ---------------------------------------------------------------------

const WORD = /[a-z0-9]+(?:'[a-z]+)?/g;
const SENTENCE_END = /\.(?:[ \t\n\x0B\f\r]+|$)/;
const PRONOUNS = new Set(["me", "my", "you", "your", "us", "our"]);
const NEGATIONS = new Set(["dont", "never", "not", "no", "nobody", "cant", "wont", "doesnt", "didnt"]);
export const STOP_WORDS = new Set([
  "a", "an", "the", "to", "of", "for", "and", "or", "is", "are", "be", "been", "was",
  "this", "that", "it", "its", "i", "im", "we",
  "on", "in", "at", "by", "with", "from", "them", "him", "her", "his", "they", "their",
  "please", "just", "so", "as", "do", "will", "can", "have", "has",
]);
const IRREGULAR: Record<string, string> = {
  paid: "pay", sent: "send", bought: "buy", won: "win", gave: "give",
  given: "give", told: "tell", said: "say", lost: "lose", sold: "sell",
};

function words(s: string): string[] {
  return Array.from(s.toLowerCase().matchAll(WORD), (m) => m[0].replaceAll("'", ""));
}
const isVowel = (c: string) => "aeiou".includes(c);
const hasVowel = (s: string) => [...s].some(isVowel);
function undouble(w: string): string {
  const last = w[w.length - 1];
  return w.length > 2 && last === w[w.length - 2] && !"lsz".includes(last) && !isVowel(last) ? w.slice(0, -1) : w;
}
function stem2(input: string): string {
  let w = input;
  if (w.length <= 3 || /[0-9]/.test(w)) return w;
  const d2 = w.slice(0, -2);
  if (w.endsWith("ies") && w.length > 4) w = w.slice(0, -3) + "y";
  else if (w.endsWith("sses")) w = w.slice(0, -2);
  else if (w.endsWith("es") && (d2.endsWith("s") || d2.endsWith("x") || d2.endsWith("z") || d2.endsWith("ch") || d2.endsWith("sh"))) w = d2;
  else if (w.endsWith("s") && !w.endsWith("ss") && !w.endsWith("us") && !w.endsWith("is")) w = w.slice(0, -1);
  if (w.endsWith("ing") && w.length > 5 && hasVowel(w.slice(0, -3))) w = undouble(w.slice(0, -3));
  else if (w.endsWith("ed") && w.length > 4 && hasVowel(w.slice(0, -2))) w = undouble(w.slice(0, -2));
  if (w.endsWith("e") && w.length > 3) w = w.slice(0, -1);
  return w;
}
export function stem(word: string): string {
  return stem2(IRREGULAR[word] ?? word);
}

interface LoosePattern { stems: string[]; signature: string }
interface LooseText { words: string[]; stems: string[]; sentence: number[]; positions: Map<string, number[]> }

export class LooseMatcher {
  constructor(private extraWindow: number) {}

  pattern(keyword: string): LoosePattern | null {
    const all = words(keyword);
    const stems = all.filter((w) => !STOP_WORDS.has(w)).map(stem);
    if (stems.length === 0 || (stems.length === 1 && all.length > 1)) return null;
    if (stems.length > 1 && stems.filter((s) => !PRONOUNS.has(s)).length < 2) return null;
    return { stems, signature: [...stems].sort(compareUtf16).join(" ") };
  }

  text(normalised: string): LooseText {
    const ws: string[] = [];
    const sentence: number[] = [];
    let n = 0;
    for (const part of normalised.split(SENTENCE_END)) {
      for (const w of words(part)) { ws.push(w); sentence.push(n); }
      n++;
    }
    const stems = ws.map((w) => (STOP_WORDS.has(w) ? "" : stem(w)));
    const positions = new Map<string, number[]>();
    stems.forEach((s, i) => {
      if (s === "") return;
      const list = positions.get(s);
      if (list) list.push(i); else positions.set(s, [i]);
    });
    return { words: ws, stems, sentence, positions };
  }

  matches(p: LoosePattern, t: LooseText): boolean {
    const lists: number[][] = [];
    for (const s of p.stems) {
      const l = t.positions.get(s);
      if (!l) return false;
      lists.push(l);
    }
    if (p.stems.length === 1) return lists[0].some((i) => !this.negated(t, i));
    const window = p.stems.length + this.extraWindow;
    const need = new Map<string, number>();
    for (const s of p.stems) need.set(s, (need.get(s) ?? 0) + 1);
    const hits = [...new Set(lists.flat())].sort((a, b) => a - b);
    const have = new Map<string, number>();
    let left = 0;
    let satisfied = 0;
    for (let right = 0; right < hits.length; right++) {
      const s = t.stems[hits[right]];
      have.set(s, (have.get(s) ?? 0) + 1);
      if (have.get(s) === need.get(s)) satisfied++;
      while (hits[right] - hits[left] + 1 > window || t.sentence[hits[right]] !== t.sentence[hits[left]]) {
        const ls = t.stems[hits[left]];
        if (have.get(ls) === need.get(ls)) satisfied--;
        have.set(ls, have.get(ls)! - 1);
        left++;
      }
      if (satisfied === need.size && !this.negated(t, hits[left])) return true;
    }
    return false;
  }

  private negated(t: LooseText, start: number): boolean {
    for (let i = Math.max(0, start - 3); i < start; i++) {
      if (t.sentence[i] === t.sentence[start] && NEGATIONS.has(t.words[i])) return true;
    }
    return false;
  }
}

// Kotlin sorts strings by UTF-16 code units, as does this.
function compareUtf16(a: string, b: string): number {
  return a < b ? -1 : a > b ? 1 : 0;
}

// ---- scorer -----------------------------------------------------------------------------

interface CompiledKeyword {
  phrase: string;
  needle: string;
  regex: RegExp;
  demotedWeight: number | undefined;
  loose: LoosePattern | null;
}
interface CompiledCategory { id: string; weight: number; hardSignal: boolean; patterns: CompiledKeyword[] }

function escapeRegex(s: string): string {
  return s.replace(/[.*+?^${}()|[\]\\\/-]/g, "\\$&");
}

/** content.js: new RegExp("(^|[^A-Za-z0-9_])" + escaped + "($|[^A-Za-z0-9_])", "i"). */
export function keywordPattern(keyword: string): RegExp {
  return new RegExp("(?:^|[^A-Za-z0-9_])" + escapeRegex(keyword) + "(?:$|[^A-Za-z0-9_])", "i");
}

/** Mobile scoring, as on the phone. */
export class MobileScorer {
  private compiled: CompiledCategory[];
  private loose: LooseMatcher | null;
  private profile;

  constructor(private rules: RuleSet) {
    const p = rules.mobileProfile;
    if (!p) throw new Error("These rules have no mobile profile");
    this.profile = p;
    this.loose = p.looseMatching ? new LooseMatcher(p.looseExtraWindow) : null;
    this.compiled = rules.categories.map((c) => {
      const distinct = [...new Set(c.keywords)];
      // Longest first; a stable sort, as in Kotlin.
      const sorted = distinct.map((k, i) => ({ k, i })).sort((a, b) => b.k.length - a.k.length || a.i - b.i).map((x) => x.k);
      return {
        id: c.id, weight: c.weight, hardSignal: c.hardSignal,
        patterns: sorted.map((k) => ({
          phrase: k,
          needle: k.toLowerCase(),
          regex: keywordPattern(k),
          demotedWeight: p.demotedPhrases.get(k.toLowerCase()),
          loose: this.loose?.pattern(k) ?? null,
        })),
      };
    });
  }

  levelFor(score: number): RiskLevel {
    const t = this.rules.thresholds;
    return score >= t.high ? "high" : score >= t.medium ? "medium" : "low";
  }

  score(text: string | null | undefined, sender: SenderInfo = {}): ScoreResult {
    const p = this.profile;
    const normalised = normaliseMobile(text);
    const findings: Finding[] = [];
    let score = 0;
    let hard = false;
    const looseText = this.loose ? this.loose.text(normalised) : null;

    for (const category of this.compiled) {
      let hits = 0;
      let categoryScore = 0;
      const exactHits = category.patterns.filter((k) => normalised.includes(k.needle) && k.regex.test(normalised));
      const seen = new Set(exactHits.map((k) => k.loose?.signature).filter((s): s is string => s !== undefined));
      const looseHits = looseText === null ? [] : category.patterns.filter((k) => {
        if (exactHits.includes(k) || k.demotedWeight !== undefined || !k.loose || seen.has(k.loose.signature)) return false;
        if (!this.loose!.matches(k.loose, looseText)) return false;
        seen.add(k.loose.signature);
        return true;
      });
      for (const k of [...exactHits, ...looseHits]) {
        const loose = looseHits.includes(k);
        const demoted = k.demotedWeight;
        if (demoted !== undefined) {
          if (demoted > 0) {
            score += demoted;
            findings.push({ kind: "keyword", category: category.id, phrase: k.phrase, weight: demoted, loose });
          }
          continue;
        }
        const base = loose ? category.weight * p.looseFactor : category.weight;
        let counted: number;
        if (category.hardSignal && !loose) counted = base;
        else {
          const add = hits === 0 ? base : base * p.repeatHitFactor;
          counted = Math.min(add, Math.max(category.weight * p.categoryCapFactor - categoryScore, 0));
        }
        hits++;
        categoryScore += counted;
        findings.push({ kind: "keyword", category: category.id, phrase: k.phrase, weight: Math.round(counted), loose });
      }
      if (hits > 0) {
        score += Math.round(categoryScore);
        if (category.hardSignal) hard = true;
      }
    }

    const before = findings.length;
    score += this.senderAndLinkChecks(normalised, sender, findings);

    const hosts = hostNames(normalised);
    if (hosts.length > 0) findings.push({ kind: "check", id: WEB_LINK, weight: 0 });
    const high = this.rules.thresholds.high;
    if (hosts.some((h) => this.hasDomain(h))) {
      score += high;
      findings.push({ kind: "check", id: BLOCKLISTED_DOMAIN, weight: high });
    }
    const address = sender.address;
    if (address && address.trim() !== "" && this.rules.blocklist.senders.includes(address.trim().toLowerCase())) {
      score += high;
      findings.push({ kind: "check", id: BLOCKLISTED_SENDER, weight: high });
    }
    if (findings.slice(before).some((f) => f.kind === "check" && p.hardSignalHeuristics.includes(f.id))) hard = true;

    if (!hard) score = Math.min(score, p.softCap);
    return { score, level: this.levelFor(score), findings, displayScore: Math.min(score, p.displayCap), hardSignal: hard };
  }

  private hasDomain(host: string): boolean {
    const h = host.toLowerCase().replace(/\.+$/, "");
    return this.rules.blocklist.domains.some((d) => h === d || h.endsWith("." + d));
  }

  private senderAndLinkChecks(normalised: string, sender: SenderInfo, findings: Finding[]): number {
    let score = 0;
    if (containsIpAddress(normalised)) {
      score += IP_ADDRESS_WEIGHT;
      findings.push({ kind: "check", id: IP_ADDRESS, weight: IP_ADDRESS_WEIGHT });
    }
    const senderDomain = sender.senderDomain;
    if (senderDomain) {
      if (hostNames(normalised).some((h) => !h.includes(senderDomain) && !senderDomain.includes(h))) {
        score += LINK_DOMAIN_MISMATCH_WEIGHT;
        findings.push({ kind: "check", id: LINK_DOMAIN_MISMATCH, weight: LINK_DOMAIN_MISMATCH_WEIGHT });
      }
      const displayName = sender.displayName;
      if (displayName) {
        const brand = senderDomain.split(".").slice(-2).join(".").split(".")[0];
        if (!displayName.toLowerCase().includes(brand)) {
          score += DISPLAY_NAME_MISMATCH_WEIGHT;
          findings.push({ kind: "check", id: DISPLAY_NAME_MISMATCH, weight: DISPLAY_NAME_MISMATCH_WEIGHT });
        }
      }
    }
    return score;
  }
}

/** The same lines as `rules-cli explain`. */
export function explainLines(r: ScoreResult): string[] {
  return [
    `Score ${r.score} (shown as ${r.displayScore}), ${r.level}, hard signal: ${r.hardSignal}`,
    ...r.findings.map((f) =>
      f.kind === "keyword"
        ? `  +${f.weight}  ${f.category}: "${f.phrase}"${f.loose ? " (loose)" : ""}`
        : `  +${f.weight}  ${f.id}`
    ),
  ];
}
