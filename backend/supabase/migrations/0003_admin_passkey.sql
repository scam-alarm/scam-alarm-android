-- Admins must have used their passkey in this sign-in, not just the email link (Jon, 9 Dec 2026).
-- Supabase marks a session 'aal2' once the passkey (WebAuthn second factor) is checked.
-- Every table policy and the publish-rules function go through is_admin(), so all of them
-- now need the passkey. Safe to run more than once.

create or replace function public.is_admin()
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select coalesce((select auth.jwt() ->> 'aal'), '') = 'aal2'
     and exists (select 1 from public.admins where user_id = (select auth.uid()));
$$;

revoke all on function public.is_admin() from public, anon;
grant execute on function public.is_admin() to authenticated;
