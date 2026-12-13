from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ECON = ROOT / "app/src/main/java/com/royalplus/launcher/RoyalEconomyScreen.kt"
HOME = (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalHomeScreen.kt").read_text(encoding="utf-8")
WORKFLOW = (ROOT / ".github/workflows/build-apk.yml").read_text(encoding="utf-8")

assert ECON.is_file(), "RoyalEconomyScreen.kt is missing"
economy = ECON.read_text(encoding="utf-8")

# Screen entry point and the approved header/sections.
assert "internal fun RoyalEconomyScreen(language: String)" in economy
for title in ("لوحة الاقتصاد والأسواق", "الأسواق العالمية", "السلع والعملات الرقمية",
              "منحنى 5 أيام", "أسعار العملات (Forex)", "التقويم الاقتصادي"):
    assert title in economy, f"Missing section title: {title}"

# Placeholder data must be declared and must not claim a licensed provider.
assert "EconomySampleData" in economy
assert "Replace with licensed feeds" in economy
assert "Investing.com" not in economy, "Investing.com attribution must not appear in the app"
assert "المصدر: بيانات تجريبية" in economy

# No server-side credentials or provider keys in the app.
for forbidden in ("service_role", "SUPABASE_SERVICE_ROLE_KEY", "API_KEY", "apikey", "sk_", "Bearer "):
    assert forbidden not in economy, f"Credential-like text in economy screen: {forbidden}"

# Navigation wiring.
assert "ECONOMY" in HOME and "LauncherDestination.ECONOMY -> RoyalEconomyScreen(language = selectedLanguage)" in HOME
assert "labels[6], Icons.Rounded.ShowChart, selectedDestination == LauncherDestination.ECONOMY" in HOME
assert "List(11) { FocusRequester() }" in HOME

# The new step must be part of the build workflow.
assert "verify-royal-economy.py" in WORKFLOW
print("Verified the economy dashboard: sections, placeholder disclosure, and sidebar wiring.")
