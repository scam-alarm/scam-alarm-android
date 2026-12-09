"use client";
import { useMemo } from "react";
import { useLoad } from "./app-context.tsx";
import { BUNDLED_RULES, type Change, evaluateChanges, parseRules, type RuleSet, scoreAll, TEST_MESSAGES, totals } from "./shared.ts";

/** The rules phones have now; before the first publish, the rules built into the app. */
export function useCurrentRules(): { rules: RuleSet | undefined; version: number | null; error: string | null } {
  const { data, error } = useLoad((s) => s.liveRules());
  const rules = useMemo(() => (data === undefined ? undefined : data ? parseRules(data.text) : BUNDLED_RULES), [data]);
  return { rules, version: data ? data.version : null, error };
}

export function evaluate(rules: RuleSet, changes: Change[]) {
  try {
    return { evaluation: evaluateChanges(rules, changes, TEST_MESSAGES), error: null };
  } catch (e) {
    return { evaluation: null, error: (e as Error).message };
  }
}

export const testTotals = (rules: RuleSet) => totals(scoreAll(rules, TEST_MESSAGES));
export const messageText = (id: string) => TEST_MESSAGES.find((m) => m.id === id)?.text ?? id;
