-- ROYAL+ Global News Agency Catalog
-- Applied to Supabase as migration 20261214031006.
-- Catalog metadata is public-read; ingestion and editorial writes are server-only.
-- A listed agency is NOT automatically authorized for content republication.

create table if not exists public.royalplus_news_countries (
  code char(2) primary key, code3 char(3) unique,
  name_ar text not null, name_en text not null,
  region text not null check (region in ('arab','western','europe','asia','africa','americas','oceania','other')),
  is_active boolean not null default true,
  created_at timestamptz not null default now(), updated_at timestamptz not null default now()
);

create table if not exists public.royalplus_news_agencies (
  id uuid primary key default gen_random_uuid(),
  country_code char(2) references public.royalplus_news_countries(code) on update cascade on delete set null,
  agency_code text not null unique, name_ar text, name_en text not null,
  agency_kind text not null default 'national' check (agency_kind in ('national','international','regional')),
  official_site_url text, languages text[] not null default '{}',
  content_status text not null default 'not_connected' check (content_status in ('not_connected','candidate','testing','connected','paused','unavailable')),
  rights_status text not null default 'unverified' check (rights_status in ('unverified','permission_required','attribution_required_review','approved','restricted','public_domain')),
  access_method text not null default 'website_only' check (access_method in ('website_only','rss','api','licensed_feed','manual')),
  catalog_visible boolean not null default true, content_enabled boolean not null default false,
  rights_notes text, display_order integer not null default 1000,
  created_at timestamptz not null default now(), updated_at timestamptz not null default now()
);
create index if not exists royalplus_news_agencies_country_idx on public.royalplus_news_agencies(country_code, display_order);
create index if not exists royalplus_news_agencies_status_idx on public.royalplus_news_agencies(content_status, rights_status);

create table if not exists public.royalplus_news_feeds (
  id uuid primary key default gen_random_uuid(),
  agency_id uuid references public.royalplus_news_agencies(id) on delete cascade,
  provider_name text not null, feed_url text not null unique,
  feed_format text not null default 'rss' check (feed_format in ('rss','atom','json','api')),
  language_code text not null default 'und',
  feed_status text not null default 'candidate' check (feed_status in ('candidate','verified','failing','disabled')),
  rights_status text not null default 'unverified' check (rights_status in ('unverified','permission_required','attribution_required_review','approved','restricted','public_domain')),
  fetch_enabled boolean not null default false, attribution_text text,
  poll_interval_minutes integer not null default 30 check (poll_interval_minutes between 5 and 1440),
  last_checked_at timestamptz, last_success_at timestamptz, last_error text, etag text, last_modified text,
  created_at timestamptz not null default now(), updated_at timestamptz not null default now()
);
create index if not exists royalplus_news_feeds_due_idx on public.royalplus_news_feeds(fetch_enabled, feed_status, last_checked_at);

create table if not exists public.royalplus_news_items (
  id uuid primary key default gen_random_uuid(),
  agency_id uuid references public.royalplus_news_agencies(id) on delete set null,
  feed_id uuid references public.royalplus_news_feeds(id) on delete set null,
  provider_name text not null, external_id text, canonical_url text not null,
  title text not null, summary text, image_url text,
  language_code text not null default 'und', category text not null default 'general',
  country_code char(2) references public.royalplus_news_countries(code) on delete set null,
  published_at timestamptz, fetched_at timestamptz not null default now(),
  status text not null default 'pending' check (status in ('pending','published','hidden','rejected')),
  attribution_text text,
  rights_status text not null default 'unverified' check (rights_status in ('unverified','permission_required','attribution_required_review','approved','restricted','public_domain')),
  content_hash text, metadata jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  constraint royalplus_news_items_canonical_url_nonempty check (length(trim(canonical_url)) > 0),
  constraint royalplus_news_items_title_nonempty check (length(trim(title)) > 0)
);
create unique index if not exists royalplus_news_items_canonical_url_uidx on public.royalplus_news_items(canonical_url);
create unique index if not exists royalplus_news_items_external_id_uidx on public.royalplus_news_items(feed_id, external_id) where external_id is not null;
create index if not exists royalplus_news_items_public_idx on public.royalplus_news_items(status, published_at desc) where status = 'published';
create index if not exists royalplus_news_items_category_idx on public.royalplus_news_items(category, published_at desc);

