# Rules admin site (admin.scam-alarm.com)

A small Next.js site in `admin/`. It's where Jon reviews proposals, edits keywords, manages
the blocklist and rolls back versions. It only ever sees made-up test messages.

## What's on it

| Screen | What it does |
|---|---|
| Proposals | Waiting proposals, with their test-set results; recently decided ones. |
| Review | What changes, results on the 89 test messages, the phone's update checks, **Approve and publish** or Reject. |
| Rules | Find, add and remove keywords; change weights and turned-down chat words; add a category. Edits become a draft proposal ("Check on test set"). Categories can't be deleted. |
| Blocklist | Add a web domain or sender (live straight away), make a waiting entry live, remove one (it stays removed). |
| Versions | Every published version; roll back (sends old rules as a new version, keeping today's blocklist); the first publish. |

Test-set results come from `backend/supabase/functions/_shared/scorer.ts` and `evaluate.ts`, a
TypeScript copy of the phone's scoring. `tools/publisher-parity/check.sh` (in CI) checks they give
the same scores, levels and findings as the Kotlin core for every test message, a set of tricky
texts and every proposal.

## Practice mode

With no Supabase settings the site runs in **practice mode**: pretend data kept in the browser, and
publishing runs the real publisher code with a throwaway key. Nothing reaches phones. A yellow bar
says so. Use it to try the site before the Supabase project exists.

```bash
cd admin
npm install
npm run dev
```

Then open http://localhost:3000.

## Sign-in (real mode)

Email link, then a passkey, every time. Row-level security and the publish function also check
that the passkey was used (`0003_admin_passkey.sql`: `is_admin()` needs the session level `aal2`).
Someone who gets into the email inbox alone can't read or publish anything.

The first time, after the email link, the site asks you to set up a passkey on that device. Do
this straight after adding yourself as an admin: until a passkey is set up, the email link alone
lets someone set one up. After that, adding another passkey needs the first one.

## Setting it up (Jon)

Do these after the steps in `docs/rules-backend.md` (project, 0001 SQL, publisher, 0002 SQL).

1. **Passkey check in the database.** In the Supabase SQL Editor, paste
   `backend/supabase/migrations/0003_admin_passkey.sql` and click **Run**.
2. **Email link.** Authentication → URL Configuration: Site URL `https://admin.scam-alarm.com`;
   add `https://admin.scam-alarm.com/**` and `http://localhost:3000/**` to Redirect URLs.
   Authentication → Sign In / Providers: Email on; turn **off** "Allow new users to sign up".
3. **Passkeys as a second factor.** Authentication → Multi-Factor: turn on **WebAuthn**
   (it may be called Passkeys). Relying Party ID `admin.scam-alarm.com`; origins
   `https://admin.scam-alarm.com` (add `http://localhost:3000` to try it locally).
   Supabase marks WebAuthn as experimental, so the screen may look a little different.
4. **Add yourself.** Authentication → Users → Add user → your email. Then in the SQL Editor
   (replace the email):

   ```sql
   insert into public.admins (user_id, email)
   select id, email from auth.users where email = 'YOUR-EMAIL';
   ```

5. **Vercel.** Add New → Project → import `scam-alarm/scam-alarm-android`.
   - Root Directory: `admin`. Leave "Include files outside the root directory" on (the site uses
     the shared rules code and test set from the rest of the repo).
   - Environment variables (both public, from Supabase → Project Settings → API):
     `NEXT_PUBLIC_SUPABASE_URL` and `NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY`.
     **Never** add the service role key or the signing key here.
   - Deploy.
6. **Domain.** Vercel project → Settings → Domains → add `admin.scam-alarm.com`, then add the DNS
   record Vercel shows where scam-alarm.com's DNS is managed. This is a change to scam-alarm.com,
   so it waits for your "approve".
7. **First sign-in.** Open https://admin.scam-alarm.com, get the email link, set up your passkey.
   On Versions, click **Publish the first version** (the rules built into the app).

The publish function accepts calls only from `https://admin.scam-alarm.com` and
`http://localhost:3000` (see `ALLOWED_ORIGINS` in `functions/publish-rules/index.ts`). Vercel's
preview links aren't on that list, so use them in practice mode only.

## Checks

```bash
cd admin
npm run typecheck
npm test
npm run build
```

CI runs all three (job `admin-site`).

## Not built yet / known limits

- The "money, codes or logins" switch can only be set on a new category. Changing it on an
  existing category needs a new kind of proposal change (Kotlin, TypeScript and the update checks).
- No Test set screen: the 89 messages live in `testset/testset.json` and change through git, so CI
  checks every change to them.
- Sign-in hasn't been tried against a real Supabase project yet (there isn't one). Practice mode is
  tested end to end in a browser.
