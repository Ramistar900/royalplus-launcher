-- Add explicit image reuse rights and hero/ticker scheduling metadata.
alter table public.royalplus_news_items
  add column if not exists priority text not null default 'normal'
    check (priority in ('normal','now','urgent')),
  add column if not exists is_featured boolean not null default false,
  add column if not exists ticker_eligible_at timestamptz,
  add column if not exists expires_at timestamptz,
  add column if not exists hero_priority integer not null default 1000,
  add column if not exists hero_started_at timestamptz,
  add column if not exists hero_expires_at timestamptz,
  add column if not exists image_rights_status text not null default 'unverified'
    check (image_rights_status in ('unverified','permission_required','attribution_required_review','approved','restricted','public_domain')),
  add column if not exists image_attribution text,
  add column if not exists image_reuse_allowed boolean not null default false,
  add column if not exists image_hash text;

-- Never expose or retain an image URL as reusable content without explicit image rights.
update public.royalplus_news_items
set image_url = null
where image_url is not null
  and not (image_reuse_allowed = true and image_rights_status in ('approved','public_domain'));

alter table public.royalplus_news_items
  drop constraint if exists royalplus_news_items_image_reuse_gate;
alter table public.royalplus_news_items
  add constraint royalplus_news_items_image_reuse_gate
  check (
    image_url is null
    or (image_reuse_allowed = true and image_rights_status in ('approved','public_domain'))
  );

create index if not exists royalplus_news_items_hero_idx
  on public.royalplus_news_items(hero_priority asc, published_at desc)
  where status = 'published'
    and image_url is not null
    and image_reuse_allowed = true
    and image_rights_status in ('approved','public_domain');

create index if not exists royalplus_news_items_ticker_idx
  on public.royalplus_news_items(category, ticker_eligible_at, published_at desc)
  where status = 'published';

create or replace view public.royalplus_news_hero
with (security_invoker = true)
as
select
  id, title, summary, image_url, image_attribution, attribution_text,
  provider_name, canonical_url, category, priority, hero_priority,
  published_at, hero_started_at, hero_expires_at, expires_at
from public.royalplus_news_items
where status = 'published'
  and rights_status in ('approved','public_domain')
  and image_url is not null
  and image_reuse_allowed = true
  and image_rights_status in ('approved','public_domain')
  and (expires_at is null or expires_at > now())
  and (hero_expires_at is null or hero_expires_at > now());

comment on column public.royalplus_news_items.image_reuse_allowed is
  'Must be true only when the source explicitly permits reuse of this specific image.';
comment on column public.royalplus_news_items.image_rights_status is
  'Image-specific rights; independent from the text/article rights status.';
comment on column public.royalplus_news_items.hero_priority is
  'Lower values appear earlier in the rotating hero image sequence.';
comment on view public.royalplus_news_hero is
  'Rights-filtered public hero images. Client rotates the returned list every 10 seconds and wraps to the first item.';
grant select on public.royalplus_news_hero to anon, authenticated;
