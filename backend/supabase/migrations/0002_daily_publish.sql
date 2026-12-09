-- Daily publish: once a day, call the publisher so live blocklist entries reach phones.
-- Run AFTER the publish-rules function is deployed and its secrets are set (docs/rules-backend.md).
--
-- Before running, replace the two placeholders below:
--   <PROJECT-REF>            your project's reference (Settings > General > Project ID)
--   <PUBLISHER-CRON-SECRET>  the same text you saved as the PUBLISHER_CRON_SECRET function secret
-- Both are stored in Supabase Vault (encrypted), not in this file or the job.

create extension if not exists pg_cron;
create extension if not exists pg_net;

select vault.create_secret('https://<PROJECT-REF>.supabase.co', 'rules_project_url')
where not exists (select 1 from vault.secrets where name = 'rules_project_url');

select vault.create_secret('<PUBLISHER-CRON-SECRET>', 'publisher_cron_secret')
where not exists (select 1 from vault.secrets where name = 'publisher_cron_secret');

-- 06:17 UTC every day. Re-running replaces the job.
select cron.schedule(
  'publish-rules-daily',
  '17 6 * * *',
  $$
  select net.http_post(
    url := (select decrypted_secret from vault.decrypted_secrets where name = 'rules_project_url')
           || '/functions/v1/publish-rules',
    headers := jsonb_build_object(
      'Content-Type', 'application/json',
      'x-publisher-cron-secret',
      (select decrypted_secret from vault.decrypted_secrets where name = 'publisher_cron_secret')
    ),
    body := '{"action":"daily"}'::jsonb
  );
  $$
);
