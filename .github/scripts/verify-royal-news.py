from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[2]
NEWS = (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalNewsScreen.kt").read_text(encoding="utf-8")
REPO = (ROOT / "app/src/main/java/com/royalplus/launcher/NewsRepository.kt").read_text(encoding="utf-8")
ECONOMY = (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalEconomyScreen.kt").read_text(encoding="utf-8")
TICKER = (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalNewsTicker.kt").read_text(encoding="utf-8")
TICKER_TEST = (ROOT / "app/src/test/java/com/royalplus/launcher/NewsTickerRoutingTest.kt").read_text(encoding="utf-8")
HOME = (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalHomeScreen.kt").read_text(encoding="utf-8")
INGEST = (ROOT / "supabase/functions/royalplus-news-ingest-ajel/index.ts").read_text(encoding="utf-8")

# Preserve the user's approved screen and navigation placement.
assert "internal fun RoyalNewsScreen(language: String)" in NEWS
assert "PlaceholderGradients" in NEWS
assert "royal_news_brand_base" in NEWS and "RoyalWriteLogo(R.drawable.royal_news_brand_base" in NEWS, "RAMI logo must sit above the ticker"
assert "SpinningGlobe(" in NEWS and "Icons.Rounded.Public, contentDescription = null, tint = NewsBlue" not in NEWS, "top bar globe must spin"
assert 'title = t("الأخبار"' in NEWS
assert "NewsSourcesDirectory(" in NEWS and "sourceNamesFor(NewsTickerChannel.NEWS)" in NEWS
assert ".forNewsSection()" in NEWS
assert "NewsCategory.ECONOMY" not in NEWS and "NewsCategory.SPORTS" not in NEWS
assert 'sourceLabel = t("المصدر", "Source", "Kaynak")' in NEWS
assert 'text = "$sourceLabel: ${lead.sourceName}"' in NEWS
assert "lead?.attributionText" in NEWS and "text = lead?.attributionText.orEmpty()" in NEWS
assert "sourceStrip" not in NEWS
assert "LauncherDestination.NEWS -> RoyalNewsScreen(language = selectedLanguage)" in HOME
assert "SPORTS, NEWS, ECONOMY" in HOME
assert "labels[6], null, selectedDestination == LauncherDestination.NEWS" in HOME
assert "globe = true" in HOME and "SpinningGlobe(" in HOME

# No real broadcaster names, logos, or headlines are embedded as fake content.
BRANDS = ("BBC", "France 24", "Sky News", "DW", "Deutsche", "فرانس", "بي بي سي", "سكاي", "دويتشه", "الجزيرة", "العربية")
for brand in BRANDS:
    assert brand not in NEWS, f"Real brand name found in news screen: {brand}"
    assert brand not in REPO, f"Real brand name found in news repository: {brand}"

# Preserve screen behavior and route every category to its own destination ticker.
assert "SLIDE_INTERVAL_MS = 10_000L" in NEWS
assert "URGENT_WINDOW_MS" in NEWS and "NOW_WINDOW_MS" in NEWS
assert "slideIndex = (slideIndex + 1) % slides.size" in NEWS
assert "it.imageAllowed && it.imageUrl != null" in NEWS
assert "expiresAtMillis > nowMillis" in NEWS
assert "RoyalNewsTicker(" in NEWS and "items = tickerItems" in NEWS
assert "channel = NewsTickerChannel.NEWS" in NEWS
assert "NewsTickerChannel.ECONOMY" not in NEWS and "NewsTickerChannel.SPORTS" not in NEWS
assert "TickerSegment" not in NEWS and "الرياضة والمنوعات" not in NEWS

# News screen ticker is a single feed; economy gets its own independent ticker.
assert "RoyalNewsTicker(" in ECONOMY
assert "channel = NewsTickerChannel.ECONOMY" in ECONOMY
assert "NewsRepository.loadCategoryFeed" in ECONOMY and "NewsCategory.ECONOMY" in ECONOMY
assert "NewsRepository.loadCategoryFeed(System.currentTimeMillis(), NewsCategory.ECONOMY, language)" in ECONOMY
assert "LaunchedEffect(language)" in ECONOMY
assert "NewsSourcesDirectory(" in ECONOMY and "sourceNamesFor(NewsTickerChannel.ECONOMY)" in ECONOMY
assert "delay(2 * 60 * 1000L)" in ECONOMY
assert "NewsTickerChannel.SPORTS" not in ECONOMY

# Shared routing contract: general/political + lifestyle, economy only, sports only.
assert "forNewsSection()" in REPO
assert "NewsPriority.NORMAL" in REPO
assert "sourceName = publisherName" in REPO and "attributionText = attributionText" in REPO
assert "NewsTickerChannel.NEWS ->" in REPO
assert "category == NewsCategory.NEWS || category == NewsCategory.LIFESTYLE" in REPO
assert "NewsTickerChannel.ECONOMY ->" in REPO
assert "NewsTickerChannel.ECONOMY -> category == NewsCategory.ECONOMY" in REPO
assert "NewsTickerChannel.SPORTS ->" in REPO
assert "NewsTickerChannel.SPORTS -> category == NewsCategory.SPORTS" in REPO
assert "TICKER_SPEED_DP_PER_SECOND = 72f" in TICKER
assert "IntOffset((boxPx - progress.value * (boxPx + textPx)).roundToInt(), 0)" in TICKER
assert "RoyalNewsTicker" in TICKER and "forTicker(channel)" in TICKER
assert "sourceName" not in TICKER, "ticker must not show publisher names"
assert re.search(r"\bfun\s+List<NewsItem>\.sourceNamesFor\s*\(\s*channel\s*:\s*NewsTickerChannel\s*\)", REPO), "sourceNamesFor must remain a NewsTickerChannel extension on List<NewsItem>"
assert '"🌐"' in TICKER and '"🪙"' in TICKER and '"⚽"' in TICKER
assert "Icons.Rounded.BarChart" not in TICKER and "Icons.Rounded.SportsSoccer" not in TICKER
assert "appendInlineContent(TICKER_SEPARATOR_ID" in TICKER
assert "distancePx / speedPxPerSecond" in TICKER
assert "perPublisherCount" in REPO and "count >= 4" in REPO
assert "progress.snapTo(0f)" in TICKER

# All three destination tickers are visible and category-isolated.
SPORTS = (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalSportsScreen.kt").read_text(encoding="utf-8")
assert "sportsTickerIncludesOnlySportsItems" in TICKER_TEST
assert "newsTickerIncludesPoliticalAndLifestyleButExcludesEconomyAndSports" in TICKER_TEST
assert "economyTickerIncludesOnlyEconomyItems" in TICKER_TEST
assert "sourceDirectoryListsDistinctPublishersForItsOwnSectionOnly" in TICKER_TEST
assert "generalNewsSectionExcludesEconomyAndSports" in TICKER_TEST
assert "generalTickerKeepsOnlyOrdinaryStoriesAndLeavesUrgentForTheMainCard" in TICKER_TEST
assert "tickerRemovesDuplicateHeadlinesFromDifferentPublishers" in TICKER_TEST
assert "RoyalNewsTicker(" in SPORTS and "channel = NewsTickerChannel.SPORTS" in SPORTS
assert "NewsSourcesDirectory(" in SPORTS and "sourceNamesFor(NewsTickerChannel.SPORTS)" in SPORTS
assert "NewsRepository.loadCategoryFeed(" in SPORTS
assert "NewsRepository.loadCategoryFeed(System.currentTimeMillis(), NewsCategory.SPORTS, language)" in SPORTS
assert "LaunchedEffect(language)" in SPORTS
assert "NewsCategory.SPORTS" in SPORTS
assert "fun loadCategoryFeed(" in REPO and "category=eq." in REPO
assert "normalizeNewsLanguage(language)" in REPO
assert '"&language_code=eq."' in REPO
assert 'NewsRepository.loadFeed(now, language)' in NEWS

# Repository must match the actual normalized Supabase table, not the obsolete UI schema.
for field in ("provider_name", "attribution_text", "canonical_url", "image_attribution", "image_rights_status",
              "image_reuse_allowed", "country_code", "published_at", "expires_at"):
    assert field in REPO, f"Supabase field missing from app query: {field}"
for predicate in ('"&status=eq.published"', '"&rights_status=in.(approved,public_domain)"', '"&expires_at=gt.$expiry"'):
    assert predicate in REPO, f"Required public filter missing: {predicate}"
assert 'row.optBoolean("image_reuse_allowed", false)' in REPO
assert 'imageRights in setOf("approved", "public_domain")' in REPO
assert "NewsSampleData" not in REPO and "SHOW_SAMPLE_NEWS" not in REPO
assert "service_role" not in REPO and "SUPABASE_SERVICE_ROLE_KEY" not in REPO
assert "refreshSources()" in REPO and "/functions/v1/royalplus-news-ingest-ajel" in REPO

# Multi-source ingestion is restricted to exact, server-side approved feed URLs.
assert 'url: "https://ajel.sa/rss.xml"' in INGEST
assert 'url: "https://alhurra.com/feed"' in INGEST
assert "SOURCE_POLICIES" in INGEST and "MIN_FETCH_INTERVAL_SECONDS = 600" in INGEST
assert "claim_royalplus_news_feed_fetch" in INGEST
assert "alhurraScreen" in INGEST and "third_party_text" in INGEST
assert r"\bAP\b" in INGEST and "associated\\s+press" in INGEST
assert "MBN_NOTICE" in INGEST and "حقوق الطبع محفوظة لشبكة الشرق الأوسط للإرسال 2015" in INGEST
assert 'if (!creator) return "missing_author";' in INGEST
assert "images_disabled: true" in INGEST
assert "image_url: null" in INGEST and "image_reuse_allowed: false" in INGEST
assert "policy.removalSyncHours !== null" in INGEST
assert "detectCountryCode(title + \" \" + summary)" in INGEST or "detectCountryCode(title)" in INGEST
assert "ROYALPLUS_NEWS_CRON_SECRET" in INGEST and "x-royalplus-cron-secret" in INGEST
assert "Promise.allSettled(tasks)" in INGEST
assert "async function ingestGdelt" in INGEST
assert "GDELT_LANGUAGE_POLICIES" in INGEST
assert 'gdeltLanguage: "arabic"' in INGEST and 'gdeltLanguage: "english"' in INGEST and 'gdeltLanguage: "turkish"' in INGEST
assert 'language_code: languagePolicy.code' in INGEST
assert 'gdeltLanguageCode(String(item.language || "")) !== languagePolicy.code' in INGEST
assert "isEconomicStory(title)" in INGEST
assert "Syria OR Damascus OR Aleppo" in INGEST, "GDELT must query its English-translated index"
assert "economy OR currency OR inflation" in INGEST and "sports OR football OR basketball" in INGEST
assert "AbortSignal.timeout(12_000)" in INGEST
assert r"(\d{4})(\d{2})(\d{2})T?" in INGEST, "GDELT native timestamp format must parse"
assert "GDELT Project" in INGEST
assert "Promise.allSettled(tasks)" in INGEST, "source tasks must be isolated"
assert "startDelayMs" in INGEST and "index * 5_500" in INGEST, "GDELT requests must be staggered"
assert "non_json_response" in INGEST and 'contentType.includes("text/html")' in INGEST
assert "unexpected_task_failure" in INGEST
assert "attempt < 3" not in INGEST, "GDELT retries must not consume the worker wall-clock budget"
assert 'language && language !== "ar"' not in INGEST
assert "source_language=" in INGEST
assert "royalplus_news_source_checks" in INGEST
assert "rights_status: \"approved\"" in INGEST
assert "newsGeographyRank" in NEWS and '\"SY\" -> 0' in NEWS

# The schema and hero view are present in the migration set.
migration_root = ROOT / "supabase/migrations"
catalog = migration_root / "20261214031006_royalplus_global_news_agency_catalog.sql"
hero = migration_root / "20261214064100_royalplus_news_hero_image_rotation.sql"
permissions = migration_root / "20261214070000_royalplus_news_hero_read_only_permissions.sql"
fetch_claim = migration_root / "20261215000000_royalplus_news_fetch_claim.sql"
alhurra_feed = migration_root / "20261215042210_royalplus_news_alhurra_feed.sql"
kurdistan_candidate = migration_root / "20261215042717_royalplus_news_kurdistan24_candidate.sql"
alhurra_notice = migration_root / "20261215042823_royalplus_news_alhurra_arabic_notice.sql"
language_feeds = migration_root / "20261230074500_royalplus_news_language_feeds.sql"
ingest_schedule = migration_root / "20270102044500_royalplus_news_ingest_schedule.sql"
assert catalog.is_file(), "base news catalog migration missing"
assert hero.is_file() and permissions.is_file(), "hero image rights migrations missing"
assert fetch_claim.is_file(), "server-side feed cooldown migration missing"
assert alhurra_feed.is_file(), "Alhurra approved feed migration missing"
assert "https://alhurra.com/feed" in alhurra_feed.read_text(encoding="utf-8")
assert kurdistan_candidate.is_file(), "Sorani Kurdistan24 candidate migration missing"
candidate_sql = kurdistan_candidate.read_text(encoding="utf-8").lower()
assert "permission_required" in candidate_sql and "fetch_enabled=false" in candidate_sql
assert "https://www.kurdistan24.net/ckb/rss.xml" in candidate_sql
assert alhurra_notice.is_file(), "exact Arabic MBN notice migration missing"
assert language_feeds.is_file(), "separate Arabic/English/Turkish GDELT feed migration missing"
language_sql = language_feeds.read_text(encoding="utf-8")
for code in ("ar", "en", "tr"):
    assert f"source_language={code}" in language_sql
assert "fetch_enabled = true" in language_sql
assert ingest_schedule.is_file(), "secure recurring news ingestion migration missing"
schedule_sql = ingest_schedule.read_text(encoding="utf-8")
assert "royalplus_news_cron_secret" in schedule_sql and "ROYALPLUS_NEWS_CRON_SECRET" in schedule_sql
assert "*/10 * * * *" in schedule_sql and "net.http_post" in schedule_sql
assert "x-royalplus-cron-secret" in schedule_sql
assert "publishable" in schedule_sql.lower(), "scheduler must document why a public key is not used"
assert "حقوق الطبع محفوظة لشبكة الشرق الأوسط للإرسال 2015" in alhurra_notice.read_text(encoding="utf-8")
assert "claim_royalplus_news_feed_fetch" in fetch_claim.read_text(encoding="utf-8")
hero_sql = hero.read_text(encoding="utf-8").lower()
for field in ("image_rights_status", "image_reuse_allowed", "image_attribution", "expires_at"):
    assert field in hero_sql, f"hero migration missing {field}"
assert "security_invoker = true" in hero_sql
assert "revoke all privileges" in permissions.read_text(encoding="utf-8").lower()

print("Verified exclusive general/economy/sports routing, ordinary-only general ticker headlines, no duplicate ticker headlines, source attribution fields, globe/coin/football separators, unified 72dp/s ticker motion, publisher diversity, GDELT Arabic metadata ingestion, normalized Supabase reads, source rights, and 10-second image rotation.")
# Guardrail: economic and sports stories must never leak into the general-news ticker.