create table if not exists public.royalplus_news_source_checks (
  id bigint generated always as identity primary key,
  feed_id uuid references public.royalplus_news_feeds(id) on delete cascade,
  checked_at timestamptz not null default now(), http_status integer, response_ms integer,
  items_seen integer not null default 0, items_inserted integer not null default 0,
  outcome text not null check (outcome in ('success','http_error','parse_error','timeout','rights_blocked','skipped')),
  details text
);
create index if not exists royalplus_news_source_checks_feed_idx on public.royalplus_news_source_checks(feed_id, checked_at desc);

alter table public.royalplus_news_countries enable row level security;
alter table public.royalplus_news_agencies enable row level security;
alter table public.royalplus_news_feeds enable row level security;
alter table public.royalplus_news_items enable row level security;
alter table public.royalplus_news_source_checks enable row level security;

drop policy if exists "Public can read news countries" on public.royalplus_news_countries;
create policy "Public can read news countries" on public.royalplus_news_countries for select to anon, authenticated using (is_active);
drop policy if exists "Public can read news agency catalog" on public.royalplus_news_agencies;
create policy "Public can read news agency catalog" on public.royalplus_news_agencies for select to anon, authenticated using (catalog_visible);
drop policy if exists "Public can read verified news feeds" on public.royalplus_news_feeds;
create policy "Public can read verified news feeds" on public.royalplus_news_feeds for select to anon, authenticated using (feed_status = 'verified' and rights_status in ('approved','public_domain','attribution_required_review'));
drop policy if exists "Public can read published news items" on public.royalplus_news_items;
create policy "Public can read published news items" on public.royalplus_news_items for select to anon, authenticated using (status = 'published' and rights_status in ('approved','public_domain','attribution_required_review'));
revoke all on public.royalplus_news_source_checks from anon, authenticated;
revoke insert, update, delete on public.royalplus_news_countries, public.royalplus_news_agencies, public.royalplus_news_feeds, public.royalplus_news_items from anon, authenticated;
grant select on public.royalplus_news_countries, public.royalplus_news_agencies, public.royalplus_news_feeds, public.royalplus_news_items to anon, authenticated;
grant all on public.royalplus_news_countries, public.royalplus_news_agencies, public.royalplus_news_feeds, public.royalplus_news_items, public.royalplus_news_source_checks to service_role;

