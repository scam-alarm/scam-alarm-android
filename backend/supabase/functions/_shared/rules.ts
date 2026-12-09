// TypeScript copy of the Kotlin rules code the publisher needs: read and write a format 2
// rules file, apply a proposal, and run the phone's update checks (all but the signature).
//
// It must behave exactly like core/ (RuleSet.toV2Json, Proposal.applyTo,
// RuleUpdateValidator.contentProblems). tools/publisher-parity checks this on every push.
// No imports: runs in Supabase Edge Functions (Deno) and in plain Deno tests.

export interface Category {
  id: string;
  weight: number;
  description: string;
  keywords: string[];
  hardSignal: boolean;
}

export interface MobileProfile {
  repeatHitFactor: number;
  categoryCapFactor: number;
  softCap: number;
  displayCap: number;
  hardSignalHeuristics: string[];
  demotedPhrases: Map<string, number>; // Map keeps insertion order for every key
  looseMatching: boolean;
  looseFactor: number;
  looseExtraWindow: number;
}

export interface RuleSet {
  version: number;
  publishedAt: string | null;
  thresholds: { medium: number; high: number };
  categories: Category[];
  mobileProfile: MobileProfile | null;
  blocklist: { domains: string[]; senders: string[] };
}

export const REQUIRED_CATEGORIES = [
  "financial_high_risk", "urgency_tactics", "relationship_manipulation", "location_red_flags",
  "payment_request_tactics", "fake_invoice_scam", "account_threat_scam", "credential_phishing",
  "gift_card_scam", "impersonation_scam", "crypto_investment_scam", "sextortion_scam",
  "fake_job_scam", "gambling_spam", "health_scam", "fake_software",
];

export const MAX_WEIGHT = 100;
const DEFAULT_WEIGHT = 10;

export function defaultMobileProfile(): MobileProfile {
  return {
    repeatHitFactor: 0.5,
    categoryCapFactor: 2.0,
    softCap: 70,
    displayCap: 100,
    hardSignalHeuristics: ["link_ip_found", "link_domain_mismatch", "blocklisted_domain", "blocklisted_sender", "web_link"],
    demotedPhrases: new Map(),
    looseMatching: true,
    looseFactor: 0.75,
    looseExtraWindow: 3,
  };
}

function fail(message: string): never {
  throw new Error(message);
}

function wholeNumber(name: string, v: unknown): number {
  return typeof v === "number" && Number.isInteger(v) ? v : fail(`${name} must be a whole number`);
}

function weightOf(id: string, w: unknown): number {
  if (w === undefined || w === null || w === 0) return DEFAULT_WEIGHT;
  if (typeof w !== "number") fail(`Category '${id}' weight must be a number`);
  if (!Number.isInteger(w)) fail(`Category '${id}' weight must be a whole number`);
  return w;
}

function strings(name: string, v: unknown): string[] {
  if (v === undefined || v === null) return [];
  if (!Array.isArray(v)) fail(`${name} must be a list`);
  return v.map((s) => (typeof s === "string" ? s : fail(`${name} must hold strings`)));
}

