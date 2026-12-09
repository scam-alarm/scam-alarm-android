# Scam Alarm Android

Kotlin, Jetpack Compose. Read `CLAUDE.md` and `docs/scam-alarm-android-build-handoff.md` first.

## Modules
- `core`: pure Kotlin/JVM scoring engine. No Android imports, no third-party libraries.
  - `RuleSet` and `scam_rules.json`: the Chrome extension's keyword rules (25 categories, 2,049 keywords), unchanged.
  - `ScamScorer`: port of content.js's scorer. `EXTENSION_COMPATIBLE` mode gives the same scores as the extension; `MOBILE` mode keeps apostrophes and %, folds accents and counts each keyword once.
  - `TextNormaliser`, `LinkAnalyser`, `MiniJson`.
- `app`: Android shell (Compose). Only included when an Android SDK is found (`sdk.dir` in `local.properties`, or `ANDROID_HOME`).

## Tests
```
./gradlew :core:test
```

Expected scores for the parity tests come from the extension's own scorer, run in Node:
```
node tools/node-parity/generate_expected.js                                # from the verbatim copy
node tools/node-parity/generate_expected.js extension-reference/content.js # from the real file, and checks the copy still matches
```

## Secrets
`extension-reference/content.js` holds a Google Web Risk key. It is git-ignored: never commit it.

## Rules backend (build step 2)

See [docs/rules-backend.md](docs/rules-backend.md) and [docs/rules-format-v2.md](docs/rules-format-v2.md).

```bash
gradle :core:test :rules-cli:test
```
