-- Ensure the public news API exposes only explicitly rights-cleared content.
-- Attribution-required-but-not-approved and permission-pending feeds remain private.

drop policy if exists "Public can read verified news feeds" on public.royalplus_news_feeds;
create policy "Public can read verified news feeds"
on public.royalplus_news_feeds
for select to anon, authenticated
using (feed_status = 'verified' and rights_status in ('approved','public_domain'));

drop policy if exists "Public can read published news items" on public.royalplus_news_items;
create policy "Public can read published news items"
on public.royalplus_news_items
for select to anon, authenticated
using (status = 'published' and rights_status in ('approved','public_domain'));