/** Reads a format 2 rules file (the publisher never handles the legacy format). */
export function parseRules(text: string): RuleSet {
  const root = JSON.parse(text);
  if (typeof root !== "object" || root === null || Array.isArray(root)) fail("Rules must be a JSON object");
  if (root.format !== 2) fail(`Unsupported rules format: ${root.format}`);
  const version = wholeNumber("version", root.version);
  const t = root.thresholds ?? fail("thresholds are missing");
  const thresholds = { medium: wholeNumber("thresholds.medium", t.medium), high: wholeNumber("thresholds.high", t.high) };
  if (!Array.isArray(root.categories)) fail("categories must be a list");
  const categories: Category[] = root.categories.map((c: Record<string, unknown>) => {
    const id = typeof c.id === "string" ? c.id : fail("Each category needs an id");
    return {
      id,
      weight: weightOf(id, c.weight),
      description: typeof c.description === "string" ? c.description : "",
      keywords: strings(`Category '${id}' keywords`, c.keywords),
      hardSignal: c.hard_signal === true,
    };
  });
  const seen = new Set<string>();
  for (const c of categories) {
    if (seen.has(c.id)) fail(`Category '${c.id}' appears twice`);
    seen.add(c.id);
  }
  let mobileProfile: MobileProfile | null = null;
  if (root.mobile_profile) {
    const p = root.mobile_profile;
    const d = defaultMobileProfile();
    mobileProfile = {
      repeatHitFactor: p.repeat_hit_factor ?? d.repeatHitFactor,
      categoryCapFactor: p.category_cap_factor ?? d.categoryCapFactor,
      softCap: p.soft_cap !== undefined ? wholeNumber("soft_cap", p.soft_cap) : d.softCap,
      displayCap: p.display_cap !== undefined ? wholeNumber("display_cap", p.display_cap) : d.displayCap,
      hardSignalHeuristics: p.hard_signal_heuristics ? strings("hard_signal_heuristics", p.hard_signal_heuristics) : d.hardSignalHeuristics,
      demotedPhrases: new Map(
        Object.entries(p.demoted_phrases ?? {}).map(([k, v]) => [k, wholeNumber(`demoted_phrases.${k}`, v)]),
      ),
      looseMatching: typeof p.loose_matching?.enabled === "boolean" ? p.loose_matching.enabled : d.looseMatching,
      looseFactor: p.loose_matching?.factor ?? d.looseFactor,
      looseExtraWindow: p.loose_matching?.extra_window !== undefined
        ? wholeNumber("loose_matching.extra_window", p.loose_matching.extra_window) : d.looseExtraWindow,
    };
  }
  const b = root.blocklist ?? {};
  return {
    version,
    publishedAt: typeof root.published_at === "string" ? root.published_at : null,
    thresholds,
    categories,
    mobileProfile,
    blocklist: {
      domains: [...new Set(strings("blocklist.domains", b.domains).map((s) => s.toLowerCase()))],
      senders: [...new Set(strings("blocklist.senders", b.senders).map((s) => s.trim().toLowerCase()))],
    },
  };
}

// JSON writer matching Kotlin MiniJson.stringify(indent = 2) for the values a rules file holds.
function writeJson(v: unknown, depth: number): string {
  const pad = (d: number) => "\n" + "  ".repeat(d);
  if (v === null) return "null";
  if (typeof v === "string") return writeString(v);
  if (typeof v === "boolean") return String(v);
  if (typeof v === "number") {
    if (!Number.isFinite(v)) fail(`JSON cannot hold ${v}`);
    return String(v); // JS writes 2.0 as 2 and 0.5 as 0.5, as the Kotlin writer does
  }
  if (Array.isArray(v)) {
    if (v.length === 0) return "[]";
    return "[" + v.map((x) => pad(depth + 1) + writeJson(x, depth + 1)).join(",") + pad(depth) + "]";
  }
  const entries = v instanceof Map ? [...v.entries()] : Object.entries(v as object);
  if (entries.length === 0) return "{}";
  return "{" + entries.map(([k, x]) => pad(depth + 1) + writeString(k) + ": " + writeJson(x, depth + 1)).join(",") +
    pad(depth) + "}";
}

function writeString(s: string): string {
  let out = '"';
  for (const ch of s) {
    const c = ch.charCodeAt(0);
    if (ch === '"') out += '\\"';
    else if (ch === "\\") out += "\\\\";
    else if (ch === "\n") out += "\\n";
    else if (ch === "\r") out += "\\r";
    else if (ch === "\t") out += "\\t";
    else if (c < 0x20) out += "\\u" + c.toString(16).padStart(4, "0");
    else out += ch;
  }
  return out + '"';
}

/** Same bytes as Kotlin RuleSet.toV2Json(). */
export function toV2Json(r: RuleSet): string {
  const root = new Map<string, unknown>([
    ["format", 2],
    ["version", r.version],
    ["published_at", r.publishedAt],
    ["thresholds", new Map([["medium", r.thresholds.medium], ["high", r.thresholds.high]])],
    ["categories", r.categories.map((c) => new Map<string, unknown>([
      ["id", c.id], ["weight", c.weight], ["description", c.description],
      ["hard_signal", c.hardSignal], ["keywords", c.keywords],
    ]))],
  ]);
  if (r.mobileProfile) {
    const p = r.mobileProfile;
    root.set("mobile_profile", new Map<string, unknown>([
      ["repeat_hit_factor", p.repeatHitFactor],
      ["category_cap_factor", p.categoryCapFactor],
      ["soft_cap", p.softCap],
      ["display_cap", p.displayCap],
      ["hard_signal_heuristics", p.hardSignalHeuristics],
      ["demoted_phrases", p.demotedPhrases],
      ["loose_matching", new Map<string, unknown>([
        ["enabled", p.looseMatching], ["factor", p.looseFactor], ["extra_window", p.looseExtraWindow],
      ])],
    ]));
  }
  root.set("blocklist", new Map([
    ["domains", [...r.blocklist.domains].sort()],
    ["senders", [...r.blocklist.senders].sort()],
  ]));
  return writeJson(root, 0) + "\n";
}

