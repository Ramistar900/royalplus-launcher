#!/usr/bin/env python3
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SPORTS = ROOT / "app/src/main/java/com/royalplus/launcher/RoyalSportsScreen.kt"
RANKINGS = ROOT / "app/src/main/java/com/royalplus/launcher/RoyalSportsRankings.kt"
ALERTS = ROOT / "app/src/main/java/com/royalplus/launcher/RoyalSportsAlerts.kt"
HOME = ROOT / "app/src/main/java/com/royalplus/launcher/RoyalHomeScreen.kt"
MANIFEST = ROOT / "app/src/main/AndroidManifest.xml"
MUSLIM = ROOT / "app/src/main/java/com/royalplus/launcher/MuslimScreen.kt"
BACKEND = ROOT / "supabase/functions/royalplus-sports/index.ts"
VALIDATION = ROOT / "supabase/functions/royalplus-sports/standings-validation.ts"
VALIDATION_TESTS = ROOT / "supabase/functions/royalplus-sports/standings-validation.test.ts"
CACHE_MIGRATION = ROOT / "supabase/migrations/20261112043947_royalplus_sports_response_cache.sql"
PUBLIC_RPC_MIGRATION = ROOT / "supabase/migrations/20261112045800_royalplus_sports_public_budget_rpc.sql"
LEGACY_QUOTA_MIGRATION = ROOT / "supabase/migrations/20261120100000_royalplus_sports_daily_budget_100.sql"
QUOTA_MIGRATION = ROOT / "supabase/migrations/20261208000100_royalplus_sports_free_source_budget_1000.sql"
APP_GRADLE = ROOT / "app/build.gradle.kts"

for path in (SPORTS, RANKINGS, ALERTS, HOME, MANIFEST, BACKEND, CACHE_MIGRATION, PUBLIC_RPC_MIGRATION, LEGACY_QUOTA_MIGRATION, QUOTA_MIGRATION, APP_GRADLE, MUSLIM, VALIDATION, VALIDATION_TESTS):
    assert path.is_file(), f"Required file is missing: {path.relative_to(ROOT)}"

