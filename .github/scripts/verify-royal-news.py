from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
NEWS = (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalNewsScreen.kt").read_text(encoding="utf-8")
REPO = (ROOT / "app/src/main/java/com/royalplus/launcher/NewsRepository.kt").read_text(encoding="utf-8")
HOME = (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalHomeScreen.kt").read_text(encoding="utf-8")
INGEST = (ROOT / "supabase/functions/royalplus-news-ingest-ajel/index.ts").read_text(encoding="utf-8")

# Preserve the user's approved screen and navigation placement.
assert "internal fun RoyalNewsScreen(language: String)" in NEWS
assert "PlaceholderGradients" in NEWS
assert "LauncherDestination.NEWS -> RoyalNewsScreen(language = selectedLanguage)" in HOME

# No real broadcaster names, logos, or headlines are embedded as fake content.
BRANDS = ("BBC", "France 24", "Sky News", "DW", "Deutsche", "فرانس", "بي بي سي", "سكاي", "دويتشه", "الجزيرة", "العربية")
for brand in BRANDS:
    assert brand not in NEWS, f"Real brand name found in news screen: {brand}"
    assert brand not in REPO, f"Real brand name found in news repository: {brand}"

# Preserve the existing screen's behavior.
assert "SLIDE_INTERVAL_MS = 10_000L" in NEWS
assert "URGENT_WINDOW_MS" in NEWS and "NOW_WINDOW_MS" in NEWS
assert "slideIndex = (slideIndex + 1) % slides.size" in NEWS
assert "it.imageAllowed && it.imageUrl != null" in NEWS
assert "expiresAtMillis > nowMillis" in NEWS
order = [NEWS.index(label) for label in ('label = t("أخبار"', 'label = t("اقتصاد"', 'label = t("الرياضة والمنوعات"')]
assert order == sorted(order), "ticker segments must run news, economy, sports and lifestyle"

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

# Ingestion is allow-listed to Ajel, maps to screen categories, expires rows, and never imports unlicensed images.
assert 'const FEED_URL = "https://ajel.sa/rss.xml"' in INGEST
assert 'return "news"' in INGEST
assert 'return "economy"' in INGEST and 'return "sports"' in INGEST and 'return "lifestyle"' in INGEST
assert "expires_at: expiresAt" in INGEST
assert "image_url: null" in INGEST and "image_reuse_allowed: false" in INGEST
assert 'req.headers.get("apikey") !== PUBLISHABLE_KEY' in INGEST
assert "claim_royalplus_news_feed_fetch" in INGEST
assert 'detectCountryCode(title + " " + summary)' in INGEST
assert 'countryCode = row.optString("country_code")' in REPO
assert "newsGeographyRank" in NEWS
assert '"SY" -> 0' in NEWS
assert "MIN_FETCH_INTERVAL_SECONDS = 600" in INGEST
assert "royalplus_news_source_checks" in INGEST
assert "withdrawnHidden" in INGEST and "removalSyncHours: 24" in INGEST
assert 'status=eq.published&fetched_at=lt.' in INGEST

# The schema and hero view are present in the migration set.
migration_root = ROOT / "supabase/migrations"
catalog = migration_root / "20261214031006_royalplus_global_news_agency_catalog.sql"
hero = migration_root / "20261214064100_royalplus_news_hero_image_rotation.sql"
permissions = migration_root / "20261214070000_royalplus_news_hero_read_only_permissions.sql"
fetch_claim = migration_root / "20261215000000_royalplus_news_fetch_claim.sql"
assert catalog.is_file(), "base news catalog migration missing"
assert hero.is_file() and permissions.is_file(), "hero image rights migrations missing"
assert fetch_claim.is_file(), "server-side feed cooldown migration missing"
assert "claim_royalplus_news_feed_fetch" in fetch_claim.read_text(encoding="utf-8")
hero_sql = hero.read_text(encoding="utf-8").lower()
for field in ("image_rights_status", "image_reuse_allowed", "image_attribution", "expires_at"):
    assert field in hero_sql, f"hero migration missing {field}"
assert "security_invoker = true" in hero_sql
assert "revoke all privileges" in permissions.read_text(encoding="utf-8").lower()

print("Verified Royal News screen wiring, exact Supabase schema mapping, image-rights gate, Ajel ingestion contract, ticker order, and 10-second slide loop.")
