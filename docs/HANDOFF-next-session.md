# Handoff: where we are (10 Dec 2026)

## Done
- **Step 1 (scoring core)**: approved state, 116/116 tests passing (`gradle :core:test`).
  - `core/`: MiniJson, RuleSet (16 required categories), TextNormaliser, LinkAnalyser, ScamScorer.
  - Two modes: `EXTENSION_COMPATIBLE` (same scores as content.js v22, quirks kept) and `MOBILE`
    (keeps ' and %, folds accents, counts duplicate keywords once).
  - `scam_rules.json` = the extension's rules object, unchanged (25 categories, 2,049 keywords).
  - Parity fixtures come from the extension's own scorer run in Node: `tools/node-parity/`.
  - `app/` is a minimal Compose shell; only included when an Android SDK is present.
    Not yet compiled (Google Maven is blocked in the cloud container): Jon to open in Android Studio.
  - Expected scores were generated from a verbatim copy of content.js's scorer. To confirm against
    the real file: copy it to `extension-reference/content.js` (git-ignored, holds the Web Risk key) and run
    `node tools/node-parity/generate_expected.js extension-reference/content.js`.

## Decided by Jon (do not reopen)
- test_content.js not ported (string checks only); scoring tests instead.
- Required categories: the 16 in test_content.js (incl. fake_software, gambling_spam).
- Duplicate keywords: count twice in extension mode, once in mobile mode.
- **Step 2 is now Phase A of the rules backend ("the brain")**:
  - Versioned rules + update checks in core (signature, 16 required categories, sharp keyword-count drop,
    valid thresholds) and the spec's mobile weighting (extra hits +50% capped 2x; cap 70 without a hard
    signal; chat-noisy phrases demoted).
  - Kotlin test tool: runs the test set on current vs proposed rules ("newly catches / newly flags by mistake"),
    run by GitHub Actions per proposal.
  - Supabase: a **new project "scam-alarm-rules", London (eu-west-2)**, in Jon's **Scam Alarm** Supabase account
    (NOT the "Jonathans" org / last-match-recap project). Tables: rules, published versions, proposals,
    test messages, blocklists. Only Jon's login can change anything.
  - Review screen at **admin.scam-alarm.com** on Vercel (separate from scam-alarm.com). Show Jon a preview first.
  - Publisher signs the rules file; **private key in Supabase secrets**, public key in the app.
  - Test set: **made-up everyday messages for now** (+ the 36 step-1 samples); real ones can be added later.
  - Phones only: the Chrome extension does NOT download live rules yet (later as content.js v3.0, with approval).
  - Approvals as spec: Jon approves every keyword/weight/category change; blocklist entries confirmed by trusted
    feeds or 3+ households go live on their own and Jon can remove them.
- Phase B (after step 2): weekly AI agent (Managed Agents, Claude Opus 5.5, web search) that only drafts proposals.
- Phase C: phone reports and "Not a scam" taps feed in (needs app step 7).

## Next
1. Confirm the Supabase connector now points at the Scam Alarm account (list organisations/projects).
2. Ask Jon (multiple-choice question format, always) to confirm creating "scam-alarm-rules" in London, then create it.
3. Start step 2 with the local parts first: core rules format v2 + checks + signing verification + test tool.

## How Jon works
- Always ask questions with the multiple-choice question tool.
- Show a preview before any visual change. Changes to scam-alarm.com need his "approve".
- Never edit extension-reference/. Never commit content.js or any secret.
