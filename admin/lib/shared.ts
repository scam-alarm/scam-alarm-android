// The rules code shared with the publisher (and checked against the phone's Kotlin code).
export {
  applyChanges, type Category, type Change, checkChanges, contentProblems, keywordCount, parseRules,
  REQUIRED_CATEGORIES, type RuleSet, toV2Json,
} from "../../backend/supabase/functions/_shared/rules.ts";
export { MobileScorer, type RiskLevel, type ScoreResult } from "../../backend/supabase/functions/_shared/scorer.ts";
export {
  type ChangeRow, type Evaluation, evaluateChanges, parseTestSet, scoreAll, type TestMessage, totals,
} from "../../backend/supabase/functions/_shared/evaluate.ts";

import { parseRules } from "../../backend/supabase/functions/_shared/rules.ts";
import { parseTestSet } from "../../backend/supabase/functions/_shared/evaluate.ts";
import { BUNDLED_RULES_TEXT } from "./generated/bundled-rules.ts";
import { TESTSET_TEXT } from "./generated/testset.ts";

export { BUNDLED_RULES_TEXT };
export const BUNDLED_RULES = parseRules(BUNDLED_RULES_TEXT);
/** Made-up messages from testset/testset.json. Changing them is a code change, checked by CI. */
export const TEST_MESSAGES = parseTestSet(TESTSET_TEXT);
