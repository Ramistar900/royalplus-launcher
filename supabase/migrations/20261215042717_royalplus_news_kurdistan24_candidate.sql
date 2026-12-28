-- Catalogue the technically verified Sorani RSS feed, but keep it disabled.
-- Kurdistan24's official terms reserve reproduction rights and require prior authorization.
insert into public.royalplus_news_agencies(
  country_code, agency_code, name_ar, name_en, agency_kind, official_site_url,
  languages, rights_status, access_method, content_status, rights_notes, content_enabled, display_order
)
values (
  'IQ', 'KURDISTAN24', 'كوردستان 24', 'Kurdistan24', 'regional',
  'https://www.kurdistan24.net/',
  '{ckb,kmr,ar,en,tr,fa}',
  'permission_required',
  'rss',
  'candidate',
  'Official terms: © K24, all reproduction and representation rights reserved; reproduction or representation of site content requires prior authorization. The Sorani RSS endpoint is technically verified, but must remain disabled until written permission is obtained. No content or images may be ingested before approval.',
  false, 210
)
on conflict (agency_code) do update set
  country_code=excluded.country_code,
  name_ar=excluded.name_ar,
  name_en=excluded.name_en,
  agency_kind=excluded.agency_kind,
  official_site_url=excluded.official_site_url,
  languages=excluded.languages,
  rights_status='permission_required',
  access_method='rss',
  content_status='candidate',
  rights_notes=excluded.rights_notes,
  content_enabled=false,
  updated_at=now();

insert into public.royalplus_news_feeds(
  agency_id,provider_name,feed_url,feed_format,language_code,
  feed_status,rights_status,fetch_enabled,attribution_text,poll_interval_minutes
)
select a.id,'Kurdistan24 Sorani RSS','https://www.kurdistan24.net/ckb/rss.xml',
  'rss','ckb','candidate','permission_required',false,
  'Kurdistan24 — permission required before republication',60
from public.royalplus_news_agencies a
where a.agency_code='KURDISTAN24'
on conflict (feed_url) do update set
  agency_id=excluded.agency_id,
  provider_name=excluded.provider_name,
  feed_format=excluded.feed_format,
  language_code=excluded.language_code,
  feed_status='candidate',
  rights_status='permission_required',
  fetch_enabled=false,
  attribution_text=excluded.attribution_text,
  updated_at=now();
