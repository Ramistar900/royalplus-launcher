from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ECON = ROOT / "app/src/main/java/com/royalplus/launcher/RoyalEconomyScreen.kt"
REPO = ROOT / "app/src/main/java/com/royalplus/launcher/EconomyLiveRepository.kt"
HOME = (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalHomeScreen.kt").read_text(encoding="utf-8")
WORKFLOW = (ROOT / ".github/workflows/build-apk.yml").read_text(encoding="utf-8")

assert ECON.is_file(), "RoyalEconomyScreen.kt is missing"
assert REPO.is_file(), "EconomyLiveRepository.kt is missing"
economy = ECON.read_text(encoding="utf-8")
repository = REPO.read_text(encoding="utf-8")

# Approved screen sections remain in place.
assert "internal fun RoyalEconomyScreen(language: String)" in economy
for title in ("لوحة الاقتصاد والأسواق", "الأسواق العالمية", "السلع والعملات الرقمية",
              "منحنى 5 أيام", "أسعار العملات (Forex)", "التقويم الاقتصادي"):
    assert title in economy, f"Missing section title: {title}"

# No placeholder prices or fake LIVE/calendar/index data may be rendered.
assert "EconomySampleData" not in economy
assert "المصدر: بيانات تجريبية" not in economy
assert "● LIVE" not in economy
assert "EconomyLiveRepository.load(context)" in economy
assert "delay(5 * 60 * 1000L)" in economy
assert "لا يوجد مصدر مجاني موثوق للتقويم الاقتصادي" in economy
assert "لا تتوفر سلسلة تاريخية موثوقة حالياً" in economy

# Public feeds and correctness safeguards.
for endpoint in (
    "lirascope.syria-cloud.sy/api/v1/rates/latest",
    "lirascope.syria-cloud.sy/api/v1/crypto/latest",
    "api.frankfurter.dev/v2/rates",
    "api.frankfurter.dev/v2/rate/$symbol/USD",
    "ukoilwatch.com/api/v1/brent",
):
    assert endpoint in repository, f"Missing public feed: {endpoint}"
assert 'optJSONArray("cbsRates")' in repository
assert 'optJSONArray("marketRates")' in repository
assert "oldBuy = buy * 100.0" in repository
assert "getJsonArray(" in repository, "Frankfurter v2 array response must be parsed as an array"
assert "staleReason" in repository, "Brent stale/last-close status must be respected"
assert "MAX_CACHE_AGE_MS" in repository
assert "stale = true" in repository

# No embedded provider credentials or server secrets.
for forbidden in ("service_role", "SUPABASE_SERVICE_ROLE_KEY", "API_KEY", "apikey", "sk_", "Bearer "):
    assert forbidden not in repository, f"Credential-like text in repository: {forbidden}"

# Navigation wiring remains unchanged.
assert "ECONOMY" in HOME and "LauncherDestination.ECONOMY -> RoyalEconomyScreen(language = selectedLanguage)" in HOME
assert "labels[6], Icons.Rounded.ShowChart, selectedDestination == LauncherDestination.ECONOMY" in HOME
assert "List(11) { FocusRequester() }" in HOME

assert "verify-royal-economy.py" in WORKFLOW
print("Verified live economy feeds, Syrian source separation, old/new conversion, cache/stale labels, and no sample UI.")
