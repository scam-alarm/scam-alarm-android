# Scam Alarm Android: project rules for Claude Code

Read docs/scam-alarm-android-build-handoff.md first. It has the decisions, build order and risks.

- Spec: https://claude.ai/artifact/Np77CpxcoCFiE4N769Qa74
- Screens: https://claude.ai/artifact/UVvhYQhPDPe3f62ev4gHdW

## Rules
- Build one step at a time, in the order in the handoff. Stop after each step and show the test results. Do not start the next step until Jon says so.
- Before writing code for a step, give a short plan and list anything unclear or conflicting.
- Never edit anything in extension-reference/. It is a read-only copy of the live Chrome extension.
- The core module is pure Kotlin on the JVM with no Android imports and no third-party libraries.
- Tests must pass before every change is called done. Scoring changes need new tests.
- Never commit secrets. content.js holds a Google Web Risk key: do not copy it into the Android repo.
- Message text never leaves the phone. Guardian alerts carry risk level, sender, app and a plain-language reason only.
- No Accessibility API, no SMS or caller role, no blocking or deleting messages, no cloud AI scoring.
- App copy: say "found", never "stopped" or "blocked"; say "web link", not "link"; name the guardian, never "your guardian". The person using the phone is Grandma, Grandad or a teen: keep text short.
- Design: Space Mono only. Follow the canvas for look and the spec for behaviour. Tell Jon about any mismatch instead of picking silently.