export function keywordCount(r: RuleSet): number {
  return r.categories.reduce((n, c) => n + c.keywords.length, 0);
}

// ---- proposals ----------------------------------------------------------------------------

export type Change =
  | { op: "add_keywords"; category: string; keywords: string[] }
  | { op: "remove_keywords"; category: string; keywords: string[] }
  | { op: "set_weight"; category: string; weight: number }
  | { op: "add_category"; category: string; weight: number; description?: string; hard_signal?: boolean; keywords: string[] }
  | { op: "demote"; phrase: string; weight: number }
  | { op: "blocklist_add"; domains?: string[]; senders?: string[] }
  | { op: "blocklist_remove"; domains?: string[]; senders?: string[] };

// Kotlin: trim(), then Java's \s (ASCII whitespace only) collapsed to one space, then lowercase.
const clean = (k: string) => k.trim().replace(/[ \t\n\x0B\f\r]+/g, " ").toLowerCase();

/** Checks a changes list has the shape Kotlin Proposal.parse accepts. Throws with a reason if not. */
export function checkChanges(changes: unknown): Change[] {
  if (!Array.isArray(changes)) fail("'changes' must be a list");
  for (const c of changes) {
    const str = (k: string) => (typeof c[k] === "string" ? c[k] : fail(`'${k}' is missing`));
    switch (c?.op) {
      case "add_keywords":
      case "remove_keywords":
        str("category"); strings("'keywords'", c.keywords); break;
      case "set_weight":
        str("category"); wholeNumber("'weight'", c.weight); break;
      case "add_category":
        str("category"); wholeNumber("'weight'", c.weight); strings("'keywords'", c.keywords); break;
      case "demote":
        str("phrase"); wholeNumber("'weight'", c.weight); break;
      case "blocklist_add":
      case "blocklist_remove":
        strings("'domains'", c.domains); strings("'senders'", c.senders); break;
      default:
        fail(`Unknown change '${c?.op}'`);
    }
  }
  return changes as Change[];
}

/** Same as Kotlin Proposal.applyTo: returns new rules with the same version. */
export function applyChanges(rules: RuleSet, changes: Change[]): RuleSet {
  const cats = rules.categories.map((c) => ({ ...c, keywords: [...c.keywords] }));
  const base = rules.mobileProfile ?? defaultMobileProfile();
  const profile: MobileProfile = { ...base, demotedPhrases: new Map(base.demotedPhrases) };
  const domains = new Set(rules.blocklist.domains);
  const senders = new Set(rules.blocklist.senders);
  const index = (id: string) => {
    const i = cats.findIndex((c) => c.id === id);
    return i >= 0 ? i : fail(`No category '${id}'`);
  };
  for (const ch of changes) {
    switch (ch.op) {
      case "add_keywords": {
        const c = cats[index(ch.category)];
        for (const k of ch.keywords.map(clean)) if (!c.keywords.includes(k)) c.keywords.push(k);
        break;
      }
      case "remove_keywords": {
        const i = index(ch.category);
        const gone = new Set(ch.keywords.map(clean));
        cats[i].keywords = cats[i].keywords.filter((k) => !gone.has(k));
        break;
      }
      case "set_weight":
        cats[index(ch.category)].weight = ch.weight;
        break;
      case "add_category":
        if (cats.some((c) => c.id === ch.category)) fail(`Category '${ch.category}' already exists`);
        cats.push({
          id: ch.category,
          weight: ch.weight,
          description: ch.description ?? "",
          keywords: [...new Set(ch.keywords.map(clean))],
          hardSignal: ch.hard_signal ?? false,
        });
        break;
      case "demote":
        profile.demotedPhrases.set(clean(ch.phrase), ch.weight);
        break;
      case "blocklist_add":
        (ch.domains ?? []).forEach((d) => domains.add(d.trim().toLowerCase()));
        (ch.senders ?? []).forEach((s) => senders.add(s.trim().toLowerCase()));
        break;
      case "blocklist_remove":
        (ch.domains ?? []).forEach((d) => domains.delete(d.trim().toLowerCase()));
        (ch.senders ?? []).forEach((s) => senders.delete(s.trim().toLowerCase()));
        break;
    }
  }
  return { ...rules, categories: cats, mobileProfile: profile, blocklist: { domains: [...domains], senders: [...senders] } };
}

