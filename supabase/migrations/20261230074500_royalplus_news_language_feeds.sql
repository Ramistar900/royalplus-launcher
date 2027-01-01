-- Seed separate GDELT source claims for the three interface languages.
-- GDELT is used only for original-language headline metadata and publisher links;
-- no article bodies or images are copied into ROYAL+.
insert into public.royalplus_news_feeds(
  provider_name, feed_url, feed_format, language_code,
  feed_status, rights_status, fetch_enabled, attribution_text, poll_interval_minutes
) values
(
  'GDELT Arabic headline metadata',
  'https://api.gdeltproject.org/api/v2/doc/doc?source_language=ar',
  'api', 'ar', 'verified', 'approved', true,
  'GDELT Project — original Arabic headline metadata and publisher link only',
  30
),
(
  'GDELT English headline metadata',
  'https://api.gdeltproject.org/api/v2/doc/doc?source_language=en',
  'api', 'en', 'verified', 'approved', true,
  'GDELT Project — original English headline metadata and publisher link only',
  30
),
(
  'GDELT Turkish headline metadata',
  'https://api.gdeltproject.org/api/v2/doc/doc?source_language=tr',
  'api', 'tr', 'verified', 'approved', true,
  'GDELT Project — original Turkish headline metadata and publisher link only',
  30
)
on conflict (feed_url) do update set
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