insert into public.royalplus_news_countries(code,code3,name_ar,name_en,region) values
('SA','SAU','السعودية','Saudi Arabia','arab'),('AE','ARE','الإمارات','United Arab Emirates','arab'),('QA','QAT','قطر','Qatar','arab'),('KW','KWT','الكويت','Kuwait','arab'),('BH','BHR','البحرين','Bahrain','arab'),('OM','OMN','عُمان','Oman','arab'),('JO','JOR','الأردن','Jordan','arab'),('LB','LBN','لبنان','Lebanon','arab'),('SY','SYR','سوريا','Syria','arab'),('IQ','IRQ','العراق','Iraq','arab'),('PS','PSE','فلسطين','Palestine','arab'),('EG','EGY','مصر','Egypt','arab'),('MA','MAR','المغرب','Morocco','arab'),('DZ','DZA','الجزائر','Algeria','arab'),('TN','TUN','تونس','Tunisia','arab'),('LY','LBY','ليبيا','Libya','arab'),('SD','SDN','السودان','Sudan','arab'),('YE','YEM','اليمن','Yemen','arab'),('MR','MRT','موريتانيا','Mauritania','arab'),
('US','USA','الولايات المتحدة','United States','americas'),('GB','GBR','المملكة المتحدة','United Kingdom','western'),('FR','FRA','فرنسا','France','western'),('DE','DEU','ألمانيا','Germany','western'),('ES','ESP','إسبانيا','Spain','western'),('IT','ITA','إيطاليا','Italy','western'),('CA','CAN','كندا','Canada','americas'),('AU','AUS','أستراليا','Australia','oceania'),('NO','NOR','النرويج','Norway','europe'),('SE','SWE','السويد','Sweden','europe'),('FI','FIN','فنلندا','Finland','europe'),('NL','NLD','هولندا','Netherlands','europe'),('AT','AUT','النمسا','Austria','europe'),('CH','CHE','سويسرا','Switzerland','europe'),('PT','PRT','البرتغال','Portugal','europe'),('PL','POL','بولندا','Poland','europe'),('GR','GRC','اليونان','Greece','europe'),('TR','TUR','تركيا','Türkiye','other'),('CN','CHN','الصين','China','asia'),('JP','JPN','اليابان','Japan','asia'),('RU','RUS','روسيا','Russia','other'),('KR','KOR','كوريا الجنوبية','South Korea','asia')
on conflict (code) do update set code3=excluded.code3,name_ar=excluded.name_ar,name_en=excluded.name_en,region=excluded.region,updated_at=now();

