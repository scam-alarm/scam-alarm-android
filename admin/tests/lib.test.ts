import { beforeEach, describe, expect, it } from "vitest";
import {
  addCategory, addKeywords, emptyDraft, keepKeyword, removeKeyword, setDemote, setWeight, splitKeywords, toChanges, whereElse,
} from "../lib/draft.ts";
import { PracticeStore } from "../lib/practice-store.ts";
import { BUNDLED_RULES, parseRules } from "../lib/shared.ts";
import { cleanBlocklistValue } from "../lib/store.ts";
import { draftSummary, resultChips, splitSummary } from "../lib/words.ts";
import { evaluate } from "../lib/evaluation-hooks.ts";

const rules = BUNDLED_RULES;

describe("draft", () => {
  it("splits and cleans keywords", () => {
    expect(splitKeywords(" Steam  Wallet Code,\napple card codes, , steam wallet code")).toEqual(["steam wallet code", "apple card codes"]);
  });

  it("adds, removes, keeps and undoes keywords", () => {
    let d = addKeywords(emptyDraft(), rules, "gift_card_scam", ["steam card codes", "gift card"]);
    expect(d.added.gift_card_scam).toEqual(["steam card codes"]); // "gift card" is already there
    d = removeKeyword(d, "gift_card_scam", "scratch card");
    expect(toChanges(d)).toEqual([
      { op: "add_keywords", category: "gift_card_scam", keywords: ["steam card codes"] },
      { op: "remove_keywords", category: "gift_card_scam", keywords: ["scratch card"] },
    ]);
    d = keepKeyword(d, "gift_card_scam", "scratch card");
    d = removeKeyword(d, "gift_card_scam", "steam card codes"); // undo the add
    expect(toChanges(d)).toEqual([]);
  });

  it("a weight or turned-down value set back to the current one is no change", () => {
    let d = setWeight(emptyDraft(), rules, "gift_card_scam", 60);
    expect(toChanges(d)).toEqual([{ op: "set_weight", category: "gift_card_scam", weight: 60 }]);
    d = setWeight(d, rules, "gift_card_scam", 50);
    d = setDemote(d, rules, "nhs", 10);
    expect(toChanges(d)).toEqual([]);
  });

  it("new categories come first and can't clash", () => {
    const c = { id: "subscription_callback", description: "x", weight: 40, hardSignal: false, keywords: ["press 1 to cancel"] };
    const d = addCategory(emptyDraft(), rules, c);
    expect(toChanges(d)[0]).toMatchObject({ op: "add_category", category: "subscription_callback", hard_signal: false });
    expect(() => addCategory(d, rules, c)).toThrow();
    expect(() => addCategory(emptyDraft(), rules, { ...c, id: "gift_card_scam" })).toThrow();
  });

  it("says where else a keyword is", () => {
    expect(whereElse(rules, "gift card", "gift_card_scam")).toContain("financial_high_risk");
  });
});

describe("words", () => {
  it("summarises a draft per category", () => {
    expect(draftSummary([
      { op: "add_keywords", category: "gift_card_scam", keywords: ["a"] },
      { op: "remove_keywords", category: "gift_card_scam", keywords: ["b"] },
    ])).toBe("1 keyword added, 1 removed in Gift card scam");
  });

  it("splits a summary into title and body", () => {
    expect(splitSummary("Subscription texts: they say press 1")).toEqual({ title: "Subscription texts", body: "they say press 1" });
    expect(splitSummary("Short one")).toEqual({ title: "Short one", body: "" });
  });

  it("chips say what changes on the test set", () => {
    const e = evaluate(rules, [{ op: "remove_keywords", category: "new_number_family", keywords: rules.categories.find((c) => c.id === "new_number_family")!.keywords }]).evaluation!;
    expect(resultChips(e).map((c) => c.text).join(" | ")).toMatch(/no longer found|No change/);
  });
});

describe("blocklist values", () => {
  it.each([
    ["https://www.Fake-Parcel.com/pay?x=1", { kind: "domain", value: "fake-parcel.com" }],
    ["+44 7700 900999", { kind: "sender", value: "+447700900999" }],
    ["scam@bad.example", { kind: "sender", value: "scam@bad.example" }],
    ["hello", null],
    ["", null],
  ])("%s", (raw, want) => expect(cleanBlocklistValue(raw)).toEqual(want));
});

describe("practice store runs the real publisher", () => {
  let store: PracticeStore;
  beforeEach(() => {
    const mem = new Map<string, string>();
    store = new PracticeStore({ getItem: (k) => mem.get(k) ?? null, setItem: (k, v) => void mem.set(k, v) });
  });

  it("bootstrap, publish, rollback", async () => {
    expect(await store.liveRules()).toBeNull();
    const pending = (await store.listProposals()).find((p) => p.status === "pending")!;
    await expect(store.approveAndPublish(pending.id, "")).rejects.toThrow(/bootstrap first/);
    expect((await store.getProposal(pending.id))!.status).toBe("pending"); // put back

    expect(await store.bootstrap()).toBe(rules.version);
    const live = parseRules((await store.liveRules())!.text);
    expect(live.blocklist.domains).toContain("royalmail-redeliver.info");

    expect(await store.approveAndPublish(pending.id, "ok")).toBe(rules.version + 1);
    expect((await store.getProposal(pending.id))!.status).toBe("published");
    const v = parseRules((await store.liveRules())!.text);
    expect(v.categories.some((c) => c.id === "subscription_callback")).toBe(true);

    expect(await store.rollback(rules.version)).toBe(rules.version + 2);
    expect(parseRules((await store.liveRules())!.text).categories.some((c) => c.id === "subscription_callback")).toBe(false);
    expect((await store.listVersions()).map((x) => x.notes)[0]).toBe(`Rollback to version ${rules.version}`);
  });

  it("a proposal failing the phone's checks is not published", async () => {
    await store.bootstrap();
    const id = await store.saveDraft("drop", [{ op: "remove_keywords", category: "financial_high_risk", keywords: rules.categories.find((c) => c.id === "financial_high_risk")!.keywords }], null);
    await expect(store.approveAndPublish(id, "")).rejects.toThrow();
    expect((await store.getProposal(id))!.status).toBe("draft");
  });

  it("removed blocklist entries stay removed", async () => {
    await expect(store.addBlocklist("domain", "bt-billing-update.com")).rejects.toThrow(/stay removed/);
  });
});
