-- Scam Alarm rules backend: tables, row-level security and the public "rules" bucket.
-- Paste into Supabase: SQL Editor > New query > paste all of this > Run.
-- Safe to run twice.
--
-- Privacy: no real message text is ever stored here. test_messages holds made-up
-- messages only. Blocklist entries hold a web domain or a sender, never message text.

-- People allowed to use admin.scam-alarm.com. Add Jon after he first signs in (see docs).
create table if not exists public.admins (
  user_id uuid primary key references auth.users (id) on delete cascade,
  email text not null,
  created_at timestamptz not null default now()
);

create or replace function public.is_admin()
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (select 1 from public.admins where user_id = (select auth.uid()));
$$;

-- Suggested rule changes, from Jon, the AI agent or (later) household reports.
create table if not exists public.proposals (
  id uuid primary key default gen_random_uuid(),
  slug text not null unique,
  summary text not null default '',
  source text not null check (source in ('jon', 'agent', 'households')),
  changes jsonb not null,                       -- the "changes" list, see docs/rules-format-v2.md
  evidence jsonb not null default '[]'::jsonb,  -- web links and notes on why
  evaluation jsonb,                             -- output of the evaluate check on the test set
  status text not null default 'pending'
    check (status in ('draft', 'pending', 'approved', 'rejected', 'published')),
  created_at timestamptz not null default now(),
  reviewed_by uuid references auth.users (id),
  reviewed_at timestamptz,
  review_note text
);
create index if not exists proposals_status_idx on public.proposals (status, created_at desc);

-- Every published rules file. Rolling back = publishing an old file again as a new version.
create table if not exists public.rule_versions (
  version bigint primary key check (version > 0),
  file_path text not null,          -- path in the "rules" bucket, e.g. v12/rules.json
  sha256 text not null,
  signature text not null,          -- base64 raw r||s, ECDSA P-256
  keyword_count integer not null,
  category_count integer not null,
  proposal_id uuid references public.proposals (id),
  notes text not null default '',
  published_by uuid references auth.users (id),
  published_at timestamptz not null default now()
);

-- Made-up messages every change is checked against.
create table if not exists public.test_messages (
  id text primary key,
  kind text not null check (kind in ('scam', 'harmless')),
  text text not null,
  note text not null default '',
  active boolean not null default true,
  created_at timestamptz not null default now()
);

-- Web domains and senders used by scammers.
-- Entries from a trusted feed, or reported by 3 or more households, go live on their own.
-- Jon can remove any entry; a removed entry stays removed.
create table if not exists public.blocklist_entries (
  id uuid primary key default gen_random_uuid(),
  kind text not null check (kind in ('domain', 'sender')),
  value text not null check (value = lower(btrim(value)) and value <> ''),
  source text not null check (source in ('trusted_feed', 'households', 'jon', 'agent')),
  feed_name text,
  household_reports integer not null default 0 check (household_reports >= 0),
  status text not null default 'pending' check (status in ('pending', 'live', 'removed')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  removed_by uuid references auth.users (id),
  removed_at timestamptz,
  unique (kind, value)
);

create or replace function public.blocklist_auto_live()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  new.updated_at := now();
  if new.status = 'removed' then
    if new.removed_at is null then new.removed_at := now(); end if;
    return new;
  end if;
  if new.source = 'trusted_feed' or new.household_reports >= 3 then
    new.status := 'live';
  end if;
  return new;
end;
$$;

drop trigger if exists blocklist_auto_live on public.blocklist_entries;
create trigger blocklist_auto_live
  before insert or update on public.blocklist_entries
  for each row execute function public.blocklist_auto_live();

-- Row-level security: only admins can read or change anything.
-- The publisher Edge Function uses the service role key, which bypasses RLS.
alter table public.admins enable row level security;
alter table public.proposals enable row level security;
alter table public.rule_versions enable row level security;
alter table public.test_messages enable row level security;
alter table public.blocklist_entries enable row level security;

drop policy if exists "admins read admins" on public.admins;
create policy "admins read admins" on public.admins
  for select to authenticated using ((select public.is_admin()));

drop policy if exists "admins manage proposals" on public.proposals;
create policy "admins manage proposals" on public.proposals
  for all to authenticated using ((select public.is_admin())) with check ((select public.is_admin()));

drop policy if exists "admins read versions" on public.rule_versions;
create policy "admins read versions" on public.rule_versions
  for select to authenticated using ((select public.is_admin()));

drop policy if exists "admins manage test messages" on public.test_messages;
create policy "admins manage test messages" on public.test_messages
  for all to authenticated using ((select public.is_admin())) with check ((select public.is_admin()));

drop policy if exists "admins manage blocklist" on public.blocklist_entries;
create policy "admins manage blocklist" on public.blocklist_entries
  for all to authenticated using ((select public.is_admin())) with check ((select public.is_admin()));

revoke all on function public.is_admin() from public, anon;
grant execute on function public.is_admin() to authenticated;

-- Public bucket the phones download from: rules/latest.json, rules/latest.json.sig and rules/v<N>/...
-- Anyone can read (the files are signed); only the publisher (service role) can write.
insert into storage.buckets (id, name, public)
values ('rules', 'rules', true)
on conflict (id) do update set public = true;