insert into public.royalplus_news_agencies(country_code,agency_code,name_ar,name_en,agency_kind,official_site_url,languages,rights_status,access_method,rights_notes,display_order) values
('SA','SPA','وكالة الأنباء السعودية - واس','Saudi Press Agency (SPA)','national','https://www.spa.gov.sa/','{ar,en,fr}','unverified','website_only','Catalog only; redistribution rights not verified.',10),
('AE','WAM','وكالة أنباء الإمارات','Emirates News Agency (WAM)','national','https://www.wam.ae/','{ar,en,fr}','unverified','website_only','Catalog only; redistribution rights not verified.',20),
('QA','QNA','وكالة الأنباء القطرية - قنا','Qatar News Agency (QNA)','national','https://www.qna.org.qa/','{ar,en}','unverified','website_only','Catalog only; redistribution rights not verified.',30),
('KW','KUNA','وكالة الأنباء الكويتية - كونا','Kuwait News Agency (KUNA)','national','https://www.kuna.net.kw/','{ar,en,fr}','unverified','website_only','Catalog only; redistribution rights not verified.',40),
('BH','BNA','وكالة أنباء البحرين','Bahrain News Agency (BNA)','national','https://www.bna.bh/','{ar,en}','unverified','website_only','Catalog only; redistribution rights not verified.',50),
('OM','ONA','وكالة الأنباء العُمانية','Oman News Agency (ONA)','national','https://omannews.gov.om/','{ar,en}','unverified','website_only','Catalog only; redistribution rights not verified.',60),
('JO','PETRA','وكالة الأنباء الأردنية - بترا','Jordan News Agency (Petra)','national','https://petra.gov.jo/','{ar,en}','unverified','website_only','Catalog only; redistribution rights not verified.',70),
('LB','NNA','الوكالة الوطنية للإعلام','National News Agency (NNA)','national','https://www.nna-leb.gov.lb/','{ar,en,fr}','unverified','website_only','Catalog only; redistribution rights not verified.',80),
('SY','SANA','الوكالة العربية السورية للأنباء - سانا','Syrian Arab News Agency (SANA)','national','https://sana.sy/','{ar,en}','unverified','website_only','Verify current operator and reuse terms.',90),
('IQ','INA','وكالة الأنباء العراقية','Iraqi News Agency (INA)','national','https://ina.iq/','{ar,en}','unverified','website_only','Catalog only; redistribution rights not verified.',100),
('PS','WAFA','وكالة الأنباء والمعلومات الفلسطينية - وفا','Palestinian News and Information Agency (WAFA)','national','https://www.wafa.ps/','{ar,en,fr}','unverified','website_only','Catalog only; redistribution rights not verified.',110),
('EG','MENA','وكالة أنباء الشرق الأوسط','Middle East News Agency (MENA)','national','https://www.mena.org.eg/','{ar,en,fr}','unverified','website_only','Confirm canonical website and reuse terms.',120),
('MA','MAP','وكالة المغرب العربي للأنباء','Maghreb Arab Press (MAP)','national','https://www.mapnews.ma/','{ar,en,fr}','unverified','website_only','Catalog only; redistribution rights not verified.',130),
('DZ','APS','وكالة الأنباء الجزائرية','Algeria Press Service (APS)','national','https://www.aps.dz/','{ar,en,fr}','unverified','website_only','Catalog only; redistribution rights not verified.',140),
('TN','TAP','وكالة تونس إفريقيا للأنباء','Tunis Afrique Presse (TAP)','national','https://www.tap.info.tn/','{ar,en,fr}','unverified','website_only','Catalog only; redistribution rights not verified.',150),
('LY','LANA','وكالة الأنباء الليبية','Libyan News Agency (LANA)','national','https://lana.gov.ly/','{ar,en}','unverified','website_only','Verify current operator and reuse terms.',160),
('SD','SUNA','وكالة السودان للأنباء','Sudan News Agency (SUNA)','national',null,'{ar,en}','unverified','website_only','Official URL requires verification.',170),
('YE','SABA','وكالة الأنباء اليمنية - سبأ','Yemen News Agency (SABA)','national',null,'{ar,en}','unverified','website_only','Competing agency identities/domains; verify operator and URL.',180),
('MR','AMI','الوكالة الموريتانية للأنباء','Mauritanian News Agency (AMI)','national',null,'{ar,fr}','unverified','website_only','Official URL requires verification.',190),
('US','AP','أسوشيتد برس','Associated Press (AP)','international','https://apnews.com/','{en,es,ar}','permission_required','licensed_feed','AP Media API requires API key and contract.',300),
('GB','PA_MEDIA','وكالة الأنباء البريطانية','PA Media','national','https://pa.media/','{en}','permission_required','licensed_feed','Commercial redistribution requires a licence.',310),
('FR','AFP','وكالة فرانس برس','Agence France-Presse (AFP)','international','https://www.afp.com/','{fr,en,ar,es,de}','permission_required','api','AFP API registration and publication terms required.',320),
('DE','DPA','وكالة الأنباء الألمانية','Deutsche Presse-Agentur (dpa)','national','https://www.dpa.com/','{de,en}','permission_required','licensed_feed','Commercial redistribution requires agreement.',330),
('ES','EFE','وكالة إفي','Agencia EFE','national','https://efe.com/','{es,en,ar}','unverified','website_only','Verify syndication rights before reuse.',340),
('IT','ANSA','وكالة أنسا','Agenzia ANSA','national','https://www.ansa.it/','{it,en}','unverified','website_only','Verify syndication rights before reuse.',350),
('CA','CP','وكالة الصحافة الكندية','The Canadian Press','national','https://www.thecanadianpressnews.ca/','{en,fr}','permission_required','licensed_feed','Commercial redistribution requires licensing.',360),
('AU','AAP','وكالة الأنباء الأسترالية','Australian Associated Press (AAP)','national','https://aap.com.au/','{en}','permission_required','licensed_feed','Commercial redistribution requires licensing.',370),
('NO','NTB','وكالة الأنباء النرويجية','Norwegian News Agency (NTB)','national','https://www.ntb.no/','{no,en}','unverified','website_only','Verify syndication rights before reuse.',380),
('SE','TT','وكالة الأنباء السويدية','TT News Agency','national','https://tt.se/','{sv,en}','unverified','website_only','Verify syndication rights before reuse.',390),
('FI','STT','وكالة الأنباء الفنلندية','STT Finnish News Agency','national','https://stt.fi/','{fi,sv,en}','unverified','website_only','Verify syndication rights before reuse.',400),
('NL','ANP','وكالة الأنباء الهولندية','ANP','national','https://www.anp.nl/','{nl,en}','unverified','website_only','Verify syndication rights before reuse.',410),
('AT','APA','وكالة الصحافة النمساوية','Austria Presse Agentur (APA)','national','https://apa.at/','{de,en}','unverified','website_only','Verify syndication rights before reuse.',420),
('CH','KEYSTONE_SDA','كيستون - إس دي إيه','Keystone-SDA','national','https://www.keystone-sda.ch/','{de,fr,it,en}','unverified','website_only','Verify syndication rights before reuse.',430),
('PT','LUSA','وكالة لوسا','Lusa News Agency','national','https://www.lusa.pt/','{pt,en}','unverified','website_only','Verify syndication rights before reuse.',440),
('PL','PAP','وكالة الأنباء البولندية','Polish Press Agency (PAP)','national','https://www.pap.pl/','{pl,en}','unverified','website_only','Verify syndication rights before reuse.',450),
('GR','ANA_MPA','وكالة الأنباء اليونانية','Athens-Macedonian News Agency (ANA-MPA)','national','https://www.amna.gr/','{el,en}','unverified','website_only','Verify syndication rights before reuse.',460),
('TR','ANADOLU','وكالة الأناضول','Anadolu Agency','national','https://www.aa.com.tr/','{tr,en,ar,fr,es,ru}','unverified','website_only','Verify syndication rights before reuse.',470),
('CN','XINHUA','وكالة أنباء شينخوا','Xinhua News Agency','national','https://english.news.cn/','{zh,en,ar,fr,es,ru}','unverified','website_only','Verify syndication rights before reuse.',480),
('JP','KYODO','وكالة كيودو','Kyodo News','national','https://english.kyodonews.net/','{ja,en}','unverified','website_only','Verify syndication rights before reuse.',490),
('RU','TASS','وكالة تاس','TASS Russian News Agency','national','https://tass.com/','{ru,en,ar}','unverified','website_only','Verify syndication rights before reuse.',500),
('US','REUTERS','رويترز','Reuters','international','https://www.reuters.com/','{en,ar,es,fr,de}','permission_required','licensed_feed','Reuters Connect authenticated RSS/API and commercial licence required.',510)
on conflict (agency_code) do update set country_code=excluded.country_code,name_ar=excluded.name_ar,name_en=excluded.name_en,agency_kind=excluded.agency_kind,official_site_url=excluded.official_site_url,languages=excluded.languages,rights_status=excluded.rights_status,access_method=excluded.access_method,rights_notes=excluded.rights_notes,display_order=excluded.display_order,updated_at=now();

