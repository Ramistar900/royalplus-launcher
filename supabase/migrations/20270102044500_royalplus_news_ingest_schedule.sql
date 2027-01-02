-- Secure recurring ROYAL+ news ingestion.
-- Before applying this migration, add the same high-entropy value as:
--   1) Edge Function secret: ROYALPLUS_NEWS_CRON_SECRET
--   2) Vault secret name: royalplus_news_cron_secret
-- Never use the public publishable key as the scheduler credential.

do $$
begin
  if not exists (
    select 1
    from vault.decrypted_secrets
    where name = 'royalplus_news_cron_secret'
      and decrypted_secret is not null
      and length(decrypted_secret) >= 32
  ) then
    raise exception 'Missing secure Vault credential: create royalplus_news_cron_secret (minimum 32 characters) before applying this migration';
  end if;

  perform cron.unschedule(jobid)
  from cron.job
  where jobname = 'royalplus-news-ingest-every-10-minutes';

  perform cron.schedule(
    'royalplus-news-ingest-every-10-minutes',
    '*/10 * * * *',
    $job$
      select net.http_post(
        url := 'https://ymujjcdsdclptbpgckll.supabase.co/functions/v1/royalplus-news-ingest-ajel',
        headers := jsonb_build_object(
          'Content-Type', 'application/json',
          'x-royalplus-cron-secret',
          (select decrypted_secret
           from vault.decrypted_secrets
           where name = 'royalplus_news_cron_secret')
        ),
        body := '{}'::jsonb,
        timeout_milliseconds := 30000
      ) as request_id;
    $job$
  );
end;
$$;
