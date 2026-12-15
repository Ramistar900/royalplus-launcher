-- Replace the English placeholder with the exact Arabic MBN notice required by its official terms.
update public.royalplus_news_feeds
set attribution_text = 'المصدر: الحرة — حقوق الطبع محفوظة لشبكة الشرق الأوسط للإرسال 2015. إعادة النشر تمت بموافقة شبكة الشرق الأوسط للإرسال.',
    updated_at = now()
where feed_url = 'https://alhurra.com/feed';

update public.royalplus_news_items
set attribution_text = 'المصدر: الحرة — حقوق الطبع محفوظة لشبكة الشرق الأوسط للإرسال 2015. إعادة النشر تمت بموافقة شبكة الشرق الأوسط للإرسال.',
    updated_at = now()
where provider_name = 'Alhurra Arabic RSS';