insert into public.royalplus_news_feeds(provider_name,feed_url,feed_format,language_code,feed_status,rights_status,fetch_enabled,attribution_text,poll_interval_minutes) values
('Ajel','https://ajel.sa/rss.xml','rss','ar','candidate','attribution_required_review',false,'Ajel',30),
('DW Arabic / German News Service','https://rss.dw.com/syndication/feeds/MENA_RSS_GNS_AR.42103-copypaste.html','rss','ar','candidate','permission_required',false,'DW عربية',30)
on conflict (feed_url) do update set provider_name=excluded.provider_name,feed_format=excluded.feed_format,language_code=excluded.language_code,feed_status=excluded.feed_status,rights_status=excluded.rights_status,fetch_enabled=false,attribution_text=excluded.attribution_text,updated_at=now();

comment on table public.royalplus_news_countries is 'Country catalog for the ROYAL+ global news center.';
comment on table public.royalplus_news_agencies is 'Agency directory; listing is separate from permission to ingest content.';
comment on table public.royalplus_news_feeds is 'Candidate and approved feeds; fetching is disabled until rights are verified.';
comment on table public.royalplus_news_items is 'Normalized news metadata; store only fields permitted by the source licence.';
comment on table public.royalplus_news_source_checks is 'Private server-side ingestion health and audit log.';
