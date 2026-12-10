# Rules backend ("the brain")

Where the scam keywords live, how they change and how phones get them.

```
 AI agent (Phase B, weekly)   Jon        households (Phase C)
            \                  |              /
             v                 v             v
        proposals ── evaluate on test set ── review at admin.scam-alarm.com
                                   |  Jon approves
                                   v
          publisher (Supabase Edge Function): apply, run update checks, sign
                                   |
                                   v
          public bucket "rules": manifest.json + v<N>/rules.json
                                   |
                                   v
          phone: check signature and update rules, keep last good file
```

## What is built (step 2, local parts)

| Part | Where |
|---|---|
| Format 2 rules, mobile scoring, signature checks, update checks, proposals | `core/` (pure Kotlin, also used by the app) |
| Phone's starting rules, version 2 (extension keywords + mobile profile + Jon's approved phone categories) | `core/src/main/resources/scam_rules_v2.json` |
| Rules tool (evaluate, validate, apply, keygen, sign, verify, migrate) | `rules-cli/` |
| Test set: made-up messages | `testset/testset.json` |
| Approved proposals already in the rules | `proposals/applied/` |
| New proposals waiting for Jon (checked on every push) | `proposals/*.json` |
| Database tables, security and the public bucket | `backend/supabase/migrations/0001_rules_backend.sql` |
| Publisher (Supabase Edge Function) | `backend/supabase/functions/publish-rules/` |
| TypeScript copy of the rules code, checked against Kotlin on every push | `backend/supabase/functions/_shared/rules.ts`, `tools/publisher-parity/` |
| Daily blocklist publish | `backend/supabase/migrations/0002_daily_publish.sql` |
| Checks on every push | `.github/workflows/rules-check.yml` |

Still to build: the review screen at admin.scam-alarm.com and the app's download step.

## What phones download

Everything is in the public `rules` bucket:

- `manifest.json`: `{"version": 12, "rules": "v12/rules.json", "signature": "<base64>", "sha256": "<hex>"}`. Cached for 60 seconds.
- `v12/rules.json`: the signed rules file. It never changes once written.

The phone reads the manifest. If `version` is higher than its own, it downloads the file and runs the update checks: the signature (from the manifest) and the rest. It keeps its last good file if anything fails.

## Publisher

| Call (POST JSON) | Who | What |
|---|---|---|
| `{"action":"bootstrap","rules":"<scam_rules_v2.json text>"}` | admin, once | Publishes the app's bundled rules as the first version. |
| `{"action":"publish","proposal_id":"<uuid>"}` | admin | Applies an **approved** proposal and publishes the next version. Blocklist changes in it go into the blocklist table. |
| `{"action":"rollback","version":7}` | admin | Publishes version 7's rules again as a new version, with today's live blocklist. |
| `{"action":"daily"}` | daily job | Publishes a new version only if the live blocklist changed. |

Every publish runs the phone's update checks first and refuses with the reasons if one fails; nothing is written. The blocklist table is the source of truth: each new version carries every **live** entry.

## Rules tool

Run from the repo root:

```bash
gradle -q :rules-cli:run --args="evaluate core/src/main/resources/scam_rules_v2.json testset/testset.json proposals/my-proposal.json"
```

| Command | What it does |
|---|---|
| `evaluate <rules> <testset> [proposal]` | Scores the test set. With a proposal it lists: newly found scams, newly flagged by mistake, scams no longer found, mistakes fixed, still missed. It fails if anything gets worse or the update checks fail. |
| `compare <a> <b> <testset>` | Scores the test set with two rules files and shows every change. |
| `explain <rules> <text>` | Shows every keyword and check a message sets off, marking loose matches. |
| `validate <new> [current]` | Runs the phone's update checks (not the signature). |
| `apply <rules> <proposal> <out> [version]` | Writes the new rules with the next version number. |
| `keygen <private-out> <public-out>` | Makes a P-256 key pair. It never overwrites an existing key. |
| `sign <rules> <private-key> [sig-out]` | Signs a file (base64 raw r\|\|s, the same format as the publisher). |
| `verify <rules> <sig> <public-key>` | Checks a signature. |
| `migrate-v1 <legacy> <out>` | Turns the extension's rules into format 2. |

