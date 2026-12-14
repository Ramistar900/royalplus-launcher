from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
NEWS = (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalNewsScreen.kt").read_text(encoding="utf-8")
HOME = (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalHomeScreen.kt").read_text(encoding="utf-8")

assert "internal fun RoyalNewsScreen(language: String)" in NEWS
assert "placeholders" in NEWS.lower() or "Placeholder" in NEWS

# No real broadcaster names, logos, or headlines in the app's news screen.
for brand in ("BBC", "France 24", "Sky News", "DW", "Deutsche", "فرانس", "بي بي سي", "سكاي", "دويتشه", "الجزيرة", "العربية"):
    assert brand not in NEWS, f"Real brand name found in news screen: {brand}"

# Navigation wiring: directly under Sports, before Economy.
assert "SPORTS, NEWS, ECONOMY" in HOME
assert "LauncherDestination.NEWS -> RoyalNewsScreen(language = selectedLanguage)" in HOME
assert "labels[6], Icons.Rounded.Newspaper, selectedDestination == LauncherDestination.NEWS" in HOME

# Live data: read-only Supabase table with row-level security and no write policies for the app.
REPO = (ROOT / "app/src/main/java/com/royalplus/launcher/NewsRepository.kt").read_text(encoding="utf-8")
MIGRATION_FILES = sorted((ROOT / "supabase/migrations").glob("*_royalplus_news_items.sql"))
assert len(MIGRATION_FILES) == 1, "news items migration is missing"
sql = MIGRATION_FILES[0].read_text(encoding="utf-8").lower()
assert "enable row level security" in sql
assert "to anon, authenticated" in sql and "for select" in sql
for write in ("for insert", "for update", "for delete"):
    assert write not in sql, f"app-facing write policy found: {write}"
assert "service_role" not in REPO and "service_role" not in NEWS
assert "loadItems" in NEWS and "NewsRepository.loadItems" in NEWS
assert "https://" in REPO and "is_active=eq.true" in REPO
print("Verified the news center: layout, navigation under Sports, and no real brand names.")
