from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SCREEN = ROOT / "app/src/main/java/com/royalplus/launcher/RoyalEconomyScreen.kt"
TILE = ROOT / "app/src/main/java/com/royalplus/launcher/EconomyLauncherCard.kt"
HOME = ROOT / "app/src/main/java/com/royalplus/launcher/RoyalHomeScreen.kt"
GRADLE = ROOT / "app/build.gradle.kts"
MANIFEST = ROOT / "app/src/main/AndroidManifest.xml"

for path in (SCREEN, TILE, HOME, GRADLE, MANIFEST):
    assert path.is_file(), f"Missing economy dashboard file: {path.relative_to(ROOT)}"

screen = SCREEN.read_text(encoding="utf-8")
tile = TILE.read_text(encoding="utf-8")
home = HOME.read_text(encoding="utf-8")
manifest = MANIFEST.read_text(encoding="utf-8")

# The feature must be reachable from the launcher home and route back safely.
assert "LauncherDestination.ECONOMY" in home
assert "EconomyLauncherCard(" in home
assert "RoyalEconomyScreen(language = selectedLanguage" in home
assert "onBack = { selectedDestination = LauncherDestination.HOME }" in home

# All displayed live values must originate from network JSON; never hard-code sample prices.
for marker in (
    "https://lirascope.syria-cloud.sy/api/v1/rates/latest",
    "https://lirascope.syria-cloud.sy/api/v1/gold/latest",
    "https://lirascope.syria-cloud.sy/api/v1/crypto/latest",
    "https://api.frankfurter.dev/v2/rates",
):
    assert marker in screen, f"Missing expected live data endpoint: {marker}"
for forbidden in ("107.5", "154.75", "44,210.55", "19,840.10", "DEMO_KEY", "YOUR_API_KEY"):
    assert forbidden not in screen, f"Sample price or embedded API key detected: {forbidden}"

# Syrian official and parallel-market feeds must remain separate and explicitly named.
assert 'root.optJSONArray("marketRates")' in screen
assert 'root.optJSONArray("cbsRates")' in screen
assert "السوق السورية" in screen and "مصرف سوريا المركزي" in screen
assert "ل.س جديدة لكل وحدة" in screen
assert "sell * 100.0" in screen
assert "quote.value * usdSypNew" in screen
assert "ل.س قديمة" in screen
assert "1 ليرة جديدة = 100 ليرة قديمة" in screen

# Source timestamps, request timeouts, local cache and failure state are required.
assert "timestampUtc" in screen and "updatedAt" in screen
assert "connectTimeout = 12_000" in screen and "readTimeout = 12_000" in screen
assert "CACHE_TTL_MS = 15 * 60 * 1000L" in screen
assert "getSharedPreferences(CACHE_NAME" in screen
assert "تعذر التحديث؛ المعروض آخر بيانات محفوظة وقد تكون قديمة." in screen
assert "TimeZone.getTimeZone(\"UTC\")" in screen
assert "getJsonArray(" in screen
assert "تعذر جلب" in screen and "لا نتمكن" not in screen

# Oil prices are intentionally unavailable until a no-card, public-display-safe feed is verified.
assert "لم نعتمد بعد مصدراً مجانياً موثوقاً" in screen
assert "Economy" in tile and "الاقتصاد" in tile

print("Economy dashboard source, routing, provider separation, caching and no-fake-price guards passed.")
