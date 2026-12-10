# Scam Alarm Android: build handoff for Claude Code

Written 9 Dec 2026, design approved 9 Dec. Read this first, then the spec, then open the design canvas.

## Sources of truth
- Spec (Product, Design, Tech tabs): https://claude.ai/artifact/Np77CpxcoCFiE4N769Qa74
- Screens canvas (all boards, tokens, states): https://claude.ai/artifact/UVvhYQhPDPe3f62ev4gHdW
- Landing and waitlist: android.scam-alarm.com (done, built in Claude Code)
- Chrome extension code (scoring source): extension-reference/ in this pack (content.js, background.js, manifest.json, test_content.js)

If the spec and the canvas disagree, the spec wins on behaviour and the canvas wins on look. Tell Jon about any mismatch instead of picking silently.

## What we are building
Android app (Kotlin, Jetpack Compose, phones and tablets) that reads notifications from every app through NotificationListenerService, scores them on the device, warns the protected person, and alerts a guardian. Two roles on one app: guardian sets up, protected person (older adult or teen 13 to 17) does nothing afterwards.

## Decisions already made (do not reopen)
- Warnings: medium = heads-up notification; high = bottom panel, about half the screen, over other apps (needs "Display over other apps"); original notification hidden; Why screen shows only Scam Alarm's copy.
- Copy: say "found", never "stopped" or "blocked". Name the guardian, never "your guardian". "Waiting for Sarah" for a hold, "take a minute" for a pause. Say "web link" (never "link" alone) for what the person taps: the person is Grandma or a teen. Sarah is only the example guardian name.
- Plans: Free = on-screen warnings, link checks, weekly summary (Sundays 18:00 phone time). Premium = instant guardian alerts (email plus push, no SMS) and Hold risky links. £3.99/mo or £34.99/yr (US $4.99/$39.99), no free trial. Play Billing in the app, Stripe on the web, same price, the app never links to web checkout. First 50 waitlist families get 1 year free, granted by the server.
- Web link checker: Scam Alarm becomes Android's default link handler. The app cannot set this itself: the person must tap "Set as default" on Android's own prompt. Onboarding step 4 offers it with "Skip for now"; if skipped or reverted, Home shows an amber "Web link checker is off" card that reopens the prompt.
- No Accessibility API, no SMS or caller role, no blocking or deleting, no reading chat history, no cloud AI scoring. Message text never leaves the phone.
- Under-13s out of scope.
- Design: Space Mono only. Tokens: text #101828, body #475467, page #F2F4F7, blue #1D4ED8, danger #B42318, amber #B54708 / #F79009, success #027A48. Material 3 restyled, dynamic colour off.
- Illustration style (approved): thin ink-line #101828, 3px stroke, round caps, white fills, soft circle #EEF2F6, small flat accents (#84ADFF blue, #12B76A green, #D92D20 red, #FEC84B amber). Icon tiles 40px, radius 12, tint background with a line icon. Used on onboarding, Home, Covered apps, screenshot check, Settings drill-ins and emails. Reuse the canvas assets and SVGs.
- Screenshot check moved into the MVP (Assumption in the spec: confirm text is read on the device).

## Screens on the canvas (all approved 9 Dec)
- Warnings: High (SMS), High (WhatsApp), Medium (heads-up), Why this looks like a scam.
- Onboarding: 1 Who uses this phone, 1b Teen consent, 2 Privacy, 3 Turn on 3 things (notifications, app notifications, display over other apps), 4 Web link checker (skippable), 5 Guardian, Premium alerts, All set.
- Home: normal (with Check a screenshot and guardian strip), first day, protection off, web link checker off. Settings. History. Covered apps. Check a screenshot (choose, result).
- Settings drill-ins: Web link checker, Trusted senders and sites (with error state), Plan (one screen to choose and buy Premium), Guardian detail.
- Link checks: Hold (waiting for guardian), Take a minute, Payment check, Real site scam message, Released, Guardian web page Allow or keep blocked.
- Guardian emails: weekly, instant alert, confirm, no report this week. Guardian web page: dashboard, choose alerts.

