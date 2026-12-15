-- The public hero view is a read-only client contract.
-- Revoke broad default view grants before granting the single required privilege.
revoke all privileges on table public.royalplus_news_hero from anon, authenticated;
grant select on table public.royalplus_news_hero to anon, authenticated;

comment on view public.royalplus_news_hero is
  'Public read-only hero image feed. Includes only published news with independently approved image reuse rights; clients rotate results every 10 seconds and wrap to the first item.';