## Set up Supabase (Jon, by hand)

1. Go to supabase.com/dashboard, signed in to the **Scam Alarm** account.
2. **New project**. Name: `scam-alarm-rules`. Region: **West EU (London)**. Generate a database password and save it in your password manager.
3. Wait until the project says it is ready.
4. Left menu: **SQL Editor**, then **New query**.
5. Open `backend/supabase/migrations/0001_rules_backend.sql` on GitHub, click **Raw**, and copy all of it.
6. Paste it into the query box and click **Run**. You should see "Success. No rows returned". It is safe to run again.
7. Check it worked:
   - **Table Editor** shows 5 tables: admins, proposals, rule_versions, test_messages, blocklist_entries. Each has a shield marked "RLS enabled".
   - **Storage** shows a bucket called `rules`, marked Public.
8. Stop there until the publisher steps below.

## Set up the publisher (Jon, by hand, after the steps above)

You need the project open in Android Studio (it has Java) and Node.js installed.

1. **Make the signing key pair.** In Android Studio's Terminal, from the project folder:
   ```bash
   ./gradlew -q :rules-cli:run --args="keygen $HOME/scam-alarm-private.key $HOME/scam-alarm-public.key"
   ```
   This writes both files to your home folder, outside the project, so they can't be committed. Keep `scam-alarm-private.key` in your password manager. Anyone with it could sign rules your app trusts.
2. **Add the function secrets.** In Supabase: **Edge Functions**, then **Secrets**. Add:
   - `RULES_SIGNING_KEY`: the text inside `scam-alarm-private.key`
   - `RULES_PUBLIC_KEY`: the text inside `scam-alarm-public.key`
   - `PUBLISHER_CRON_SECRET`: a long random password from your password manager
3. **Deploy the function.** From the project's `backend` folder:
   ```bash
   npx supabase login
   ```
   ```bash
   npx supabase link --project-ref <PROJECT-REF>
   ```
   ```bash
   npx supabase functions deploy publish-rules --no-verify-jwt
   ```
   `--no-verify-jwt` is correct here: the function checks every caller itself.
4. **Turn on the daily job.** Open `backend/supabase/migrations/0002_daily_publish.sql` and replace `<PROJECT-REF>` and `<PUBLISHER-CRON-SECRET>` in your copy. Do not save the secret into the repo. Paste it into the SQL Editor and click **Run**.
5. **Send Claude the public key** (`scam-alarm-public.key`; it is safe to share). It goes into the app. Never send the private key.

Adding yourself as an admin and the first publish (bootstrap) happen with the review screen.

Nothing here holds real message text. The test set is made up. Blocklist entries hold only a web domain or a sender.

## How phones download new rules

`core/.../RuleUpdater.kt` (pure Kotlin, tested on the JVM). Decisions (Jon, 10 Dec 2026):

- Phones check every **6 hours**. They read `manifest.json` (a few hundred bytes) and download
  `v<N>/rules.json` only when the manifest names a newer version.
- The download must match the manifest's SHA-256, carry a valid signature from the publisher's key,
  and pass the phone's update checks (newer version, 16 required categories, no more than 20% of
  keywords dropped, valid weights and limits). Any problem: the phone keeps the rules it has.
- The accepted file and its signature are saved together (written to a temporary file, then
  renamed). At start the phone uses the saved file only if its signature still checks out and it
  is at least as new as the rules built into the app.
- **No public key in the app, no downloads.** `RulesPublicKey.BASE64` is empty until Jon sends
  the public key (made in setup step 2 above). Then it goes in that one place.
- Base address for the Android app (step 3):
  `https://<project-ref>.supabase.co/storage/v1/object/public/rules/`.

Check a copy of the bucket the way a phone would:

```bash
./gradlew -q :rules-cli:run --args="check-download <bucket-folder> <public-key-file>"
```

The parity check (`tools/publisher-parity/check.sh`, in CI) runs the real publisher into a folder,
then the phone's downloader against it: it must accept it, and refuse another key or a changed file.