## Build order
1. **Shared scoring core.** Kotlin `core` module, pure JVM, no Android imports.
   - A first version was already started in an earlier chat on 1 Dec 2026: `scam_rules.json` (all content.js v22 categories plus 5 mobile categories), a dependency-free `MiniJson` reader, `RuleSet` (with the 16 REQUIRED_CATEGORIES (Jon confirmed 16, 10 Dec 2026) and update validation), a text normaliser, link analyser and scorer. **First check whether a `core/` folder with those files is already in the repo.** If yes, continue from it. If not, rebuild it from content.js: the keyword rules are inside the bundled file as a `JSON.parse("...")` string, and the scoring function is the one that lowercases the text, matches each keyword with word boundaries, adds the category weight per match, then adds the extra heuristics (IP address in text +30; link domain mismatch +15; display name vs sender mismatch +25); medium at 40, high at 80.
   - `extension-reference/test_content.js` is NOT a set of scoring tests. It only checks that the bundled extension file contains certain code strings and category names. Do not port it. Write new scoring unit tests instead, with expected scores produced by running the extension's own scorer in Node on a set of sample messages (real scam examples plus harmless ones).
   - Known quirk to preserve or fix on purpose: content.js strips apostrophes and % before matching, so keywords like "don't tell anyone" or "300% match" never fire in the extension. The mobile normaliser keeps them.
   - Do not edit the live extension.
2. **Rules file.** Versioned rules loaded by the scorer; reject an update missing any of the 16 required categories.
3. **App shell and design system.** Tokens, StatusLine, WeekCard, ScamRow, TaskCard, PlanRow, WarningPanel, MessageCard, plus the icon tile and spot illustration components.
4. **Notification pipeline.** Listener service, parser, deduplicator, hidden-content handling, Room storage.
5. **Onboarding.** Who uses this phone, teen consent, privacy, three permission tasks (notification access, app notifications, display over other apps), web link checker (skippable), guardian email, Premium screen, all set.
6. **Warnings.** Heads-up for medium, overlay panel for high, Why screen, History, Home (including first-day, off and link-checker-off states), Covered apps.
7. **Guardian alerts and weekly report.** Server side: confirmation link, alert email, weekly email, missed-week email. Premium gating.
8. **Share and screenshot check.**
9. **Plans and billing.** Play Billing, server-granted free year, Stripe-linked guardian email.
10. **Link gate and Hold risky links.** Last, because it is the biggest and Premium only.
11. **Guardian web app** (push alerts, no store install).

Ship milestone suggestion: steps 1 to 6 are a testable app with no backend.

## Risks to test early
- Overlay panel: Android 14 limits full-screen intents, so do not rely on them. Fallback if the permission is revoked is a heads-up notification plus a Home warning.
- Google Play review of the overlay permission and notification access: write the prominent disclosure carefully (copy is in the spec).
- A new personal Play account must run a closed test before production. Start that early.
- Sideloaded installs may grey out the Notification Access switch: onboarding shows the "Allow restricted settings" steps.
- Some apps hide notification content; count it, never score it.
- Default link handler: can only be set by the user on Android's prompt, and can be changed back later. Detect it and show the Home card.

## Secrets
content.js contains a hard-coded Google Web Risk API key and the alert server URL. Do not copy the key into the Android repo or commit it. Android link checks go through the server or a restricted key. Jon should also restrict the key in Google Cloud (allowed APIs and referrers).

## Design status
- Done and approved 9 Dec: every screen listed above, including the illustrated Onboarding 3 and 4, Home states, Covered apps and screenshot check, and the merged Plan screen.
- Still open: real app icons (placeholders on the canvas; official icons come from the phone at runtime). The Google Play payment sheet itself is Android's own, not designed.

## Jon needs to provide
- Final package name and app name for Play
- Play Console account status and who the closed-test testers are
- Logo files for the store listing
- Supabase project and Resend sender for alert emails (waitlist already uses them)
- Stripe account for the web checkout

## How Jon works
- Show a preview before any visual change, and ask choices as short multiple-choice questions.
- Any change to scam-alarm.com needs his "approve" before going live.
- Never break the Chrome extension's flagging UI or the guardian alert email when touching content.js. Name each content.js version by increment (v3.0, v3.1).
