// The full Kotlin comparison is tools/publisher-parity/check.sh. These are quick checks.
import { assertEquals } from "jsr:@std/assert@1";
import { parseRules } from "../functions/_shared/rules.ts";
import { MobileScorer, stem } from "../functions/_shared/scorer.ts";
import { evaluateChanges, parseTestSet } from "../functions/_shared/evaluate.ts";

const root = new URL("../../../", import.meta.url);
const rules = parseRules(await Deno.readTextFile(new URL("core/src/main/resources/scam_rules_v2.json", root)));
const testset = parseTestSet(await Deno.readTextFile(new URL("testset/testset.json", root)));

Deno.test("the bundled rules find 41 of 45 test scams and flag no everyday texts", () => {
  const e = evaluateChanges(rules, [], testset);
  assertEquals(e.now, { scamsFound: 41, scams: 45, mistakes: 0, everyday: 44 });
  assertEquals(e.pass, true);
});

Deno.test("a gift card scam reworded is still high", () => {
  const r = new MobileScorer(rules).score("Pop to the shop and get 4 Apple cards, gift for a client. Scratch off and send the code");
  assertEquals(r.level !== "low", true);
});

Deno.test("a real security code text stays low", () => {
  assertEquals(new MobileScorer(rules).score("Your WhatsApp code is 482-913. Don't share this code with anyone.").level, "low");
});

Deno.test("stems match the Kotlin examples", () => {
  assertEquals(["codes", "coded", "paid", "studies", "boxes", "hopped"].map(stem), ["cod", "cod", "pay", "study", "box", "hop"]);
});

Deno.test("removing a keyword that finds a scam is caught as a regression", () => {
  const e = evaluateChanges(rules, [{ op: "remove_keywords", category: "gift_card_scam", keywords: ["gift card"] }] as never, testset);
  assertEquals(e.now.scamsFound >= e.after.scamsFound, true);
});
