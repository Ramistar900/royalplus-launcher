create or replace function public.claim_royalplus_news_feed_fetch(
  p_feed_url text,
  p_min_interval_seconds integer default 600
)
returns table (
  id uuid,
  agency_id uuid,
  provider_name text,
  attribution_text text,
  language_code text
)
language sql
security definer
set search_path = public
as $$
  update public.royalplus_news_feeds f
  set last_checked_at = now(), updated_at = now()
  where f.feed_url = p_feed_url
    and f.feed_status = 'verified'
    and f.rights_status in ('approved','public_domain')
    and f.fetch_enabled = true
    and (
      f.last_checked_at is null
      or f.last_checked_at <= now() - make_interval(
        secs => greatest(600, least(coalesce(p_min_interval_seconds, 600), 3600))
      )
    )
  returning f.id, f.agency_id, f.provider_name, f.attribution_text, f.language_code;
$$;

revoke all on function public.claim_royalplus_news_feed_fetch(text, integer) from public, anon, authenticated;
grant execute on function public.claim_royalplus_news_feed_fetch(text, integer) to service_role;

comment on function public.claim_royalplus_news_feed_fetch(text, integer) is
  'Atomic server-only claim for an allow-listed news feed fetch. Enforces a minimum 10-minute interval to prevent repeated upstream requests.';