sports = SPORTS.read_text(encoding="utf-8")
news = (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalSportsNews.kt").read_text(encoding="utf-8")
rankings = RANKINGS.read_text(encoding="utf-8")
backend = BACKEND.read_text(encoding="utf-8")
validation = VALIDATION.read_text(encoding="utf-8")
validation_tests = VALIDATION_TESTS.read_text(encoding="utf-8")
assert "RoyalSportsNewsRepository" in news
assert "news.google.com/rss/search" in news
assert '"كرة القدم السورية OR الدوري السوري OR منتخب سوريا"' in news
assert '"كرة القدم العربية OR دوري روشن OR منتخب عربي"' in news
assert '"football OR soccer OR UEFA OR FIFA"' in news
assert "CACHE_TTL = 30 * 60 * 1000L" in news
assert "delay(20 * 60 * 1000L)" in sports
assert "RoyalSportsStandingsPreview" in news
assert "val tvLayout = maxWidth >= 1000.dp" in news
assert "val tabletLayout = maxWidth >= 600.dp" in news
assert "private fun FeaturedMatchCard(" in news
assert "Phone-specific vertical layout" in news
assert "syrian_standings_stale_cache_rejected" in rankings
assert "syrian_standings_wrong_season" in rankings
assert "syrian_standings_invalid_team_or_rank_count" in rankings
assert "syrian_standings_empty_or_unplayed_table" in rankings
assert "standings_v3_" in rankings
assert "function seasonStartYear(value: unknown)" in validation
assert "function validateSyrianStandings(" in validation
assert "./standings-validation.ts" in backend
assert "_stale_or_empty_table" in validation
assert "provider-v9" in backend
assert "old season HTML was accepted" in validation_tests
assert "empty table was accepted" in validation_tests
assert "unplayed stale table was accepted" in validation_tests
assert "duplicate team names and ranks are rejected" in validation_tests
assert "async function fetchScoreMondoSyriaStandings" in backend
assert '"https://r.jina.ai/http://scoremondo.com/en/competition/syria-premier-league-4696/standings"' in backend
assert "Syria\\s+Football\\s+Season" in backend
assert "scoremondo_reader_season_unverified_" in backend
assert "scoremondo_reader_rows_" in backend
assert "scoremondo_reader_row_incomplete" in backend
assert 'validateSyrianStandings(await fetchScoreMondoSyriaStandings(season), season, "ScoreMondo")' in backend
assert 'source: "ScoreMondo"' in backend
assert "async function fetchRotascoreSyriaStandings" in backend
assert "ptsptspoints" in backend
assert "wwon" in backend and "ddrawn" in backend and "llost" in backend
assert "goalsAgainstFromColumn" in backend and "goalsFor - gd" in backend
assert "const goalsPair = rawGoals.match" in backend and "Number(goalsPair[2])" in backend
assert 'assertSeasonMatchesHtml(html, season, "orcascore")' in backend
assert 'assertSeasonMatchesHtml(html, season, "rotascore")' in backend
assert "async function fetchAfcSyriaStandings" in backend
assert '"https://scoremondo.com/en/competition/syria-premier-league-4696/standings"' in backend
assert "seasonStartYear(match[0]) === Number(season)" in backend
assert "scoreMondoHtml.matchAll" in backend and "afcByRank" in backend
assert "scoremondo_season_unverified_" in backend
assert "afc_expected_14_teams_got_" in backend and "scoremondo_expected_14_teams_got_" in backend
assert "afc_scoremondo_stats_mismatch_" in backend and "canonicalTeam(afc.team) !== canonical" in backend
assert 'source: "AFC+ScoreMondo"' in backend
assert 'validateSyrianStandings(await fetchSofaScoreStandings(leagueId, season), season, "SofaScore")' in backend
assert 'validateSyrianStandings(await fetchOrcaScoreSyriaStandings(season), season, "OrcaScore")' in backend
assert 'validateSyrianStandings(await fetchRotascoreSyriaStandings(season), season, "Rotascore")' in backend
assert 'validateSyrianStandings(await fetchAfcSyriaStandings(season), season, "AFC")' in backend
assert "val tvLayout = maxWidth >= 1000.dp" in news
assert "val tabletLayout = maxWidth >= 600.dp" in news
assert "private fun FeaturedMatchCard(" in news
assert "provider-v9" in backend
assert "async function fetchRotascoreSyriaStandings" in backend
assert 'assertSeasonMatchesHtml(html, season, "orcascore")' in backend
assert 'assertSeasonMatchesHtml(html, season, "rotascore")' in backend
assert "async function fetchAfcSyriaStandings" in backend
assert '"https://scoremondo.com/en/competition/syria-premier-league-4696/standings"' in backend
assert "seasonStartYear(match[0]) === Number(season)" in backend
assert "scoreMondoHtml.matchAll" in backend and "afcByRank" in backend
assert "scoremondo_season_unverified_" in backend
assert "afc_expected_14_teams_got_" in backend and "scoremondo_expected_14_teams_got_" in backend
assert "afc_scoremondo_stats_mismatch_" in backend and "canonicalTeam(afc.team) !== canonical" in backend
assert 'source: "AFC+ScoreMondo"' in backend
assert 'validateSyrianStandings(await fetchOrcaScoreSyriaStandings(season), season, "OrcaScore")' in backend
assert 'validateSyrianStandings(await fetchRotascoreSyriaStandings(season), season, "Rotascore")' in backend
assert 'validateSyrianStandings(await fetchAfcSyriaStandings(season), season, "AFC")' in backend
assert "val tvLayout = maxWidth >= 1000.dp" in news
assert "val tabletLayout = maxWidth >= 600.dp" in news
assert "Phone-specific vertical layout: never scale down the TV dashboard." in news
assert "FeaturedMatchCard(" in news
assert "provider-v9" in backend
assert "async function fetchRotascoreSyriaStandings" in backend
assert 'assertSeasonMatchesHtml(html, season, "orcascore")' in backend
assert 'assertSeasonMatchesHtml(html, season, "rotascore")' in backend
assert "async function fetchAfcSyriaStandings" in backend
assert '"https://scoremondo.com/en/competition/syria-premier-league-4696/standings"' in backend
assert "seasonStartYear(match[0]) === Number(season)" in backend
assert "scoreMondoHtml.matchAll" in backend and "afcByRank" in backend
assert "scoremondo_season_unverified_" in backend
assert "afc_expected_14_teams_got_" in backend and "scoremondo_expected_14_teams_got_" in backend
assert "afc_scoremondo_stats_mismatch_" in backend and "canonicalTeam(afc.team) !== canonical" in backend
assert 'source: "AFC+ScoreMondo"' in backend
assert 'validateSyrianStandings(await fetchSofaScoreStandings(leagueId, season), season, "SofaScore")' in backend
assert 'validateSyrianStandings(await fetchOrcaScoreSyriaStandings(season), season, "OrcaScore")' in backend
assert 'validateSyrianStandings(await fetchRotascoreSyriaStandings(season), season, "Rotascore")' in backend
assert 'validateSyrianStandings(await fetchAfcSyriaStandings(season), season, "AFC")' in backend
assert "topScorers" not in news and "topAssists" not in news

rankings = RANKINGS.read_text(encoding="utf-8")
alerts = ALERTS.read_text(encoding="utf-8")
home = HOME.read_text(encoding="utf-8")
muslim = MUSLIM.read_text(encoding="utf-8")

# Muslim prayer city selection sits immediately below the seven-day timetable.
assert "listOf(2, 3, 1, 13)" in muslim
assert "More cities" in muslim
assert muslim.index('val prayerColumns = listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha")') < muslim.index("listOf(2, 3, 1, 13)")
for city in ("دمشق", "مكة المكرمة", "إسطنبول", "القاهرة", "الإسكندرية", "بيروت", "عمّان", "القدس", "الكويت", "الدوحة", "أبوظبي", "دبي", "تونس"):
    assert city in muslim, f"Missing prayer city: {city}"
assert "PrayerTimesRepository.fetch(" in muslim
assert "timeZoneId = zoneId" in muslim

# The only user-facing sports category is football; both match tabs remain.
assert "LIVE, UPCOMING, FINISHED, RANKINGS" in sports
assert 'arabic -> "الرياضة"' in sports
assert 'turkish -> "SPOR"' in sports and 'else -> "SPORTS"' in sports
assert "RoyalSportsGlyph.FOOTBALL" in sports
assert "RoyalSportsGlyph.FIXTURES" in sports
assert "RoyalSportsGlyph.LIVE" in sports
assert "RoyalSportsGlyph.RESULTS" in sports
assert "RoyalSportsTab.LIVE" in sports
assert "RoyalSportsTab.UPCOMING" in sports
assert "RoyalSportsTab.FINISHED" in sports
assert "RoyalSportsTab.RANKINGS" in sports
assert "RoyalSportsMatchBucket.LIVE" in sports
assert "RoyalSportsMatchBucket.NOT_STARTED" in sports
assert "RoyalSportsMatchBucket.PLAYED" in sports
assert "media.api-sports.io" in sports
assert "api.fifa.com" in sports
assert "connection.contentType" in sports
assert '"image/svg+xml"' in sports
assert "bounds.outWidth <= 0 || bounds.outHeight <= 0" in sports
assert "leagueLogo = league.optString(\"logo\", \"\")" in sports
assert "countryFlag = league.optString(\"flag\", \"\")" in sports
assert "homeLogo = home.optString(\"logo\", \"\")" in sports
assert "awayLogo = away.optString(\"logo\", \"\")" in sports
assert "Icons.Rounded.SportsSoccer" not in sports
for other_sport in ("Basketball", "Tennis", "Volleyball", "Cricket", "Baseball"):
    assert other_sport.lower() not in sports.lower(), f"Unexpected sport category: {other_sport}"
assert "site.api.espn.com" in (ROOT / "supabase/functions/royalplus-sports/index.ts").read_text(encoding="utf-8")
assert "5 * 60" in (ROOT / "supabase/functions/royalplus-sports/index.ts").read_text(encoding="utf-8")
assert '"/standings"' in (ROOT / "supabase/functions/royalplus-sports/index.ts").read_text(encoding="utf-8") or '"standings"' in (ROOT / "supabase/functions/royalplus-sports/index.ts").read_text(encoding="utf-8")
manifest = MANIFEST.read_text(encoding="utf-8")
backend = BACKEND.read_text(encoding="utf-8")
validation = VALIDATION.read_text(encoding="utf-8")
validation_tests = VALIDATION_TESTS.read_text(encoding="utf-8")
migration = CACHE_MIGRATION.read_text(encoding="utf-8")
public_rpc_migration = PUBLIC_RPC_MIGRATION.read_text(encoding="utf-8")
quota_migration = QUOTA_MIGRATION.read_text(encoding="utf-8")
gradle = APP_GRADLE.read_text(encoding="utf-8")

# The mobile app must contain only the public Supabase client key.
for forbidden in ("API_SPORTS_KEY", "SUPABASE_SERVICE_ROLE_KEY", "service_role", "x-apisports-key", "v3.football.api-sports.io"):
    assert forbidden not in sports, f"Server-only credential/provider detail leaked into app source: {forbidden}"
assert "sb_publishable_" in sports
assert "AndroidKeyStore" in sports and "AES/GCM/NoPadding" in sports
assert "/auth/v1/signup" in sports and "refresh_token" in sports
assert "/functions/v1/royalplus-sports" in sports

# Sports must be a first-party launcher destination; weather, audio and wallpapers are not replaced.
assert "SPORTS" in home and "RoyalSportsScreen(language = selectedLanguage)" in home
assert "sportsBall = true" in home and "royal_sports_luxe" in home
assert "var selectedTab by remember { mutableStateOf(RoyalSportsTab.LIVE) }" in sports
assert 'arabic -> listOf("مباريات اليوم", "انتهت", "التصنيفات")' in sports
assert "RoyalSportsTab.LIVE -> true" in sports
assert "formatFixtureClock(fixture.date, TimeZone.getTimeZone(\"GMT\"))" in sports
assert "delay(5 * 60 * 1000L)" in sports
assert '"GMT "' in sports
assert "جارية الآن • الشوط الأول" in sports and "جارية الآن • الشوط الثاني" in sports
assert "Icons.Rounded.SportsSoccer" not in home
assert "ACCESS_NETWORK_STATE" in manifest and "android.permission.INTERNET" in manifest
assert 'android.permission.POST_NOTIFICATIONS' in manifest
assert "minSdk = 24" in gradle
assert "minSdk = 23" not in gradle
assert 'androidx.work:work-runtime-ktx:2.9.1' in gradle

# Server-side authentication, global budget, query bounds and cache must remain enforced.
assert "admin.auth.getUser(token)" in backend
assert "consume_royalplus_sports_request" in backend
assert '.rpc("consume_royalplus_sports_request")' in backend
assert '.schema("private")' not in backend
assert "royalplus_sports_response_cache" in backend
assert "if (cacheKey.length > 512)" in backend
assert 'const cacheKey = resource === "standings"' in backend
assert "standings:provider-v9" in backend
assert "API_SPORTS_KEY" not in backend and "x-apisports-key" not in backend
assert "verify_jwt" not in backend  # Gateway verification is configured as true at deployment.
assert "fifa_rankings" in backend
assert 'view === "upcoming" || params.has("next")' in backend
assert 'view === "finished" || params.has("last")' in backend
assert 'view === "live" && params.get("live") !== "all" && !params.has("date")' in backend
assert 'resource === "fixtures" && (view === "upcoming" || view === "finished" || params.has("from") || params.has("to"))' in backend
assert 'RoyalSportsTab.LIVE -> "date=$today&$timeZoneParam"' in sports
assert 'RoyalSportsTab.UPCOMING -> "from=$today&to=${dateOffset(7)}&$timeZoneParam"' in sports
assert 'RoyalSportsTab.FINISHED -> "from=${dateOffset(-7)}&to=$today&$timeZoneParam"' in sports
assert "loadFixtures(context, RoyalSportsTab.LIVE)" in alerts
assert "loadFixtures(context, RoyalSportsTab.UPCOMING)" in alerts
assert "const dayMs = 24 * 60 * 60 * 1000" in backend
assert "const maxWindowMs = 7 * dayMs" in backend
assert 'view === "upcoming" ? 1 : 8' in backend
assert 'view === "finished" ? 1 : 8' in backend
assert "toTime - fromTime > maxWindowMs" in backend
assert "fixture_view_requires_current_seven_day_window" in backend
assert 'incoming.searchParams.get("view")' in backend
assert 'if (cacheKey.length > 512)' in backend
assert 'key === "resource" || key === "view"' in backend
assert "standings:provider-v9" in backend
assert "rankingschedules/all" in backend
assert "rankingsbyschedule" in backend
assert "https://api.fifa.com/api/v3/picture/flags-sq-2/" in backend
assert "countryCode = /^[A-Z]{3}$/.test(code)" in backend
assert "resource === \"standings\"" in backend
assert "fetchEspnStandings" in backend
assert 'if (season !== "2026") url.searchParams.set("season", season)' in backend
assert "fetchSofaScoreStandings" in backend
assert 'const base = "https://www.sofascore.com/api/v1"' in backend
assert "Prefer SofaScore's structured standings API" in backend
assert 'validateSyrianStandings(await fetchSofaScoreStandings(leagueId, season), season, "SofaScore")' in backend
assert 'validateSyrianStandings(await fetchAfcSyriaStandings(season), season, "AFC")' in backend
assert '"X-Requested-With": "XMLHttpRequest"' in backend
assert '"standings_v3_${competition.id}_${competition.season}"' in rankings
assert '"425": {' in backend and 'tournamentId: "17243"' in backend
assert 'leagueId === "425"' in backend and "fetchAfcSyriaStandings" in backend
assert "standings:provider-v9" in backend
assert "fetchAfcSyriaStandings(season)" in backend
assert "site.web.api.espn.com" in backend
assert "img.sofascore.com" in sports
assert "ESPN_STANDINGS_LEAGUES" in backend
assert "ESPN_FIXTURE_LEAGUES" in backend
assert backend.count('{ slug: "') >= 31
assert "fetchEspnFixtures(params, view)" in backend
assert "dates.map((date) => fetchTheSportsDbSyriaFixtures(date).catch(() => []))" in backend
assert "async function fetchDarbahSyriaFixtures" in backend
assert '"https://darbah.com/en/league/syria-premier-league/fixtures/"' in backend
assert '"https://www.thesportsdb.com/api/v1/json/123/search_all_teams.php?l=Syrian%20Premier%20League"' in backend
assert "existingSyriaPairs.has(key)" in backend
assert '"Asia/Damascus"' in backend
assert "canonicalSyrianTeamName" in backend
assert "kickoffMs <= now" in backend
assert "fetchTheSportsDbLiveFixtures()" in backend
assert 'String(event.idLeague ?? "") === "5256"' in backend
assert "fetchAfcSyriaStandings" in backend
assert "https://www.the-afc.com/en/livescores/asian_leagues/association/MA37" in backend
assert "https://www.thesportsdb.com/api/v1/json/123/eventsday.php" in backend
assert "fixtures:espn-v3" in backend
assert "dates.map((date) => fetchTheSportsDbSyriaFixtures(date).catch(() => []))" in backend
assert "if (dates.includes(today))" in backend
assert "standings:provider-v9" in backend
assert "r2.thesportsdb.com" in sports
assert 'Regex("/images/media/(team|league)/badge/.+\\\\.png(?:/tiny)?")' in sports
assert 'if (entry.wins < 0 || entry.draws < 0 || entry.losses < 0) "—"' in rankings

assert '"uefa.champions"' in backend
assert '"afc.asian.cup"' in backend
assert 'resource === "fixtures"' in backend
assert "limit: 1000" in backend and "limit: 90" not in backend
assert "1000 - v_rolling_count" in quota_migration
assert "v_rolling_count < 1000 and v_daily_count < 1000 and v_minute_count < 8" in quota_migration
assert "'limit', 1000" in quota_migration

# The response cache is private to the service role.
assert "enable row level security" in migration.lower()
assert "revoke all" in migration.lower()
assert "grant select, insert, update, delete" in migration.lower()
assert "security invoker" in public_rpc_migration.lower()
assert "grant execute" in public_rpc_migration.lower()

graphics = (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalSportsGraphics.kt").read_text(encoding="utf-8")
assert "rememberInfiniteTransition" in graphics and "rotationDegrees = rotation" in graphics
assert "RoyalSportsDashboard(" in sports and "RoyalSportsNewsPanel(" in sports
assert 'round = league.optString("round", "")' in sports
assert 'leg = fixture.optString("leg", item.optString("leg", ""))' in sports
assert '"date=$today&$timeZoneParam"' in sports
assert '"from=$today&to=${dateOffset(7)}&$timeZoneParam"' in sports
assert '"from=${dateOffset(-7)}&to=$today&$timeZoneParam"' in sports
assert "private fun dateOffset(days: Int)" in sports
assert "import java.util.Calendar" in sports
assert "RoyalSportsFavoriteTeam" in alerts
assert "RoyalSportsFavorites" in alerts
assert "loadAlertSettings" in alerts
assert "matchReminders" in alerts and "goalAlerts" in alerts and "resultAlerts" in alerts
assert "PeriodicWorkRequestBuilder<RoyalSportsAlertsWorker>" in alerts
assert "POLL_INTERVAL_MINUTES = 30L" in alerts
assert "OneTimeWorkRequestBuilder<RoyalSportsMatchReminderWorker>" in alerts
assert "setInitialDelay(delayMillis" in alerts
assert "processFinishedResults" in alerts and "processLiveScores" in alerts
assert "homeScored = previousHome != null && home > previousHome" in alerts
assert "awayScored = previousAway != null && away > previousAway" in alerts
assert "Your favorite team's match is starting soon" in alerts
assert "Your favorite team's match starts in 30 minutes" in alerts
assert "NotificationChannel" in alerts and "POST_NOTIFICATIONS" in alerts
assert "RoyalSportsAlertsScheduler.refresh(this)" in (ROOT / "app/src/main/java/com/royalplus/launcher/RoyalPlusApplication.kt").read_text(encoding="utf-8")
assert 'homeTeamId = home.optInt("id", 0)' in sports and 'awayTeamId = away.optInt("id", 0)' in sports
assert "favoriteTeamIds" in sports and "SportsFavoriteTeamToggle" in sports
assert ".clickable { onOpenDetails(fixture) }" in sports
assert "SportsMatchDetailsPage(" in sports
assert "BackHandler(enabled = true)" in sports
assert "SportsMatchDetailLine" in sports
assert 'venue = fixture.optJSONObject("venue")' in sports
assert 'venueName = venue.optString("name", "")' in sports
assert 'venueCity = venue.optString("city", "")' in sports
assert 'leg = fixture.optString("leg", item.optString("leg", ""))' in sports
assert 'timeZone = TimeZone.getDefault()' in sports
assert "private fun localizedCompetitionWeek" in sports
assert "private fun localizedFixtureLeg" in sports
assert "Opening this file sends no additional API request." in sports
assert "The current fixture provider does not supply channel names for this match" in sports
assert "SportsFavoritesDialog" in sports and "onToggleAlert" in sports
assert "مباراة فريقك المفضل بعد 30 دقيقة" in alerts
assert "localizedFootballRound" in sports
assert "private fun localizedFootballLeagueName(" in sports
assert "localizedFootballLeagueName(fixture.league, fixture.country, arabic, turkish)" in sports
assert 'isSyria && isPremierLeague' in sports
assert '"الدوري السوري الممتاز"' in sports

rankings = RANKINGS.read_text(encoding="utf-8")
assert "favoriteTeamIds: Set<Int>" in rankings
assert "onToggleFavoriteTeam: (RoyalSportsFavoriteTeam) -> Unit" in rankings
assert "RoyalSportsFavoriteTeam(entry.teamId, entry.team, entry.logo)" in rankings
assert "isFavorite = entry.teamId in favoriteTeamIds" in rankings
assert "RoyalSportsGlyph.FAVORITES" in rankings
assert "RoyalSportsIcon(" in rankings
for required in (
    "NATIONAL_TEAMS", "DOMESTIC_LEAGUES", "INTERNATIONAL_GROUPS",
    "loadFifaTop100", "loadStandings", "take(100)",
    "FIFA World Ranking", "relegation", "RoyalSportsProviderImage",
):
    assert required.lower() in rankings.lower(), f"Missing rankings feature: {required}"
assert "calculateLocalStandingsMovement" in rankings
assert "return synchronized(preferences)" in rankings
assert '"royalplus_sports_standings"' in rankings
assert "oldRank - currentRank" in rankings
assert '"_movements"' in rankings
assert "reminderSentForKickoff" in alerts and "markReminderSent" in alerts
assert "calculateStandingMovement" in rankings
# Keep the requested Saudi league and verify the Syrian league's API-Football v3 ID.
assert 'RoyalSportsRankingCompetition(307, "Saudi Pro League", SEASON, "Saudi Arabia")' in rankings
assert 'RoyalSportsRankingCompetition(425, "Premier League", SEASON, "Syria")' in rankings
assert 'RoyalSportsRankingCompetition(5, "UEFA Nations League", SEASON, "Europe")' in rankings
assert 'key.contains("nations league") -> "دوري الأمم الأوروبية"' in rankings
assert 'key.contains("nations league") -> "UEFA Uluslar Ligi"' in rankings
assert 'Regex("""(?i)\\bleague\\s+([a-d])(?:\\s*[-–]?\\s*group\\s*(\\d+))?\\b""")' in rankings
assert "Lig $league • Grup $groupNumber" in rankings
assert "الدوري $league • المجموعة $groupNumber" in rankings
assert "val isArchived: Boolean = false" in rankings
assert rankings.count("isArchived = true") == 5
assert "selectedCompetition?.isArchived == true" in rankings
assert " • أرشيف" in rankings
assert rankings.index('RoyalSportsRankingCompetition(2, "UEFA Champions League"') < rankings.index('RoyalSportsRankingCompetition(1, "FIFA World Cup"')
assert 'isSyria && key.contains("premier league") -> "الدوري السوري الممتاز"' in rankings
assert 'isSyria && key.contains("premier league") -> "Suriye Premier Ligi"' in rankings
assert "topScorers" not in rankings and "topAssists" not in rankings
assert "RoyalV20SportsIcon" not in sports + home + graphics
assert "SportsPitchGlassBackground" in graphics
assert "RoyalSportsIconId" not in sports
print("ROYAL+ sports security, native graphics, grouped fixtures, rotating navigation ball and Android compatibility guards passed.")

# All favorite controls and the standings favorite column use native sports graphics, not text stars.
assert 'text = if (selected) "★" else "☆"' not in sports
assert 'text = if (isFavorite) "★" else "☆"' not in rankings
assert "RoyalSportsGlyph.FAVORITES" in rankings and "RoyalSportsGlyph.FAVORITES" in sports
