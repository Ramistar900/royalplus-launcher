from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ECON = ROOT / "app/src/main/java/com/royalplus/launcher/RoyalEconomyScreen.kt"
REPO = ROOT / "app/src/main/java/com/royalplus/launcher/EconomyLiveRepository.kt"
COUNTRY_REPO = ROOT / "app/src/main/java/com/royalplus/launcher/EconomyCountryRepository.kt"
COUNTRY_PANEL = ROOT / "app/src/main/java/com/royalplus/launcher/EconomyCountryPanel.kt"
LIVE_TEST = ROOT / ".github/scripts/test-royal-economy-live.py"
HOME = (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalHomeScreen.kt").read_text(encoding="utf-8")
WORKFLOW = (ROOT / ".github/workflows/build-apk.yml").read_text(encoding="utf-8")

assert ECON.is_file() and REPO.is_file() and COUNTRY_REPO.is_file() and COUNTRY_PANEL.is_file() and LIVE_TEST.is_file()
economy = ECON.read_text(encoding="utf-8")
repository = REPO.read_text(encoding="utf-8")
live_test = LIVE_TEST.read_text(encoding="utf-8")
country_repository = COUNTRY_REPO.read_text(encoding="utf-8")
country_panel = COUNTRY_PANEL.read_text(encoding="utf-8")

# Preserve the approved screen and its navigation placement.
assert "internal fun RoyalEconomyScreen(language: String)" in economy
for title in ("لوحة الاقتصاد والأسواق", "اقتصاد الدول", "السلع والعملات الرقمية",
              "منحنى الذهب 21 قيراط · 5 أيام", "أسعار العملات (Forex)", "التقويم الاقتصادي"):
    assert title in economy, f"Missing section: {title}"
assert "LauncherDestination.ECONOMY -> RoyalEconomyScreen(language = selectedLanguage)" in HOME
assert "labels[7], null, selectedDestination == LauncherDestination.ECONOMY" in HOME
assert "economyGraph = true" in HOME
assert "private fun EconomyNavGraphic(selected: Boolean, focused: Boolean)" in HOME
assert 'rememberInfiniteTransition(label = "economy_nav_line")' in HOME
assert "economy_data_scan" in HOME
assert "fontSize = if (compactPhone) 6.sp else 7.sp" in HOME
assert "List(13) { FocusRequester() }" in HOME

# Screen must use actual chart/calendar payloads and never display demo prices.
assert "CountryEconomyPanel(language = language)" in economy
# All lower dashboard sections must remain reachable on TV/short displays.
assert "verticalScroll(rememberScrollState())" in economy
assert "Modifier.fillMaxWidth().height(250.dp)" in economy
assert "EconomySampleData" not in economy
# Same RAMI bottom strip as the news screen: bottom-right logo above the shared ticker.
assert "RoyalNewsTicker(" in economy and "channel = NewsTickerChannel.ECONOMY" in economy
assert "NewsSourcesDirectory(" in economy and "sourceNamesFor(NewsTickerChannel.ECONOMY)" in economy
assert "NewsRepository.loadCategoryFeed" in economy and "NewsCategory.ECONOMY" in economy
assert "delay(2 * 60 * 1000L)" in economy
assert "● LIVE" not in economy
assert "points = live?.history.orEmpty()" in economy
assert "events = live?.calendar.orEmpty()" in economy
assert "EconomyLiveRepository.load(context)" in economy

# World Bank country-economy chart: official keyless API, selectable countries and indicators.
assert "api.worldbank.org/v2/country/" in country_repository and "source=2" in country_repository
for indicator in ("NY.GDP.MKTP.KD.ZG", "FP.CPI.TOTL.ZG", "SL.UEM.TOTL.ZS", "NY.GDP.MKTP.CD", "GC.DOD.TOTL.GD.ZS", "SP.POP.TOTL"):
    assert indicator in country_repository, f"Missing World Bank indicator: {indicator}"
for country in ('"SYR"', '"TUR"', '"SAU"', '"EGY"', '"ARE"', '"JOR"', '"IRQ"', '"DEU"', '"USA"'):
    assert country in country_repository, f"Missing country selector: {country}"
assert "CountryHistoryChart" in country_panel and "relativeTrend" in country_panel
assert "World Bank" in country_panel and "START_YEAR" in country_repository and "END_YEAR" in country_repository

# Provider wiring, exact response keys, signed changes and freshness validation.
for endpoint in (
    "lirascope.syria-cloud.sy/api/v1/rates/latest",
    "lirascope.syria-cloud.sy/api/v1/gold/latest",
    "lirascope.syria-cloud.sy/api/v1/gold/history",
    "lirascope.syria-cloud.sy/api/v1/crypto/latest",
    "api.frankfurter.dev/v2/rates",
    "ukoilwatch.com/api/v1/brent",
    "pipatlas.com/api/calendar",
):
    assert endpoint in repository, f"Missing feed: {endpoint}"
assert 'optJSONArray("cbsRates")' in repository
assert 'optJSONArray("marketRates")' in repository
assert 'optJSONArray("data")' in repository
assert 'optJSONObject("ounce")' in repository
assert 'optJSONArray("rates")' in repository
assert "oldBuy = buy * 100.0" in repository
assert "signedNumber(row, \"change24h\")" in repository
assert "return item.optDouble(key, Double.NaN).takeIf { it.isFinite() }" in repository
assert 'quoteStatus == "last-available-close"' in repository
assert "isFreshTimestamp" in repository and "parseIsoTimestamp" in repository
assert "history = history" in repository and "calendar = calendar" in repository
assert "MAX_CACHE_AGE_MS = 24L * 60L * 60L * 1000L" in repository
assert "SYRIA_FX_MAX_AGE_HOURS = 72" in repository
assert "GLOBAL_FX_MAX_AGE_HOURS = 120" in repository
assert "GOLD_MAX_AGE_HOURS = 48" in repository
assert "isFreshTimestamp(stamp, GOLD_MAX_AGE_HOURS)" in repository
assert "isFreshTimestamp(stamp, 72)" not in repository
assert "CRYPTO_MAX_AGE_HOURS = 6" in repository
assert "GOLD_HISTORY_MAX_AGE_HOURS = 7 * 24" in repository
assert "CALENDAR_MAX_AGE_HOURS = 3" in repository
assert "BRENT_CURRENT_MAX_AGE_HOURS = 12" in repository
assert "BRENT_DELAYED_MAX_AGE_HOURS = 36" in repository
assert "BRENT_CLOSE_MAX_AGE_HOURS = 120" in repository
assert "isFreshTimestamp(observedAt, maxAge)" in repository
assert "rejectedAsStale" in repository and "fallbackTimestamp" in repository
assert "assert_max_age" in live_test
assert "stale = true" in repository

# Real network integration checks are mandatory in the PR workflow.
for phrase in ("check_lirascope_rates", "check_lirascope_gold", "check_lirascope_crypto",
               "check_gold_history", "check_frankfurter", "check_brent", "check_calendar",
               "negative_changes", "parse_time", "check_world_bank"):
    assert phrase in live_test, f"Live integration test missing: {phrase}"
assert "test-royal-economy-live.py" in WORKFLOW

# No embedded provider credentials or server secrets.
for forbidden in ("service_role", "SUPABASE_SERVICE_ROLE_KEY", "API_KEY", "apikey", "sk_", "Bearer "):
    assert forbidden not in repository, f"Credential-like text in repository: {forbidden}"

assert 'assert previous_close, "Brent live/intraday quote requires observedAt"' in live_test
assert 'parse_time(data.get("sessionDate"), "Brent sessionDate", allow_future=True)' in live_test

print("Verified ROYAL+ economy UI, category-isolated economy news ticker, World Bank comparison, signed crypto changes, gold/history/calendar feeds, freshness rules, and live provider coverage.")
