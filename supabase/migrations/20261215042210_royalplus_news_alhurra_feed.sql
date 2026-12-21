-- Enable the technically verified official Arabic Alhurra RSS source.
-- MBN terms permit non-commercial republication only for original MBN text with
-- permanent article links and the required copyright notice. The Edge Function
-- excludes third-party wire material and imports no images/audio/video.
insert into public.royalplus_news_feeds(
  agency_id, provider_name, feed_url, feed_format, language_code,
  feed_status, rights_status, fetch_enabled, attribution_text, poll_interval_minutes
)
select
  a.id,
  'Alhurra Arabic RSS',
  'https://alhurra.com/feed',
  'rss',
  'ar',
  'verified',
  'approved',
  true,
  'المصدر: الحرة — © 2025 Middle East Broadcasting Networks, Inc. Republishing authorized by MBN.',
  30
from public.royalplus_news_agencies a
where a.agency_code = 'ALHURRA'
on conflict (feed_url) do update set
  agency_id = excluded.agency_id,
  provider_name = excluded.provider_name,
  feed_format = excluded.feed_format,
  language_code = excluded.language_code,
  feed_status = 'verified',
  rights_status = 'approved',
  fetch_enabled = true,
  attribution_text = excluded.attribution_text,
  poll_interval_minutes = excluded.poll_interval_minutes,
  last_error = null,
  updated_at = now();

update public.royalplus_news_agencies
set access_method = 'rss', content_status = 'connected', updated_at = now()
where agency_code = 'ALHURRA'
  and rights_status = 'approved'
  and content_enabled = true;
