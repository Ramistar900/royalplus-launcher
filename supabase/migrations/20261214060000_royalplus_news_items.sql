-- News items shown in the ROYAL+ news center.
-- Editors (service role / dashboard) add items. The app only reads active, unexpired items.
-- Images are stored only when the rights holder has authorized reuse (image_allowed = true).

create table if not exists public.royalplus_news_items (
  id bigint generated always as identity primary key,
  title text not null check (char_length(title) between 1 and 300),
  summary text not null default '' check (char_length(summary) <= 600),
  source_name text not null check (char_length(source_name) between 1 and 80),
  source_url text not null check (source_url ~* '^https://[^ ]+$'),
  category text not null check (category in ('news', 'economy', 'sports', 'lifestyle')),
  priority text not null default 'normal' check (priority in ('urgent', 'now', 'normal')),
  image_url text check (image_url is null or image_url ~* '^https://[^ ]+$'),
  image_credit text not null default '' check (char_length(image_credit) <= 160),
  image_allowed boolean not null default false,
  is_active boolean not null default true,
  published_at timestamptz not null,
  expires_at timestamptz not null,
  created_at timestamptz not null default now(),
  check (image_url is null or image_allowed),
  check (expires_at > published_at)
);

create index if not exists royalplus_news_items_active_published_idx
  on public.royalplus_news_items (is_active, published_at desc);

alter table public.royalplus_news_items enable row level security;

revoke all on public.royalplus_news_items from anon, authenticated;
grant select on public.royalplus_news_items to anon, authenticated;

create policy "Public can read active unexpired news items"
  on public.royalplus_news_items
  for select
  to anon, authenticated
  using (is_active = true and expires_at > now());
