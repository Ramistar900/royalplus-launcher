-- News items shown in ROYAL+ news center.
-- Editors add real items with the source name and the original article link.
-- Writes are not exposed to the app: only the service role (dashboard/admin) can insert or update.

create table if not exists public.royalplus_news_items (
  id bigint generated always as identity primary key,
  source_name text not null check (char_length(source_name) between 1 and 80),
  title text not null check (char_length(title) between 1 and 300),
  source_url text not null check (source_url ~* '^https://[^ ]+$'),
  section text not null default 'top' check (section in ('top', 'politics', 'economy', 'technology', 'world')),
  is_breaking boolean not null default false,
  is_active boolean not null default true,
  published_at timestamptz not null,
  created_at timestamptz not null default now()
);

create index if not exists royalplus_news_items_active_published_idx
  on public.royalplus_news_items (is_active, published_at desc);

alter table public.royalplus_news_items enable row level security;

revoke all on public.royalplus_news_items from anon, authenticated;
grant select on public.royalplus_news_items to anon, authenticated;

create policy "Public can read active news items"
  on public.royalplus_news_items
  for select
  to anon, authenticated
  using (is_active = true);
