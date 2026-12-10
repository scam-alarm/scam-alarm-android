# Handoff: where we are (10 Dec 2026, updated after step 6)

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

- **Step 2 local parts** (branch `step-2-rules-backend`): 181/181 tests (`gradle :core:test :rules-cli:test`).
  - core: format 2 rules (`RuleSet.parse` reads both formats, `toV2Json`), MobileProfile scoring
    (+50% repeat hits capped 2x, soft cap 70 without a hard signal, display cap 100, demoted phrases, blocklist),
    `RulesSignature` (ECDSA P-256, raw r||s or DER), `RuleUpdateValidator`, `Proposal`, `MiniJson.stringify`.
  - `scam_rules_v2.json` = extension keywords + mobile profile (made by `migrate-v1`). The v1 file stays for parity.
  - `rules-cli/`: evaluate / validate / apply / keygen / sign / verify / migrate-v1.
  - `testset/testset.json` (89 made-up messages), `proposals/applied/0002-mobile-categories.json` (approved by Jon, now rules v2).
  - `backend/supabase/migrations/0001_rules_backend.sql` (checked in PGlite: re-runnable, RLS, auto-live blocklist).
  - `.github/workflows/rules-check.yml`. Docs: `docs/rules-backend.md`, `docs/rules-format-v2.md`.
  - Jon decided (10 Dec): hard-signal categories = the 7 set by migrate-v1; any web link is a hard signal;
    hard-signal categories add the full weight for every phrase (gift card text = 100, high).
  - Jon approved the 5 phone categories + 5 demotes (fixed 'earn 300', dropped 'to avoid a'): bundled rules are now v2.
  - Jon approved proposal 0003 (9 Dec 2026): turned down 'gift card', 'i'll pay you back', 'this is my new number', 'my new number', 'save this number'. Bundled rules are now version 3 (file name stays scam_rules_v2.json = format 2). Test set: 41/45 scams found, 0/44 everyday texts flagged. Hi Mum/Dad new-number examples now Medium (70), not High; Jon accepted this.
  - Admin site built (branch admin-site): `admin/` Next.js, practice mode without Supabase settings, sign-in = email link + passkey every time (`0003_admin_passkey.sql`: is_admin() needs aal2). Test-set results from a TypeScript copy of the phone scoring (`_shared/scorer.ts`, `evaluate.ts`), parity-checked against Kotlin in CI. Setup steps for Jon: `docs/admin-site.md`.
  - Admin site merged into main (10 Dec). Jon kept the 3 differences from the preview as built.
  - Rules download (10 Dec, branch rules-download): `RuleUpdater` in core; every 6 hours; no public key = no downloads (`RulesPublicKey.BASE64` is null until Jon sends his). Android wiring (WorkManager periodic 6h with network constraint, HTTPS RulesSource with size limit, FileRulesStorage in filesDir, swap the scorer's rules on Updated) is done with step 3, as the Android SDK can't be downloaded in this container.
  - Step 3 (10 Dec, branch step-3-design-system, waiting for Jon's OK): design system in `app/src/main/kotlin/com/scamalarm/app/ui/`
    (theme: SaColors/SaType/SaText, always light, text grows with the phone up to 1.3x; components: Basics.kt, Components.kt,
    SaIcons.kt; Space Mono + logo bundled). App shell (`ui/shell/`): Home (first day), History, Settings placeholder,
    test warning; Back returns Home. `SaText` gives text the browser's line box so spacing matches the canvas
    (Compose otherwise keeps the first line at Space Mono's full 1.481em height).
    Picture tests: Roborazzi 1.50.0 + Robolectric (`app/src/test/.../PictureTest.kt`, pictures in app/build/pictures).
    Roborazzi 1.81 needs Kotlin 2.3 metadata, so 1.50.0 is used until Kotlin is upgraded.
    Rules download wiring: `ScamAlarmApp` -> `Rules.init` (saved download or built-in) and `RulesCheckWorker`
    (WorkManager, every 6 h, network only) when `RulesConfig.BASE_URL` and `RulesPublicKey.BASE64` are set (both null now).
    `HttpsRulesSource`: HTTPS only, no redirects, size-limited. INTERNET permission added (rules only).
    Gradle reads Google's copy of Maven Central first (Jon, 10 Dec): Central blocks big Robolectric jars per address.
    CI job `android-app` runs the app tests and keeps the pictures (Jon, 10 Dec).
  - Step 3 merged into main (10 Dec).
  - Step 4 merged into main (10 Dec): notification pipeline.
    Core: `NotificationParser` (skips own app, ongoing, group summaries, own replies; big text first; inbox lines;
    MessagingStyle; marks hidden previews like "2 new messages" and cut-off text), `MessageFingerprint`,
    `ReportWeek` (weeks start Sunday 18:00 local), `MessagePipeline` (repeat -> hidden count -> checked count ->
    trusted sender -> score -> keep medium/high as `FoundScam`).
    App: `ScamListenerService` (one background thread, `requestRebind` on disconnect, `ListenerStatus` flow),
    `NotificationReader`, Room (`ScamAlarmDatabase`: alert, seen_message, trusted_sender, trusted_domain,
    weekly_count), `CleanupWorker` daily (fingerprints 3 days, finds 30 days). Home and History read Room.
    Jon (10 Dec): keep an 80-character preview on the phone; keep finds 30 days.
    No backup and no device transfer (data_extraction_rules.xml). Trusted domains are stored but not used by
    the scorer yet (that is a scoring change, needs tests). Warnings and hiding the original notification: step 6.
    Robolectric tests use a plain Application (app/src/test/resources/robolectric.properties).
  - Step 5 (10 Dec, branch step-5-onboarding, waiting for Jon's OK): onboarding.
    Screens (`onboarding/OnboardingScreens.kt`, canvas Onboard*): Who, Teen consent (teenagers only), Privacy,
    Turn on 3 things, Web link checker, Guardian, Premium, All set. `OnboardingFlow` = page order, Back, STEP x OF 5.
    `AppSettings` (DataStore "settings"): onboardingDone, personType, protectedName, teenConsentAt, guardian
    name + email, safeLinkBrowser. Shell shows onboarding until Done on All set.
    Step 3 checks are read again on every return to the app: notification access (detail page on Android 11+),
    POST_NOTIFICATIONS / app notifications, display over other apps. "SWITCH GREYED OUT?" help under the
    first task on Android 13+ (Jon, 10 Dec). Teen's phone is not checked until the teen agrees
    (`Settings.protectionAllowed`, checked by the listener); "I don't agree" goes back to step 1.
    Web link checker included now (Jon, 10 Dec): `WebLinkActivity` takes http/https VIEW (browser role via
    RoleManager on Android 10+). Until step 10 every web link goes straight to the chosen browser, unchecked.
    Jon (10 Dec): build later screens now, wire later: guardian email is sent in step 7, Get Premium buys in step 9.
    Copy: "a family member" instead of "your guardian" on Teen and Privacy (Jon, 10 Dec).
- **Step 6 (warnings)** on branch `step-6-warnings`, waiting for Jon:
    Medium risk: heads-up notification (channel "warnings", high importance), lock screen shows only
    "Possible scam message", actions Why? and OK. High risk: the original notification is hidden and a panel
    (`WarningOverlay`, TYPE_APPLICATION_OVERLAY) shows over other apps with the whole message; without
    "display over other apps" it falls back to a heads-up. Full message text is held in memory for the panel only,
    never stored (`MessageOutcome.Found.text`). Plain reasons: `core/ReasonText.kt` (all 30 categories + heuristics).
    Why screen (from warnings, History, Home) with "I know this sender" + UNDO. Home states: first day, normal,
    off, web link checker off, warnings off / smaller (amber cards, not on the canvas). Covered apps with the
    "quiet for 14 days" check (Room v2: `app_seen` table, migration 1->2 tested).
  - Known limits: hard-signal switch only on new categories; no Test set screen (testset.json via git); real sign-in untested until Jon's Supabase project exists.
    `migrate-v1` + `apply` of that proposal rebuilds the bundled file exactly (tested).

- **Publisher** (`backend/supabase/functions/publish-rules/`): bootstrap / publish / rollback / daily.
  Writes `v<N>/rules.json` (immutable) then `manifest.json` (version, path, signature, sha256).
  TypeScript copy of apply + checks in `_shared/rules.ts`; `tools/publisher-parity/check.sh` proves it matches Kotlin
  byte for byte (11 cases + cross-signing). 13 Deno tests with an in-memory store. Daily cron: `0002_daily_publish.sql`.
  Jon decided: TS copy + parity test; daily automatic blocklist publish; rollback = old rules, new version, live blocklist.

- **Admin preview** (not built yet): https://claude.ai/artifact/S5NoAZQcjyVZ3R1xPaedwQ — screens: Proposals, Review a
  proposal, Rules (Jon asked for a keyword management screen: browse categories, add/remove keywords, weights,
  money signal, chat words; edits form a draft proposal checked on the test set), Blocklist, Versions/rollback.
  Jon decided: email link + passkey sign-in; one-step "Approve and publish"; small Next.js app on Vercel.
  Waiting for Jon's approval of the preview's look.

- **Loose matching** (branch `loose-matching`, waiting for Jon's approval): phone keywords also match in any order,
  close together, endings ignored, 75% weight. Jon decided: any order close together; plurals + common endings;
  75% weight; no category deleting; matching before the admin site. Test set now 89 messages (45 scam / 44 everyday).
  Exact vs loose: 36 -> 41 scams found, 3 -> 3 everyday flagged (both runs flag the same 3: birthday gift card,
  "this is my new number", "pay you back for the tickets"). New CLI commands: compare, explain.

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
1. Jon creates "scam-alarm-rules" (London) by hand and pastes the SQL (steps in docs/rules-backend.md).
   Claude does not connect to that project.
2. Get Jon's answers on the open questions above (multiple-choice question tool).
3. Jon sets up the publisher (keygen, secrets, deploy, daily job: docs/rules-backend.md) and sends the PUBLIC key.
4. Jon's project address goes in `RulesConfig.BASE_URL`, his public key in `RulesPublicKey.BASE64`.
5. After Jon approves step 6: step 7 (guardian alerts) of the build handoff.

## How Jon works
- Always ask questions with the multiple-choice question tool.
- Show a preview before any visual change. Changes to scam-alarm.com need his "approve".
- Never edit extension-reference/. Never commit content.js or any secret.
