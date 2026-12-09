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
          public bucket "rules": latest.json + latest.json.sig, v<N>/...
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
| Checks on every push | `.github/workflows/rules-check.yml` |

Still to build: the publisher Edge Function, the review screen at admin.scam-alarm.com, and the app's download step.

## Rules tool

Run from the repo root:

```bash
gradle -q :rules-cli:run --args="evaluate core/src/main/resources/scam_rules_v2.json testset/testset.json proposals/my-proposal.json"
```

| Command | What it does |
|---|---|
| `evaluate <rules> <testset> [proposal]` | Scores the test set. With a proposal it lists: newly found scams, newly flagged by mistake, scams no longer found, mistakes fixed, still missed. It fails if anything gets worse or the update checks fail. |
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
8. Stop there. Adding yourself as an admin, the signing key and the publisher come next, with the review screen.

Nothing here holds real message text. The test set is made up. Blocklist entries hold only a web domain or a sender.