// ---- update checks ------------------------------------------------------------------------

/** Same reasons, in the same order and words, as Kotlin RuleUpdateValidator.contentProblems. */
export function contentProblems(r: RuleSet, current: RuleSet | null, maxKeywordDrop = 0.2): string[] {
  const reasons: string[] = [];
  if (r.version <= 0) reasons.push("Not a format 2 file with a version number");
  if (current && r.version <= current.version) reasons.push(`Version ${r.version} is not newer than ${current.version}`);
  const present = new Set(r.categories.map((c) => c.id));
  const missing = REQUIRED_CATEGORIES.filter((id) => !present.has(id));
  if (missing.length) reasons.push(`Required categories missing: ${missing.join(", ")}`);
  const { medium, high } = r.thresholds;
  if (!(medium >= 1 && medium < high)) reasons.push(`Thresholds must be 0 < medium < high (got ${medium}, ${high})`);
  for (const c of r.categories) {
    if (c.weight < 1 || c.weight > MAX_WEIGHT) reasons.push(`Category '${c.id}' weight ${c.weight} is outside 1 to ${MAX_WEIGHT}`);
    if (c.keywords.length === 0) reasons.push(`Category '${c.id}' has no keywords`);
    const bad = c.keywords.find((k) => k.trim() === "" || k !== k.trim() || k !== k.toLowerCase());
    if (bad !== undefined) reasons.push(`Category '${c.id}' has a keyword that is blank, padded or not lowercase: "${bad}"`);
  }
  const p = r.mobileProfile;
  if (p) {
    if (!(p.repeatHitFactor >= 0 && p.repeatHitFactor <= 1)) reasons.push("repeat_hit_factor must be 0 to 1");
    if (p.categoryCapFactor < 1) reasons.push("category_cap_factor must be at least 1");
    if (!(p.softCap >= 1 && p.softCap < high)) reasons.push("soft_cap must be below the high threshold");
    if (p.displayCap < high) reasons.push("display_cap must be at least the high threshold");
    if (!(p.looseFactor >= 0 && p.looseFactor <= 1)) reasons.push("loose_matching.factor must be 0 to 1");
    if (!(Number.isInteger(p.looseExtraWindow) && p.looseExtraWindow >= 0 && p.looseExtraWindow <= 10)) {
      reasons.push("loose_matching.extra_window must be 0 to 10");
    }
    for (const [k, w] of p.demotedPhrases) {
      if (w < 0 || w > MAX_WEIGHT) {
        reasons.push(`Demoted phrase "${k}" has a weight outside 0 to ${MAX_WEIGHT}`);
        break;
      }
    }
  }
  if (current && keywordCount(current) > 0) {
    const drop = 1 - keywordCount(r) / keywordCount(current);
    if (drop > maxKeywordDrop) {
      reasons.push(`Keyword count drops from ${keywordCount(current)} to ${keywordCount(r)} (more than ${Math.trunc(maxKeywordDrop * 100)}%)`);
    }
  }
  return reasons;
}

// ---- signing ------------------------------------------------------------------------------

function fromBase64(s: string): Uint8Array<ArrayBuffer> {
  return Uint8Array.from(atob(s.replace(/\s+/g, "")), (c) => c.charCodeAt(0));
}

function toBase64(bytes: Uint8Array): string {
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s);
}

/** Imports the base64 PKCS#8 P-256 private key made by `rules-cli keygen`. */
export function importPrivateKey(pkcs8Base64: string): Promise<CryptoKey> {
  return crypto.subtle.importKey("pkcs8", fromBase64(pkcs8Base64), { name: "ECDSA", namedCurve: "P-256" }, false, ["sign"]);
}

/** ECDSA P-256 / SHA-256 over the exact bytes. WebCrypto gives raw r||s, which the phone accepts. */
export async function signRawBase64(bytes: Uint8Array<ArrayBuffer>, key: CryptoKey): Promise<string> {
  const sig = await crypto.subtle.sign({ name: "ECDSA", hash: "SHA-256" }, key, bytes);
  return toBase64(new Uint8Array(sig));
}

export async function sha256Hex(bytes: Uint8Array<ArrayBuffer>): Promise<string> {
  const d = new Uint8Array(await crypto.subtle.digest("SHA-256", bytes));
  return [...d].map((b) => b.toString(16).padStart(2, "0")).join("");
}
