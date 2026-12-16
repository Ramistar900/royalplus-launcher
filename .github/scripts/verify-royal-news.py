from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
NEWS = (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalNewsScreen.kt").read_text(encoding="utf-8")
REPO = (ROOT / "app/src/main/java/com/royalplus/launcher/NewsRepository.kt").read_text(encoding="utf-8")
HOME = (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalHomeScreen.kt").read_text(encoding="utf-8")

# Screen entry point and placeholder rule.
assert "internal fun RoyalNewsScreen(language: String)" in NEWS
assert "PlaceholderGradients" in NEWS
assert "royal_news_brand_logo" in NEWS and "RoyalBrandLogo(R.drawable.royal_news_brand_logo)" in NEWS, "RAMI logo must sit above the ticker"
assert "SpinningGlobe(" in NEWS and "Icons.Rounded.Public, contentDescription = null, tint = NewsBlue" not in NEWS, "top bar globe must spin"
assert 'title = t("الأخبار"' in NEWS

# No real broadcaster names, logos, or headlines in the news screen or its sample data.
BRANDS = ("BBC", "France 24", "Sky News", "DW", "Deutsche", "فرانس", "بي بي سي", "سكاي", "دويتشه", "الجزيرة", "العربية")
for brand in BRANDS:
    assert brand not in NEWS, f"Real brand name found in news screen: {brand}"
    assert brand not in REPO, f"Real brand name found in news repository: {brand}"

# Timing rules from the approved spec.
assert "SLIDE_INTERVAL_MS = 10_000L" in NEWS, "images must change every 10 seconds"
assert "URGENT_WINDOW_MS" in NEWS and "NOW_WINDOW_MS" in NEWS, "priority windows missing"
SHARED = (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalStripTicker.kt").read_text(encoding="utf-8")
assert "TICKER_PASS_MS = 24_000" in SHARED
assert "RoyalStripTicker(" in NEWS and "RoyalStripTicker(" in SHARED
assert "slideIndex = (slideIndex + 1) % slides.size" in NEWS, "slides must loop back to the first"

# Rotating images: only authorized, unexpired items.
assert "it.imageAllowed && it.imageUrl != null" in NEWS
assert "expiresAtMillis > nowMillis" in NEWS

# Ticker cycle order: news, economy, then sports and lifestyle.
order = [NEWS.index(label) for label in ('label = t("أخبار"', 'label = t("اقتصاد"', 'label = t("الرياضة والمنوعات"')]
assert order == sorted(order), "ticker segments must run news, economy, sports and lifestyle"

# Navigation wiring: directly under Sports, before Economy.
assert "SPORTS, NEWS, ECONOMY" in HOME
assert "LauncherDestination.NEWS -> RoyalNewsScreen(language = selectedLanguage)" in HOME
assert "labels[6], null, selectedDestination == LauncherDestination.NEWS" in HOME
assert "globe = true" in HOME and "SpinningGlobe(" in HOME, "news sidebar must show the spinning globe"

# Data contract and read-only access.
assert "NewsRepository.loadFeed" in NEWS
assert "is_active=eq.true" in REPO and "https://" in REPO
assert "service_role" not in REPO and "service_role" not in NEWS
assert "SHOW_SAMPLE_NEWS" in REPO

MIGRATION_FILES = sorted((ROOT / "supabase/migrations").glob("*_royalplus_news_items.sql"))
assert len(MIGRATION_FILES) == 1, "news items migration is missing"
sql = MIGRATION_FILES[0].read_text(encoding="utf-8").lower()
assert "enable row level security" in sql
assert "to anon, authenticated" in sql and "for select" in sql
assert "expires_at > now()" in sql, "public reads must exclude expired items"
for column in ("image_allowed", "image_credit", "expires_at", "priority", "category", "summary"):
    assert column in sql, f"migration is missing column {column}"
for write in ("for insert", "for update", "for delete"):
    assert write not in sql, f"app-facing write policy found: {write}"

print("Verified the news center: sample layout, 10-second images, priority rules, ticker order, and read-only data contract.")
