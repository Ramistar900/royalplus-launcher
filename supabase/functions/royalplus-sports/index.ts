import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";
import { assertSeasonMatchesHtml, seasonStartYear, validateSyrianStandings } from "./standings-validation.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};

function json(body: unknown, status = 200, extra: Record<string, string> = {}) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, ...extra },
  });
}

type SportsResource = "fixtures" | "standings" | "fifa_rankings";

type EspnStandingsGroup = { name: string; entries: Record<string, unknown>[] };

const ESPN_STANDINGS_LEAGUES: Record<string, string> = {
  "39": "eng.1",
  "140": "esp.1",
  "135": "ita.1",
  "78": "ger.1",
  "61": "fra.1",
  "203": "tur.1",
  "307": "ksa.1",
  "2": "uefa.champions",
  "3": "uefa.europa",
  "5": "uefa.nations",
  "1": "fifa.world",
  "4": "uefa.euro",
  "6": "caf.nations",
  "9": "conmebol.america",
  "17": "afc.asian.cup",
};

const SOFASCORE_STANDINGS_LEAGUES: Record<string, { tournamentId: string; pagePath: string }> = {
  "425": {
    tournamentId: "17243",
    pagePath: "/football/tournament/syria/premier-league/17243",
  },
};

function espnStat(entry: Record<string, unknown>, names: string[]): number | null {
  const stats = Array.isArray(entry.stats)
    ? entry.stats as Record<string, unknown>[]
    : [];
  for (const name of names) {
    const stat = stats.find((item) =>
      String(item.name ?? item.abbreviation ?? "").toLowerCase() === name.toLowerCase()
    );
    if (!stat) continue;
    const value = asNumber(stat.value ?? stat.displayValue);
    if (value !== null) return value;
  }
  return null;
}

function collectEspnStandings(
  node: unknown,
  inheritedName: string,
  groups: EspnStandingsGroup[],
  depth = 0,
): void {
  if (!node || typeof node !== "object" || depth > 5) return;
  const item = node as Record<string, unknown>;
  const name = String(item.name ?? item.displayName ?? inheritedName ?? "").trim();
  const standings = item.standings && typeof item.standings === "object"
    ? item.standings as Record<string, unknown>
    : null;
  const entries = Array.isArray(standings?.entries)
    ? standings.entries as Record<string, unknown>[]
    : [];
  if (entries.length > 0) {
    const tableName = String(standings?.name ?? "").trim();
    const isNamedGroup = /^(group\s+|league phase$|final group$)/i.test(name);
    const isSeasonLabel = /^\d{4}[-/]\d{2}/.test(name);
    const resolvedName = isNamedGroup
      ? name
      : tableName.toLowerCase() === "overall" || isSeasonLabel
      ? "Overall standings"
      : tableName || name || inheritedName || "Overall standings";
    groups.push({ name: resolvedName, entries });
    return;
  }
  if (Array.isArray(item.children)) {
    for (const child of item.children) {
      collectEspnStandings(child, name || inheritedName, groups, depth + 1);
    }
  }
}

function espnStableTeamId(rawId: unknown, teamName: string): number {
  const numeric = asNumber(rawId);
  if (numeric !== null && numeric > 0 && numeric < 1_000_000_000) {
    // Keep ESPN ids in a separate range from the old API-Football ids so
    // existing favourites are never accidentally assigned to another club.
    return 1_000_000_000 + Math.trunc(numeric);
  }
  let hash = 2166136261;
  for (const character of teamName.toLowerCase()) {
    hash = Math.imul(hash ^ character.charCodeAt(0), 16777619);
  }
  return 1_000_000_000 + ((hash >>> 0) % 1_000_000_000);
}

async function fetchSofaScoreStandings(
  leagueId: string,
  season: string,
): Promise<Record<string, unknown>> {
  const source = SOFASCORE_STANDINGS_LEAGUES[leagueId];
  if (!source) throw new Error("standings_source_unsupported");
  const base = "https://www.sofascore.com/api/v1";
  const headers = {
    "Accept": "application/json, text/plain, */*",
    "Accept-Language": "en-US,en;q=0.9,ar;q=0.8",
    "Origin": "https://www.sofascore.com",
    "X-Requested-With": "XMLHttpRequest",
    "Referer": `https://www.sofascore.com${source.pagePath}`,
    "User-Agent": "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
  };
  const seasonsResponse = await fetch(
    `${base}/unique-tournament/${source.tournamentId}/seasons`,
    { headers, signal: AbortSignal.timeout(15000) },
  );
  if (!seasonsResponse.ok) throw new Error(`sofascore_seasons_http_${seasonsResponse.status}`);
  const seasonsBody = await seasonsResponse.json() as Record<string, unknown>;
  const seasons = Array.isArray(seasonsBody.seasons)
    ? seasonsBody.seasons as Record<string, unknown>[]
    : [];
  const requestedStartYear = Number(season);
  const selectedSeason = seasons.find((item) =>
    seasonStartYear(item.year) === requestedStartYear || seasonStartYear(item.name) === requestedStartYear
  );
  const seasonId = String(selectedSeason?.id ?? "");
  if (!/^\d{1,12}$/.test(seasonId)) {
    const available = seasons.map((item) => String(item.year ?? item.name ?? item.id ?? "")).slice(0, 12);
    throw new Error(`sofascore_season_unavailable_requested_${season}_available_${available.join(",") || "none"}`);
  }

  const standingsResponse = await fetch(
    `${base}/unique-tournament/${source.tournamentId}/season/${seasonId}/standings/total`,
    { headers, signal: AbortSignal.timeout(15000) },
  );
  if (!standingsResponse.ok) throw new Error(`sofascore_standings_http_${standingsResponse.status}`);
  const body = await standingsResponse.json() as Record<string, unknown>;
  const tables = Array.isArray(body.standings)
    ? body.standings as Record<string, unknown>[]
    : [];
  const normalizedGroups = tables.map((table) => {
    const rows = Array.isArray(table.rows) ? table.rows as Record<string, unknown>[] : [];
    const rawName = String(table.name ?? "").trim();
    const groupName = /^\d{2}\/\d{2}$/.test(rawName) || !rawName
      ? "Overall standings"
      : rawName;
    return rows.map((row, index) => {
      const team = row.team && typeof row.team === "object"
        ? row.team as Record<string, unknown>
        : {};
      const teamId = team.id ?? row.teamId;
      const teamName = String(team.name ?? team.shortName ?? "—").trim();
      const goalsFor = asNumber(row.scoresFor);
      const goalsAgainst = asNumber(row.scoresAgainst);
      const promotion = row.promotion && typeof row.promotion === "object"
        ? row.promotion as Record<string, unknown>
        : {};
      const descriptions = Array.isArray(row.descriptions)
        ? row.descriptions.map((item) => {
          if (typeof item === "string") return item;
          if (!item || typeof item !== "object") return "";
          const detail = item as Record<string, unknown>;
          return String(detail.description ?? detail.text ?? detail.name ?? "");
        }).filter(Boolean).join(" ")
        : "";
      return {
        rank: asNumber(row.position) ?? index + 1,
        team: {
          id: espnStableTeamId(teamId, teamName),
          name: teamName,
          logo: teamId ? `https://img.sofascore.com/api/v1/team/${encodeURIComponent(String(teamId))}/image` : "",
        },
        group: groupName,
        all: {
          played: asNumber(row.matches),
          win: asNumber(row.wins),
          draw: asNumber(row.draws),
          lose: asNumber(row.losses),
          goals: { for: goalsFor, against: goalsAgainst },
        },
        goalsDiff: asNumber(row.scoresDiff),
        points: asNumber(row.points),
        description: [String(promotion.text ?? ""), descriptions].filter(Boolean).join(" • "),
      };
    }).filter((entry) => entry.team.name !== "—");
  }).filter((group) => group.length > 0);
  if (normalizedGroups.flat().length !== 14) throw new Error("sofascore_standings_expected_14_teams");
  if (normalizedGroups.flat().some((row) => asNumber(row.rank) === null || asNumber(row.points) === null || asNumber((row.all as Record<string, unknown>).played) === null)) throw new Error("sofascore_standings_required_stats_missing");
  const firstTable = tables[0] ?? {};
  const tournament = firstTable.tournament && typeof firstTable.tournament === "object"
    ? firstTable.tournament as Record<string, unknown>
    : {};
  return {
    response: [{
      league: {
        id: Number(leagueId),
        name: String(tournament.name ?? "Syrian Premier League"),
        logo: "",
        season: Number(season),
        standings: normalizedGroups,
      },
    }],
    source: "SofaScore",
  };
}

async function fetchEspnStandings(
  leagueId: string,
  season: string,
): Promise<Record<string, unknown>> {
  const slug = ESPN_STANDINGS_LEAGUES[leagueId];
  if (!slug) throw new Error("standings_source_unsupported");
  const url = new URL(`https://site.web.api.espn.com/apis/v2/sports/soccer/${slug}/standings`);
  // ESPN resolves the active 2026/27 season by default; explicit season=2026
  // is inconsistently served for several domestic leagues, so pin only archives.
  if (season !== "2026") url.searchParams.set("season", season);
  url.searchParams.set("region", "us");
  url.searchParams.set("lang", "en");
  const upstream = await fetch(url, {
    headers: {
      "Accept": "application/json",
      "User-Agent": "Mozilla/5.0 (compatible; ROYALPlusSports/1.0)",
    },
    signal: AbortSignal.timeout(15000),
  });
  if (!upstream.ok) throw new Error("standings_provider_error");
  const body = await upstream.json() as Record<string, unknown>;
  const groups: EspnStandingsGroup[] = [];
  collectEspnStandings(body, "Overall standings", groups);
  if (groups.length === 0 && body.standings && typeof body.standings === "object") {
    collectEspnStandings({ name: "Overall standings", standings: body.standings }, "Overall standings", groups);
  }
  const normalizedGroups = groups.map((group) => group.entries.map((entry, index) => {
    const team = entry.team && typeof entry.team === "object"
      ? entry.team as Record<string, unknown>
      : {};
    const teamName = String(team.displayName ?? team.name ?? entry.displayName ?? "—").trim();
    const logos = Array.isArray(team.logos) ? team.logos as Record<string, unknown>[] : [];
    const logo = String(logos.find((item) => typeof item.href === "string")?.href ?? team.logo ?? "");
    const rank = espnStat(entry, ["rank"]) ?? asNumber(entry.rank) ?? index + 1;
    const played = espnStat(entry, ["gamesPlayed", "played"]) ?? 0;
    const wins = espnStat(entry, ["wins", "win"]) ?? 0;
    const draws = espnStat(entry, ["ties", "draws", "draw"]) ?? 0;
    const losses = espnStat(entry, ["losses", "loss"]) ?? 0;
    const goalsFor = espnStat(entry, ["pointsFor", "goalsFor"]) ?? 0;
    const goalsAgainst = espnStat(entry, ["pointsAgainst", "goalsAgainst"]) ?? 0;
    const goalsDiff = espnStat(entry, ["pointDifferential", "goalDifference", "goalsDiff"]) ??
      goalsFor - goalsAgainst;
    const points = espnStat(entry, ["points"]) ?? 0;
    return {
      rank,
      team: {
        id: espnStableTeamId(team.id ?? entry.teamId, teamName),
        name: teamName,
        logo,
      },
      group: group.name,
      all: {
        played,
        win: wins,
        draw: draws,
        lose: losses,
        goals: { for: goalsFor, against: goalsAgainst },
      },
      goalsDiff,
      points,
      description: entry.note && typeof entry.note === "object"
        ? String((entry.note as Record<string, unknown>).description ?? (entry.note as Record<string, unknown>).text ?? "")
        : String(entry.note ?? ""),
    };
  }).filter((entry) => entry.team.name !== "—"));
  if (normalizedGroups.every((group) => group.length === 0)) {
    throw new Error("standings_data_empty");
  }
  const leagueName = String(body.name ?? body.displayName ?? slug);
  const logos = Array.isArray(body.logos) ? body.logos as Record<string, unknown>[] : [];
  return {
    response: [{
      league: {
        id: Number(leagueId),
        name: leagueName,
        logo: String(logos.find((item) => typeof item.href === "string")?.href ?? ""),
        season: Number(season),
        standings: normalizedGroups,
      },
    }],
    source: "ESPN",
  };
}



type EspnFixtureLeague = { slug: string; country: string };

const ESPN_FIXTURE_LEAGUES: EspnFixtureLeague[] = [
  { slug: "eng.1", country: "England" },
  { slug: "esp.1", country: "Spain" },
  { slug: "ita.1", country: "Italy" },
  { slug: "ger.1", country: "Germany" },
  { slug: "fra.1", country: "France" },
  { slug: "tur.1", country: "Türkiye" },
  { slug: "ksa.1", country: "Saudi Arabia" },
  { slug: "uefa.champions", country: "Europe" },
  { slug: "uefa.europa", country: "Europe" },
  { slug: "uefa.nations", country: "Europe" },
  { slug: "fifa.world", country: "International" },
  { slug: "uefa.euro", country: "Europe" },
  { slug: "caf.nations", country: "Africa" },
  { slug: "conmebol.america", country: "South America" },
  { slug: "afc.asian.cup", country: "Asia" },
  { slug: "por.1", country: "Portugal" },
  { slug: "bel.1", country: "Belgium" },
  { slug: "sco.1", country: "Scotland" },
  { slug: "usa.1", country: "United States" },
  { slug: "bra.1", country: "Brazil" },
  { slug: "arg.1", country: "Argentina" },
  { slug: "jpn.1", country: "Japan" },
  { slug: "aus.1", country: "Australia" },
  { slug: "mex.1", country: "Mexico" },
  { slug: "gre.1", country: "Greece" },
  { slug: "swe.1", country: "Sweden" },
  { slug: "nor.1", country: "Norway" },
  { slug: "den.1", country: "Denmark" },
  { slug: "aut.1", country: "Austria" },
  { slug: "sui.1", country: "Switzerland" },
  { slug: "rus.1", country: "Russia" },
];

function espnFixtureStatus(status: Record<string, unknown>): string {
  const type = status.type && typeof status.type === "object"
    ? status.type as Record<string, unknown>
    : {};
  const state = String(type.state ?? "").toLowerCase();
  const detail = String(type.detail ?? type.shortDetail ?? type.description ?? "").toLowerCase();
  const period = asNumber(status.period) ?? 0;
  if (/postponed/.test(detail) || String(type.name ?? "").toLowerCase().includes("postponed")) return "PST";
  if (/cancel/.test(detail) || String(type.name ?? "").toLowerCase().includes("canceled")) return "CANC";
  if (/half.?time|halftime/.test(detail)) return "HT";
  if (/extra.?time/.test(detail)) return "ET";
  if (/(1st|first).*half/.test(detail)) return "1H";
  if (/(2nd|second).*half/.test(detail)) return "2H";
  if (state === "post" || type.completed === true) return "FT";
  if (/penalt/.test(detail) && state === "in") return "P";
  if (state === "pre") return "NS";
  if (state === "in") return period === 1 ? "1H" : period === 2 ? "2H" : "LIVE";
  return "NS";
}

function espnFixtureElapsed(status: Record<string, unknown>): number | null {
  const match = String(status.displayClock ?? "").match(/(\d{1,3})/);
  if (match) return Number(match[1]);
  const clock = asNumber(status.clock);
  return clock === null ? null : Math.floor(clock / 60);
}

function espnFixtureToApiFootball(
  event: Record<string, unknown>,
  league: Record<string, unknown>,
  country: string,
): Record<string, unknown> | null {
  const competitions = Array.isArray(event.competitions)
    ? event.competitions as Record<string, unknown>[]
    : [];
  const competition = competitions[0] ?? {};
  const competitors = Array.isArray(competition.competitors)
    ? competition.competitors as Record<string, unknown>[]
    : [];
  const home = competitors.find((team) => String(team.homeAway ?? "").toLowerCase() === "home");
  const away = competitors.find((team) => String(team.homeAway ?? "").toLowerCase() === "away");
  if (!home || !away) return null;
  const homeTeam = home.team && typeof home.team === "object" ? home.team as Record<string, unknown> : {};
  const awayTeam = away.team && typeof away.team === "object" ? away.team as Record<string, unknown> : {};
  const statusValue = competition.status && typeof competition.status === "object"
    ? competition.status as Record<string, unknown>
    : event.status && typeof event.status === "object"
    ? event.status as Record<string, unknown>
    : {};
  const statusType = statusValue.type && typeof statusValue.type === "object"
    ? statusValue.type as Record<string, unknown>
    : {};
  const leagueLogos = Array.isArray(league.logos) ? league.logos as Record<string, unknown>[] : [];
  const homeLogos = Array.isArray(homeTeam.logos) ? homeTeam.logos as Record<string, unknown>[] : [];
  const awayLogos = Array.isArray(awayTeam.logos) ? awayTeam.logos as Record<string, unknown>[] : [];
  const notes = Array.isArray(competition.notes) ? competition.notes as Record<string, unknown>[] : [];
  const venue = competition.venue && typeof competition.venue === "object" ? competition.venue as Record<string, unknown> : {};
  const address = venue.address && typeof venue.address === "object" ? venue.address as Record<string, unknown> : {};
  const homeName = String(homeTeam.displayName ?? homeTeam.name ?? homeTeam.shortDisplayName ?? "—");
  const awayName = String(awayTeam.displayName ?? awayTeam.name ?? awayTeam.shortDisplayName ?? "—");
  const leagueName = String(league.name ?? league.abbreviation ?? "Football");
  const shortStatus = espnFixtureStatus(statusValue);
  const rawDate = String(event.date ?? competition.date ?? "");
  const fixtureDate = rawDate.replace(/T(\d{2}:\d{2})Z$/, "T$1:00Z")
    .replace(/T(\d{2}:\d{2})([+-]\d{2}:?\d{2})$/, "T$1:00$2");
  const isNotStarted = shortStatus === "NS" || shortStatus === "PST" || shortStatus === "CANC";
  const season = event.season && typeof event.season === "object"
    ? asNumber((event.season as Record<string, unknown>).year) ?? 0
    : 0;
  return {
    fixture: {
      id: asNumber(event.id) ?? espnStableTeamId(event.uid ?? event.date, homeName + awayName),
      date: fixtureDate,
      status: {
        short: shortStatus,
        long: String(statusType.detail ?? statusType.description ?? statusType.shortDetail ?? ""),
        elapsed: espnFixtureElapsed(statusValue),
      },
      venue: { name: String(venue.fullName ?? ""), city: String(address.city ?? "") },
      referee: null,
      timezone: "UTC",
      timestamp: null,
      periods: { first: null, second: null },
      round: String(notes[0]?.headline ?? notes[0]?.text ?? ""),
    },
    league: {
      id: asNumber(league.id) ?? 0,
      name: leagueName,
      country,
      logo: String(leagueLogos.find((item) => typeof item.href === "string")?.href ?? ""),
      flag: "",
      season,
      round: String(notes[0]?.headline ?? ""),
    },
    teams: {
      home: {
        id: espnStableTeamId(homeTeam.id ?? home.id, homeName),
        name: homeName,
        logo: String(homeTeam.logo ?? homeLogos.find((item) => typeof item.href === "string")?.href ?? ""),
        winner: home.winner === true,
      },
      away: {
        id: espnStableTeamId(awayTeam.id ?? away.id, awayName),
        name: awayName,
        logo: String(awayTeam.logo ?? awayLogos.find((item) => typeof item.href === "string")?.href ?? ""),
        winner: away.winner === true,
      },
    },
    goals: { home: isNotStarted ? null : asNumber(home.score), away: isNotStarted ? null : asNumber(away.score) },
  };
}

function normalizedHtmlText(value: string): string {
  return value
    .replace(/<script[\s\S]*?<\/script>/gi, " ")
    .replace(/<style[\s\S]*?<\/style>/gi, " ")
    .replace(/<[^>]+>/g, " ")
    .replace(/&nbsp;/gi, " ")
    .replace(/&amp;/gi, "&")
    .replace(/&quot;/gi, '"')
    .replace(/&#39;|&#x27;|&apos;/gi, "'")
    .replace(/&ndash;/gi, "–")
    .replace(/&mdash;/gi, "—")
    .replace(/\s+/g, " ")
    .trim();
}

async function fetchScoreMondoSyriaStandings(season: string): Promise<Record<string, unknown>> {
  // ScoreMondo blocks direct server requests in some regions. Jina Reader relays
  // the public standings page as Markdown; validate its season identity and all
  // 14 complete rows before allowing it into the cache.
  const response = await fetch(
    "https://r.jina.ai/http://scoremondo.com/en/competition/syria-premier-league-4696/standings",
    {
      headers: {
        "Accept": "text/plain",
        "User-Agent": "Mozilla/5.0 (compatible; ROYALPlusSports/1.0)",
        "X-Return-Format": "markdown",
      },
      signal: AbortSignal.timeout(18000),
    },
  );
  if (!response.ok) throw new Error("scoremondo_reader_http_" + response.status);
  const markdown = await response.text();
  const requestedSeason = `${season}/${Number(season) + 1}`;
  const seasonIdentity = markdown.match(/Syria\s+Football\s+Season\s+((?:20\d{2}|\d{2})\s*[-/–]\s*(?:20)?\d{2})/i)?.[1] ??
    markdown.match(/^#\s+Premier League standings\s+((?:20\d{2}|\d{2})\s*[-/–]\s*(?:20)?\d{2})/im)?.[1] ??
    "";
  if (seasonStartYear(seasonIdentity) !== Number(season)) {
    throw new Error("scoremondo_reader_season_unverified_" + season);
  }
  if (!/scoremondo\.com\/en\/competition\/syria-premier-league-4696/i.test(markdown)) {
    throw new Error("scoremondo_reader_competition_unverified");
  }
  const tableLines = markdown.split(/\r?\n/)
    .filter((line) => /^\|\s*\d+\s*\|/.test(line));
  if (tableLines.length !== 14) {
    throw new Error("scoremondo_reader_rows_" + tableLines.length + "_expected_14");
  }
  const rows: Record<string, unknown>[] = tableLines.map((line) => {
    const cells = line.split("|").slice(1, -1).map((cell) => cell.trim());
    const teamCell = cells[1] ?? "";
    const teamName = teamCell
      .replace(/!\[[^\]]*\]\([^)]*\)/g, "")
      .replace(/^\[([^\]]+)\]\([^)]*\)$/, "$1")
      .trim();
    const goalsPair = String(cells[6] ?? "").match(/^(\d+)\s*[:\-–]\s*(\d+)$/);
    const number = (value: string) => {
      const parsed = Number(value.replace(/^\+/, "").replace(/,/g, "").trim());
      return Number.isInteger(parsed) ? parsed : null;
    };
    const rank = number(cells[0] ?? "");
    const played = number(cells[2] ?? "");
    const wins = number(cells[3] ?? "");
    const draws = number(cells[4] ?? "");
    const losses = number(cells[5] ?? "");
    const goalsFor = goalsPair ? Number(goalsPair[1]) : null;
    const goalsAgainst = goalsPair ? Number(goalsPair[2]) : null;
    const goalsDiff = number(cells[7] ?? "");
    const points = number(cells[8] ?? "");
    if (!teamName || ![
      rank, played, wins, draws, losses, goalsFor, goalsAgainst, goalsDiff, points,
    ].every((value) => value !== null)) {
      throw new Error("scoremondo_reader_row_incomplete");
    }
    const logo = teamCell.match(/!\[[^\]]*\]\((https?:\/\/[^)]+)\)/)?.[1] ?? "";
    return {
      rank,
      team: { id: espnStableTeamId(teamName, teamName), name: teamName, logo },
      group: "Overall standings",
      all: {
        played, win: wins, draw: draws, lose: losses,
        goals: { for: goalsFor, against: goalsAgainst },
      },
      goalsDiff,
      points,
      description: "",
    };
  });
  return {
    response: [{
      league: {
        id: 425,
        name: "Syrian Premier League",
        country: "Syria",
        logo: "",
        season: Number(season),
        standings: [rows],
      },
    }],
    source: "ScoreMondo",
  };
}

async function fetchOrcaScoreSyriaStandings(season: string): Promise<Record<string, unknown>> {
  const response = await fetch("https://orcascore.com/en/league/syrian-premier-league?tab=standings", {
    headers: {
      "Accept": "text/html,application/xhtml+xml",
      "Accept-Language": "en-US,en;q=0.9",
      "User-Agent": "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
      "Referer": "https://orcascore.com/",
    },
    signal: AbortSignal.timeout(18000),
  });
  if (!response.ok) throw new Error(`orcascore_page_http_${response.status}`);
  const html = await response.text();
  assertSeasonMatchesHtml(html, season, "orcascore");
  const tables = [...html.matchAll(/<table\b[^>]*>([\s\S]*?)<\/table>/gi)];
  const parsed = tables.map((table) => {
    const rows = [...table[1].matchAll(/<tr\b[^>]*>([\s\S]*?)<\/tr>/gi)];
    if (rows.length < 2) return null;
    const headerCells = [...rows[0][1].matchAll(/<t[hd]\b[^>]*>([\s\S]*?)<\/t[hd]>/gi)]
      .map((cell) => normalizedHtmlText(cell[1]).toLowerCase().replace(/[^a-z0-9]+/g, ""));
    const indexOf = (names: string[]) => headerCells.findIndex((value) => names.includes(value));
    const columns = {
      rank: indexOf(["#", "rank", "position"]),
      team: indexOf(["team", "club"]),
      played: indexOf(["p", "played", "mp", "pplayed"]),
      win: indexOf(["w", "won", "win", "wwon"]),
      draw: indexOf(["d", "drawn", "draw", "ddrawn"]),
      lose: indexOf(["l", "lost", "loss", "llost"]),
      gf: indexOf(["gf", "goalsfor", "gfgoalsfor"]),
      ga: indexOf(["ga", "goalsagainst", "gagoalsagainst"]),
      gd: indexOf(["gd", "goaldifference", "gdgoaldifference"]),
      points: indexOf(["pts", "points", "ptspoints", "ptspts", "ptsptspoints"]),
    };
    if (Object.entries(columns).some(([key, column]) => key !== "rank" && column < 0)) return null;
    const dataRows = rows.slice(1).map((row) =>
      [...row[1].matchAll(/<td\b[^>]*>([\s\S]*?)<\/td>/gi)].map((cell) => normalizedHtmlText(cell[1]))
    );
    return { columns, dataRows };
  }).find((table) => table !== null && table.dataRows.length >= 10);
  if (!parsed) throw new Error(`orcascore_table_not_found_html_${html.length}_tables_${tables.length}`);

  const teamsResponse = await fetch("https://www.thesportsdb.com/api/v1/json/123/search_all_teams.php?l=Syrian_Premier_League", {
    headers: { "Accept": "application/json", "User-Agent": "ROYAL-Launcher/1.0" },
    signal: AbortSignal.timeout(10000),
  }).catch(() => null);
  const teamBody = teamsResponse?.ok
    ? await teamsResponse.json().catch(() => ({})) as Record<string, unknown>
    : {};
  const teamCatalog = Array.isArray(teamBody.teams) ? teamBody.teams as Record<string, unknown>[] : [];
  const normalize = (value: string) => value.toLowerCase()
    .normalize("NFD").replace(/[\u0300-\u036f]/g, "")
    .replace(/[^a-z0-9]+/g, "");
  const aliases: Record<string, string> = {
    alkaramah: "alkaramah", alhoriyiasc: "hurriya", alhurriyasc: "hurriya",
    alnawaier: "nawair", qamishlisc: "qamishli", alfotuwasc: "alfotuwa",
    altaliyasc: "taliya", hutteensc: "hutteen", alshortasc: "shorta",
    alwahdasc: "wahda",
  };
  const rows: Record<string, unknown>[] = [];
  for (let index = 0; index < parsed.dataRows.length; index++) {
    const cells = parsed.dataRows[index];
    const value = (column: number) => column >= 0 ? cells[column] ?? "" : "";
    const number = (column: number) => {
      const raw = value(column).trim();
      return raw ? Number(raw.replace(/,/g, "")) : Number.NaN;
    };
    const teamName = value(parsed.columns.team).trim();
    const rank = number(parsed.columns.rank) || index + 1;
    const played = number(parsed.columns.played);
    const win = number(parsed.columns.win);
    const draw = number(parsed.columns.draw);
    const lose = number(parsed.columns.lose);
    const goalsFor = number(parsed.columns.gf);
    const goalsAgainst = number(parsed.columns.ga);
    const goalsDiff = number(parsed.columns.gd);
    const points = number(parsed.columns.points);
    if (!teamName || ![rank, played, win, draw, lose, goalsFor, goalsAgainst, goalsDiff, points].every(Number.isFinite)) continue;
    const key = aliases[normalize(teamName)] ?? normalize(teamName);
    const team = teamCatalog.find((candidate) => {
      const names = [candidate.strTeam, candidate.strTeamAlternate]
        .filter((item): item is string => typeof item === "string").map(normalize);
      return names.some((name) => name === key || name.includes(key) || key.includes(name));
    });
    rows.push({
      rank,
      team: {
        id: asNumber(team?.idAPIfootball) ?? asNumber(team?.idTeam) ?? espnStableTeamId(teamName, teamName),
        name: teamName,
        logo: String(team?.strBadge ?? ""),
      },
      group: "Overall standings",
      all: {
        played,
        win,
        draw,
        lose,
        goals: { for: goalsFor, against: goalsAgainst },
      },
      goalsDiff,
      points,
      description: "",
    });
  }
  if (rows.length !== 14) throw new Error(`orcascore_rows_invalid_${rows.length}_expected_14`);
  return {
    response: [{
      league: {
        id: 425,
        name: "Syrian Premier League",
        country: "Syria",
        logo: "https://r2.thesportsdb.com/images/media/league/badge/dpdlw31791694582.png",
        season: Number(season),
        standings: [rows.sort((a, b) => Number(a.rank) - Number(b.rank))],
      },
    }],
    source: "OrcaScore",
  };
}

async function fetchRotascoreSyriaStandings(season: string): Promise<Record<string, unknown>> {
  const response = await fetch("https://www.rotascore.com/en/league/syrian-premier-league/jednm9whz91ryox/standings", {
    headers: { "Accept": "text/html,application/xhtml+xml", "User-Agent": "Mozilla/5.0 (compatible; ROYALPlusSports/1.0)" },
    signal: AbortSignal.timeout(18000),
  });
  if (!response.ok) throw new Error("rotascore_http_" + response.status);
  const html = await response.text();
  assertSeasonMatchesHtml(html, season, "rotascore");
  const tables = [...html.matchAll(/<table\b[^>]*>([\s\S]*?)<\/table>/gi)];
  const parsed = tables.map((table) => {
    const trs = [...table[1].matchAll(/<tr\b[^>]*>([\s\S]*?)<\/tr>/gi)];
    if (trs.length < 15) return null;
    const heads = [...trs[0][1].matchAll(/<t[hd]\b[^>]*>([\s\S]*?)<\/t[hd]>/gi)].map((c) => normalizedHtmlText(c[1]).toLowerCase().replace(/[^a-z0-9]+/g, ""));
    const col = (values: string[]) => heads.findIndex((h) => values.includes(h));
    const c = {
      rank: col(["#", "rank", "position"]),
      team: col(["team", "club"]),
      played: col(["p", "played", "mp", "pplayed"]),
      win: col(["w", "won", "win", "wwon"]),
      draw: col(["d", "drawn", "draw", "ddrawn"]),
      lose: col(["l", "lost", "loss", "llost"]),
      gf: col(["gf", "goalsfor", "goals", "goalsgoals", "gfgoalsfor"]),
      ga: col(["ga", "goalsagainst", "gagoalsagainst"]),
      gd: col(["gd", "goaldifference", "gdgoaldifference"]),
      points: col(["pts", "points", "ptspoints", "ptspts", "ptsptspoints"]),
    };
    if (Object.entries(c).some(([key, column]) => key !== "rank" && key !== "ga" && column < 0)) return null;
    return { c, rows: trs.slice(1).map((tr) => [...tr[1].matchAll(/<td\b[^>]*>([\s\S]*?)<\/td>/gi)].map((cell) => normalizedHtmlText(cell[1]))) };
  }).find((table) => table !== null && table.rows.length >= 14);
  if (!parsed) throw new Error("rotascore_table_not_found");
  const rows: Record<string, unknown>[] = [];
  parsed.rows.forEach((cells, index) => {
    const value = (col: number) => col >= 0 ? cells[col] ?? "" : "";
    const number = (col: number) => {
      const raw = value(col).trim();
      return raw ? Number(raw.replace(/,/g, "")) : Number.NaN;
    };
    const team = value(parsed.c.team).trim(), rank = number(parsed.c.rank) || index + 1;
    const played = number(parsed.c.played);
    const win = number(parsed.c.win);
    const draw = number(parsed.c.draw);
    const lose = number(parsed.c.lose);
    const rawGoals = value(parsed.c.gf).trim();
    const goalsPair = rawGoals.match(/^(\d+)\s*[-–:]\s*(\d+)$/);
    const goalsFor = goalsPair ? Number(goalsPair[1]) : number(parsed.c.gf);
    const goalsAgainstFromColumn = number(parsed.c.ga);
    const gd = number(parsed.c.gd);
    // Rotascore's full table may show GF-GA in one cell (for example 22-3),
    // or GF with GD only. Parse the pair when present; otherwise derive GA=GF-GD.
    const goalsAgainst = goalsPair
      ? Number(goalsPair[2])
      : Number.isFinite(goalsAgainstFromColumn)
      ? goalsAgainstFromColumn
      : goalsFor - gd;
    const points = number(parsed.c.points);
    if (!team || ![rank, played, win, draw, lose, goalsFor, goalsAgainst, gd, points].every(Number.isFinite)) return;
    rows.push({
      rank,
      team: { id: espnStableTeamId(team, team), name: team, logo: "" },
      group: "Overall standings",
      all: { played, win, draw, lose, goals: { for: goalsFor, against: goalsAgainst } },
      goalsDiff: gd,
      points,
      description: "",
    });
  });
  if (rows.length !== 14) throw new Error("rotascore_expected_14_teams_got_" + rows.length);
  return { response: [{ league: { id: 425, name: "Syrian Premier League", country: "Syria", logo: "", season: Number(season), standings: [rows.sort((a, b) => Number(a.rank) - Number(b.rank))] } }], source: "Rotascore" };
}

async function fetchAfcSyriaStandings(season: string): Promise<Record<string, unknown>> {
  // AFC publishes a reliable compact 14-team table (MP/GD/points), but no
  // W/D/L/GF/GA. ScoreMondo publishes the complete season table. Cross-check
  // both sources before accepting the enriched rows; never synthesize stats.
  const [afcResponse, scoreMondoResponse] = await Promise.all([
    fetch("https://www.the-afc.com/en/livescores/asian_leagues/association/MA37", {
      headers: {
        "Accept": "text/html,application/xhtml+xml",
        "User-Agent": "Mozilla/5.0 (compatible; ROYALPlusSports/1.0)",
      },
      signal: AbortSignal.timeout(15000),
    }),
    fetch("https://scoremondo.com/en/competition/syria-premier-league-4696/standings", {
      headers: {
        "Accept": "text/html,application/xhtml+xml",
        "User-Agent": "Mozilla/5.0 (compatible; ROYALPlusSports/1.0)",
      },
      signal: AbortSignal.timeout(15000),
    }),
  ]);
  if (!afcResponse.ok) throw new Error("afc_page_http_" + afcResponse.status);
  if (!scoreMondoResponse.ok) throw new Error("scoremondo_page_http_" + scoreMondoResponse.status);

  const afcHtml = await afcResponse.text();
  const scoreMondoHtml = await scoreMondoResponse.text();
  const afcText = normalizedHtmlText(afcHtml);
  if (!/syrian football association/i.test(afcText) ||
      !/syrian premier league/i.test(afcText)) {
    throw new Error("afc_competition_identity_unverified");
  }

  const seasonHeadings = [
    ...scoreMondoHtml.matchAll(/<(title|h1|h2|h3)\b[^>]*>([\s\S]*?)<\/\1>/gi),
  ].map((match) => normalizedHtmlText(match[2]));
  if (!seasonHeadings.some((heading) =>
    /syria|syrian|premier league/i.test(heading) &&
    [...heading.matchAll(/(?:20\d{2}|\d{2})\s*[-/–]\s*(?:20)?\d{2}/g)]
      .some((match) => seasonStartYear(match[0]) === Number(season))
  )) {
    throw new Error("scoremondo_season_unverified_" + season);
  }

  const canonicalTeam = canonicalSyrianTeamName;
  const rowsFromTable = (tableHtml: string) =>
    [...tableHtml.matchAll(/<tr\b[^>]*>([\s\S]*?)<\/tr>/gi)].map((row) =>
      [...row[1].matchAll(/<t[dh]\b[^>]*>([\s\S]*?)<\/t[dh]>/gi)]
        .map((cell) => normalizedHtmlText(cell[1]))
    );

  const afcTable = [...afcHtml.matchAll(/<table\b[^>]*>([\s\S]*?)<\/table>/gi)]
    .map((match) => rowsFromTable(match[1]))
    .find((table) => {
      const headers = (table[0] ?? []).map((value) => value.trim().toLowerCase());
      return headers.includes("mp") && headers.includes("gd") &&
        headers.some((header) => header === "p" || header === "pts");
    });
  if (!afcTable) throw new Error("afc_table_not_found");
  const afcHeader = (afcTable[0] ?? []).map((value) => value.trim().toLowerCase());
  const afcRankCol = afcHeader.findIndex((value) => value === "name" || value === "team");
  const afcPlayedCol = afcHeader.indexOf("mp");
  const afcGdCol = afcHeader.indexOf("gd");
  const afcPointsCol = afcHeader.includes("p") ? afcHeader.indexOf("p") : afcHeader.indexOf("pts");
  const afcRows = afcTable.slice(1).map((cells) => {
    const nameCell = cells[afcRankCol] ?? "";
    const rankMatch = nameCell.match(/^(\d+)\s*/);
    return {
      rank: rankMatch ? Number(rankMatch[1]) : null,
      team: nameCell.replace(/^\d+\s*/, "").trim(),
      played: Number(cells[afcPlayedCol]),
      gd: Number(cells[afcGdCol]),
      points: Number(cells[afcPointsCol]),
    };
  }).filter((row) => row.rank !== null && row.team);
  if (afcRows.length !== 14) {
    throw new Error("afc_expected_14_teams_got_" + afcRows.length);
  }

  const scoreMondoTables = [...scoreMondoHtml.matchAll(/<table\b[^>]*>([\s\S]*?)<\/table>/gi)]
    .map((match) => rowsFromTable(match[1]));
  const scoreMondoTable = scoreMondoTables.find((table) => {
    const headers = (table[0] ?? []).map((value) => value.trim().toLowerCase());
    return headers.includes("#") && headers.includes("team") &&
      headers.includes("p") && headers.includes("w") &&
      headers.includes("d") && headers.includes("l") &&
      headers.includes("goals") && headers.includes("gd") &&
      (headers.includes("pts") || headers.includes("points"));
  });
  if (!scoreMondoTable) throw new Error("scoremondo_table_not_found");
  const headers = (scoreMondoTable[0] ?? []).map((value) => value.trim().toLowerCase());
  const col = (name: string) => headers.indexOf(name);
  const goalsColumn = col("goals");
  const fullRows = scoreMondoTable.slice(1).map((cells) => {
    const goalsPair = String(cells[goalsColumn] ?? "").match(/^(\d+)\s*[:\-–]\s*(\d+)$/);
    const value = (name: string) => Number(cells[col(name)]);
    return {
      rank: value("#"),
      team: String(cells[col("team")] ?? "").trim(),
      played: value("p"),
      wins: value("w"),
      draws: value("d"),
      losses: value("l"),
      goalsFor: goalsPair ? Number(goalsPair[1]) : Number.NaN,
      goalsAgainst: goalsPair ? Number(goalsPair[2]) : Number.NaN,
      goalsDiff: value("gd"),
      points: value(headers.includes("pts") ? "pts" : "points"),
    };
  }).filter((row) => row.team);
  if (fullRows.length !== 14) {
    throw new Error("scoremondo_expected_14_teams_got_" + fullRows.length);
  }

  const afcByRank = new Map(afcRows.map((row) => [row.rank, row]));
  const fullRanks = new Set<number>();
  const fullTeams = new Set<string>();
  const rows: Record<string, unknown>[] = fullRows.map((row) => {
    const afc = afcByRank.get(row.rank);
    const canonical = canonicalTeam(row.team);
    if (!afc || !canonical || canonicalTeam(afc.team) !== canonical) {
      throw new Error("afc_scoremondo_team_or_rank_mismatch_" + row.rank);
    }
    if (
      ![row.rank, row.played, row.wins, row.draws, row.losses,
        row.goalsFor, row.goalsAgainst, row.goalsDiff, row.points].every(Number.isInteger) ||
      row.rank < 1 || row.rank > 14 || row.played !== row.wins + row.draws + row.losses ||
      row.goalsDiff !== row.goalsFor - row.goalsAgainst ||
      row.played !== afc.played || row.goalsDiff !== afc.gd || row.points !== afc.points
    ) {
      throw new Error("afc_scoremondo_stats_mismatch_" + row.rank);
    }
    if (fullRanks.has(row.rank) || fullTeams.has(canonical)) {
      throw new Error("scoremondo_duplicate_row");
    }
    fullRanks.add(row.rank);
    fullTeams.add(canonical);
    return {
      rank: row.rank,
      team: { id: espnStableTeamId(row.team, row.team), name: row.team, logo: "" },
      group: "Overall standings",
      all: {
        played: row.played,
        win: row.wins,
        draw: row.draws,
        lose: row.losses,
        goals: { for: row.goalsFor, against: row.goalsAgainst },
      },
      goalsDiff: row.goalsDiff,
      points: row.points,
      description: "",
    };
  });
  if (fullRanks.size !== 14 || fullTeams.size !== 14) {
    throw new Error("scoremondo_table_integrity_failed");
  }
  return {
    response: [{
      league: {
        id: 425,
        name: "Syrian Premier League",
        country: "Syria",
        logo: "",
        season: Number(season),
        standings: [rows.sort((left, right) => Number(left.rank) - Number(right.rank))],
      },
    }],
    source: "AFC+ScoreMondo",
  };
}

function canonicalSyrianTeamName(value: string): string {
  const key = String(value ?? "").toLowerCase()
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/[^a-z0-9]+/g, "")
    .replace(/^(the)/, "")
    .replace(/(sc|club)$/, "");
  const aliases: Record<string, string> = {
    alkarama: "karamah", alkaramah: "karamah",
    alittihad: "ittihad", alittihadaleppo: "ittihad",
    homsalfidaa: "homsalfidaa",
    alhorriya: "horriya", alhorriyaaleppo: "horriya",
    alhurriya: "horriya", hurriya: "horriya",
    alshorta: "shorta", alshortadamascus: "shorta",
    hutteen: "hutteen", hottin: "hutteen",
    altaliya: "taliya", taliya: "taliya",
    aljaish: "jaish", aljaishdamascus: "jaish", aljaishscdamascus: "jaish",
    alnawair: "nawair", alnwair: "nawair", alnawaier: "nawair",
    alwahaida: "wahda", alwahda: "wahda",
    alwahdadamascus: "wahda", alwahdascdamascus: "wahda",
    alahli: "ahlidamascus", alahlidamascus: "ahlidamascus",
    damascusahli: "ahlidamascus", damascusalahlidamascus: "ahlidamascus",
    damascusalahli: "ahlidamascus",
    alfotuwa: "foutoua", alfoutoua: "foutoua", foutoua: "foutoua",
  };
  return aliases[key] ?? key;
}

async function fetchDarbahSyriaFixtures(): Promise<Record<string, unknown>[]> {
  const [scheduleResponse, teamsResponse] = await Promise.all([
    fetch("https://darbah.com/en/league/syria-premier-league/fixtures/", {
      headers: {
        "Accept": "text/html,application/xhtml+xml",
        "User-Agent": "Mozilla/5.0 (compatible; ROYALPlusSports/1.0)",
      },
      signal: AbortSignal.timeout(12000),
    }),
    fetch("https://www.thesportsdb.com/api/v1/json/123/search_all_teams.php?l=Syrian%20Premier%20League", {
      headers: { "Accept": "application/json", "User-Agent": "ROYAL-Launcher/1.0" },
      signal: AbortSignal.timeout(10000),
    }),
  ]);
  if (!scheduleResponse.ok || !teamsResponse.ok) return [];
  const pageText = normalizedHtmlText(await scheduleResponse.text());
  if (!/syrian premier league/i.test(pageText)) return [];
  const seasonMatch = pageText.match(/Season\s+(20\d{2})\s*[–-]\s*Syria/i);
  if (!seasonMatch) return [];
  const seasonStart = Number(seasonMatch[1]);

  const teamPayload = await teamsResponse.json() as Record<string, unknown>;
  const catalog = Array.isArray(teamPayload.teams)
    ? teamPayload.teams as Record<string, unknown>[]
    : [];
  if (catalog.length < 14) return [];
  const teamByKey = new Map<string, Record<string, unknown>>();
  for (const team of catalog) {
    const key = canonicalSyrianTeamName(String(team.strTeam ?? ""));
    if (key && asNumber(team.idTeam) !== null) teamByKey.set(key, team);
  }

  const matchdayMatches = [...pageText.matchAll(/Matchday\s+(\d+)/gi)];
  if (matchdayMatches.length === 0) return [];
  const latestRound = Math.max(...matchdayMatches.map((match) => Number(match[1])));
  const latestMatchday = matchdayMatches.find((match) => Number(match[1]) === latestRound);
  if (!latestMatchday || latestMatchday.index === undefined) return [];
  const footerIndex = pageText.indexOf("Install the Darbah app", latestMatchday.index);
  const scheduleBlock = pageText.slice(
    latestMatchday.index,
    footerIndex >= 0 ? footerIndex : pageText.length,
  );
  const markers = [...scheduleBlock.matchAll(/(\d{1,2}\s+[A-Za-z]{3})\s+(\d{2}:\d{2})\b/g)];
  const monthNumbers: Record<string, number> = {
    jan: 1, feb: 2, mar: 3, apr: 4, may: 5, jun: 6,
    jul: 7, aug: 8, sep: 9, oct: 10, nov: 11, dec: 12,
  };
  const aliases: Record<string, string[]> = {
    jaish: ["jaish", "al jaish"],
    tishreen: ["tishreen"],
    taliya: ["taliya", "al taliya"],
    ahlidamascus: ["damascus al ahli", "damascus al-ahli", "al-ahli damascus"],
    hutteen: ["hutteen", "hottin"],
    shorta: ["shorta", "al shorta", "al shorta damascus"],
    qamishli: ["qamishli"],
    foutoua: ["foutoua", "al foutoua", "al fotuwa"],
    ittihad: ["al ittihad", "ittihad"],
    homsalfidaa: ["homs al fidaa", "homs al-fidaa"],
    karamah: ["al karama", "al-karama", "al karam ah", "al-karamah"],
    horriya: ["horriya", "al horriya", "hurriya"],
    wahda: ["al wahda"],
    nawair: ["al nawaeir", "al nawair", "nawaeir", "nawair"],
  };
  const normalizeText = (value: string) => value.toLowerCase()
    .normalize("NFD").replace(/[\u0300-\u036f]/g, "")
    .replace(/[^a-z0-9]+/g, "");
  const localToUtcIso = (date: string, time: string): string => {
    const [year, month, day] = date.split("-").map(Number);
    const [hour, minute] = time.split(":").map(Number);
    const localWallMs = Date.UTC(year, month - 1, day, hour, minute);
    const parts = new Intl.DateTimeFormat("en-US", {
      timeZone: "Asia/Damascus",
      year: "numeric", month: "2-digit", day: "2-digit",
      hour: "2-digit", minute: "2-digit", hourCycle: "h23",
    }).formatToParts(new Date(localWallMs));
    const part = (name: string) => Number(parts.find((item) => item.type === name)?.value ?? "0");
    const localAtProbeMs = Date.UTC(
      part("year"), part("month") - 1, part("day"), part("hour"), part("minute"),
    );
    return new Date(localWallMs - (localAtProbeMs - localWallMs)).toISOString();
  };
  const output: Record<string, unknown>[] = [];
  const now = Date.now();
  for (let index = 0; index < markers.length; index++) {
    const marker = markers[index];
    if (marker.index === undefined) continue;
    const dateParts = String(marker[1]).trim().split(/\s+/);
    const day = Number(dateParts[0]);
    const month = monthNumbers[dateParts[1].toLowerCase()];
    if (!month || !Number.isInteger(day)) continue;
    const year = month < 7 ? seasonStart + 1 : seasonStart;
    const date = year + "-" + String(month).padStart(2, "0") + "-" + String(day).padStart(2, "0");
    const markerEnd = marker.index + marker[0].length;
    const nextIndex = markers[index + 1]?.index ?? scheduleBlock.length;
    const segment = scheduleBlock.slice(markerEnd, nextIndex);
    const normalizedSegment = normalizeText(segment);
    const teamKeys = Object.entries(aliases)
      .filter(([, names]) => names.some((name) => normalizedSegment.includes(normalizeText(name))))
      .map(([key]) => key);
    if (teamKeys.length !== 2) continue;

    const home = teamByKey.get(teamKeys[0]);
    const away = teamByKey.get(teamKeys[1]);
    if (!home || !away) continue;
    const kickoff = localToUtcIso(date, String(marker[2]));
    const kickoffMs = Date.parse(kickoff);
    // The page is a schedule, not a live-results provider. Never label a
    // past kickoff as NS; live/finished status must come from score providers.
    if (!Number.isFinite(kickoffMs) || kickoffMs <= now) continue;

    const fixtureKey = date + "|" + teamKeys[0] + "|" + teamKeys[1];
    let hash = 2166136261;
    for (const character of fixtureKey) {
      hash = Math.imul(hash ^ character.charCodeAt(0), 16777619);
    }
    const fixtureId = 2_000_000_000 + ((hash >>> 0) % 100_000_000);
    const homeName = String(home.strTeam ?? teamKeys[0]);
    const awayName = String(away.strTeam ?? teamKeys[1]);
    output.push({
      fixture: {
        id: fixtureId,
        date: kickoff,
        status: { short: "NS", long: "Not Started", elapsed: null },
        venue: {
          name: String(home.strStadium ?? ""),
          city: String(home.strLocation ?? "").split(",")[0].trim(),
        },
        referee: null,
        timezone: "UTC",
        timestamp: Math.floor(kickoffMs / 1000),
        periods: { first: null, second: null },
        round: String(latestRound),
      },
      league: {
        id: 425,
        name: "Syrian Premier League",
        country: "Syria",
        logo: "https://r2.thesportsdb.com/images/media/league/badge/dpdlw31791694582.png",
        flag: "",
        season: seasonStart,
        round: String(latestRound),
      },
      teams: {
        home: {
          id: asNumber(home.idTeam) ?? espnStableTeamId(homeName, homeName),
          name: homeName,
          logo: String(home.strBadge ?? ""),
          winner: false,
        },
        away: {
          id: asNumber(away.idTeam) ?? espnStableTeamId(awayName, awayName),
          name: awayName,
          logo: String(away.strBadge ?? ""),
          winner: false,
        },
      },
      goals: { home: null, away: null },
    });
  }
  return output;
}

async function fetchTheSportsDbSyriaFixtures(date: string): Promise<Record<string, unknown>[]> {
  const url = new URL("https://www.thesportsdb.com/api/v1/json/123/eventsday.php");
  url.searchParams.set("d", date);
  url.searchParams.set("s", "Soccer");
  url.searchParams.set("l", "5256");
  const response = await fetch(url, {
    headers: { "Accept": "application/json", "User-Agent": "ROYAL-Launcher/1.0" },
    signal: AbortSignal.timeout(10000),
  });
  if (!response.ok) return [];
  const body = await response.json() as Record<string, unknown>;
  const events = Array.isArray(body.events) ? body.events as Record<string, unknown>[] : [];
  return events.map((event) => {
    const timestamp = String(event.strTimestamp ?? "");
    const dateTime = timestamp
      ? (/[zZ]|[+-]\d{2}:?\d{2}$/.test(timestamp) ? timestamp : timestamp + "Z")
      : String(event.dateEvent ?? date) + "T" + String(event.strTime ?? "00:00:00") + "Z";
    const homeName = String(event.strHomeTeam ?? "—");
    const awayName = String(event.strAwayTeam ?? "—");
    return {
      fixture: {
        id: asNumber(event.idEvent) ?? espnStableTeamId(event.idEvent, homeName + awayName),
        date: dateTime,
        status: {
          short: String(event.strStatus ?? "NS").toUpperCase(),
          long: String(event.strStatus ?? "Not Started"),
          elapsed: asNumber(event.intProgress ?? event.intElapsed),
        },
        venue: { name: String(event.strVenue ?? ""), city: String(event.strCity ?? "") },
        referee: null,
        timezone: "UTC",
        timestamp: null,
        periods: { first: null, second: null },
        round: String(event.intRound ?? ""),
      },
      league: {
        id: 425,
        name: "Syrian Premier League",
        country: "Syria",
        logo: String(event.strLeagueBadge ?? "https://r2.thesportsdb.com/images/media/league/badge/dpdlw31791694582.png"),
        flag: "",
        season: Number(String(event.strSeason ?? "2026").slice(0, 4)),
        round: String(event.intRound ?? ""),
      },
      teams: {
        home: {
          id: asNumber(event.idHomeTeam) ?? espnStableTeamId(event.idHomeTeam, homeName),
          name: homeName,
          logo: String(event.strHomeTeamBadge ?? ""),
          winner: false,
        },
        away: {
          id: asNumber(event.idAwayTeam) ?? espnStableTeamId(event.idAwayTeam, awayName),
          name: awayName,
          logo: String(event.strAwayTeamBadge ?? ""),
          winner: false,
        },
      },
      goals: { home: asNumber(event.intHomeScore), away: asNumber(event.intAwayScore) },
    };
  });
}


async function fetchTheSportsDbLiveFixtures(): Promise<Record<string, unknown>[]> {
  const response = await fetch("https://www.thesportsdb.com/api/v1/json/123/livescore.php?s=Soccer", {
    headers: { "Accept": "application/json", "User-Agent": "ROYAL-Launcher/1.0" },
    signal: AbortSignal.timeout(10000),
  });
  if (!response.ok) return [];
  const body = await response.json() as Record<string, unknown>;
  const events = Array.isArray(body.livescore)
    ? (body.livescore as Record<string, unknown>[]).filter((event) => String(event.idLeague ?? "") === "5256")
    : [];
  return events.map((event) => {
    const status = String(event.strStatus ?? "NS").toUpperCase();
    const timestamp = String(event.strTimestamp ?? "");
    const dateTime = timestamp
      ? (/[zZ]|[+-]\d{2}:?\d{2}$/.test(timestamp) ? timestamp : timestamp + "Z")
      : String(event.dateEvent ?? "") + "T" + String(event.strEventTime ?? "00:00:00") + "Z";
    const homeName = String(event.strHomeTeam ?? "—");
    const awayName = String(event.strAwayTeam ?? "—");
    const leagueId = String(event.idLeague ?? "");
    const isNotStarted = status === "NS" || status === "TBD" || status === "PST" || status === "CANC";
    const progress = String(event.strProgress ?? "");
    const elapsed = asNumber(progress.match(/\d{1,3}/)?.[0]);
    return {
      fixture: {
        id: asNumber(event.idEvent) ?? espnStableTeamId(event.idEvent, homeName + awayName),
        date: dateTime,
        status: { short: status, long: status, elapsed },
        venue: { name: "", city: "" },
        referee: null,
        timezone: "UTC",
        timestamp: null,
        periods: { first: null, second: null },
        round: "",
      },
      league: {
        id: leagueId === "5256" ? 425 : asNumber(leagueId) ?? 0,
        name: String(event.strLeague ?? "Football"),
        country: String(event.strCountry ?? (leagueId === "5256" ? "Syria" : "")),
        logo: leagueId === "5256"
          ? "https://r2.thesportsdb.com/images/media/league/badge/dpdlw31791694582.png"
          : "",
        flag: "",
        season: 0,
        round: "",
      },
      teams: {
        home: {
          id: asNumber(event.idHomeTeam) ?? espnStableTeamId(event.idHomeTeam, homeName),
          name: homeName,
          logo: String(event.strHomeTeamBadge ?? ""),
          winner: false,
        },
        away: {
          id: asNumber(event.idAwayTeam) ?? espnStableTeamId(event.idAwayTeam, awayName),
          name: awayName,
          logo: String(event.strAwayTeamBadge ?? ""),
          winner: false,
        },
      },
      goals: {
        home: isNotStarted ? null : asNumber(event.intHomeScore),
        away: isNotStarted ? null : asNumber(event.intAwayScore),
      },
    };
  });
}

async function fetchEspnFixtures(
  params: URLSearchParams,
  view: string,
): Promise<Record<string, unknown>> {
  let timezone = params.get("timezone") || "UTC";
  const today = (() => {
    try {
      return new Intl.DateTimeFormat("en-CA", {
        timeZone: timezone, year: "numeric", month: "2-digit", day: "2-digit",
      }).format(new Date());
    } catch {
      timezone = "UTC";
      return new Intl.DateTimeFormat("en-CA", {
        timeZone: "UTC", year: "numeric", month: "2-digit", day: "2-digit",
      }).format(new Date());
    }
  })();
  const from = params.get("date") ?? params.get("from") ?? today;
  const to = params.get("date") ?? params.get("to") ?? from;
  const start = Date.parse(from + "T00:00:00Z");
  const end = Date.parse(to + "T00:00:00Z");
  if (!Number.isFinite(start) || !Number.isFinite(end) || end < start) throw new Error("fixture_date_range_invalid");
  const dates: string[] = [];
  for (let stamp = start; stamp <= end; stamp += 24 * 60 * 60 * 1000) {
    dates.push(new Date(stamp).toISOString().slice(0, 10));
  }
  if (dates.length > 8) throw new Error("fixture_date_range_too_large");

  const jobs = dates.flatMap((date) => ESPN_FIXTURE_LEAGUES.map((league) => ({ date, league })));
  const fixtures: Record<string, unknown>[] = [];
  let successfulScoreboards = 0;
  let cursor = 0;
  const workers = Array.from({ length: 8 }, async () => {
    while (cursor < jobs.length) {
      const job = jobs[cursor++];
      try {
        const url = new URL(`https://site.api.espn.com/apis/site/v2/sports/soccer/${job.league.slug}/scoreboard`);
        url.searchParams.set("dates", job.date.replace(/-/g, ""));
        const response = await fetch(url, {
          headers: { "Accept": "application/json", "User-Agent": "Mozilla/5.0 (compatible; ROYALPlusSports/1.0)" },
          signal: AbortSignal.timeout(12000),
        });
        if (!response.ok) continue;
        const body = await response.json() as Record<string, unknown>;
        successfulScoreboards++;
        const league = (Array.isArray(body.leagues) ? body.leagues[0] : null) as Record<string, unknown> | null;
        const events = Array.isArray(body.events) ? body.events as Record<string, unknown>[] : [];
        if (!league) continue;
        for (const event of events) {
          const fixture = espnFixtureToApiFootball(event, league, job.league.country);
          if (fixture) fixtures.push(fixture);
        }
      } catch {
        // One unavailable ESPN competition must not blank the other competitions.
      }
    }
  });
  await Promise.all(workers);
  if (successfulScoreboards === 0) throw new Error("fixtures_provider_unavailable");

  // Include Syrian league fixtures for every requested day, not only single-date
  // requests. Upcoming and finished screens use from/to ranges, so guarding this
  // provider behind params.has("date") silently omitted Syria from both tabs.
  const syrianByDate = await Promise.all(
    dates.map((date) => fetchTheSportsDbSyriaFixtures(date).catch(() => [])),
  );
  fixtures.push(...syrianByDate.flat());
  const existingSyriaPairs = new Set(
    fixtures.map((fixture) => {
      const league = fixture.league as Record<string, unknown>;
      if (Number(league.id) !== 425) return "";
      const teams = fixture.teams as Record<string, unknown>;
      const home = teams.home as Record<string, unknown>;
      const away = teams.away as Record<string, unknown>;
      const date = new Date(String((fixture.fixture as Record<string, unknown>).date ?? "")).toISOString().slice(0, 10);
      return date + "|" + canonicalSyrianTeamName(String(home.name ?? "")) +
        "|" + canonicalSyrianTeamName(String(away.name ?? ""));
    }).filter(Boolean),
  );
  const darbahFixtures = await fetchDarbahSyriaFixtures().catch(() => []);
  for (const fixture of darbahFixtures) {
    const league = fixture.league as Record<string, unknown>;
    const teams = fixture.teams as Record<string, unknown>;
    const home = teams.home as Record<string, unknown>;
    const away = teams.away as Record<string, unknown>;
    const date = new Date(String((fixture.fixture as Record<string, unknown>).date ?? "")).toISOString().slice(0, 10);
    const key = date + "|" + canonicalSyrianTeamName(String(home.name ?? "")) +
      "|" + canonicalSyrianTeamName(String(away.name ?? ""));
    if (Number(league.id) === 425 && key && !existingSyriaPairs.has(key)) {
      fixtures.push(fixture);
      existingSyriaPairs.add(key);
    }
  }
  if (dates.includes(today)) {
    fixtures.push(...await fetchTheSportsDbLiveFixtures().catch(() => []));
  }

  const formatter = new Intl.DateTimeFormat("en-CA", {
    timeZone: timezone, year: "numeric", month: "2-digit", day: "2-digit",
  });
  const filtered = fixtures.filter((fixture) => {
    const rawFixture = fixture.fixture as Record<string, unknown>;
    const timestamp = Date.parse(String(rawFixture.date ?? ""));
    if (!Number.isFinite(timestamp)) return false;
    const localDate = formatter.format(new Date(timestamp));
    return localDate >= from && localDate <= to;
  });
  const unique = new Map<string, Record<string, unknown>>();
  for (const fixture of filtered) {
    const rawFixture = fixture.fixture as Record<string, unknown>;
    unique.set(String(rawFixture.id), fixture);
  }
  const response = [...unique.values()].sort((left, right) => {
    const leftDate = Date.parse(String((left.fixture as Record<string, unknown>).date ?? ""));
    const rightDate = Date.parse(String((right.fixture as Record<string, unknown>).date ?? ""));
    return leftDate - rightDate;
  });
  if (response.length === 0) {
    throw new Error("fixtures_no_matches_from_providers");
  }
  return {
    get: "fixtures",
    parameters: { date: params.get("date"), from, to, timezone, view },
    results: response.length,
    response,
    source: "ESPN+TheSportsDB",
  };
}

function cacheTtlSeconds(
  resource: SportsResource,
  params: URLSearchParams,
  view: string,
): number {
  if (resource === "fifa_rankings") return 24 * 60 * 60;
  if (resource === "standings") return params.get("league") === "425" ? 10 * 60 : 20 * 60;
  // Keep the shared free-source request budget bounded while preserving fresh live scores.
  if (view === "live" || params.get("live") === "all" || params.has("date")) return 5 * 60;
  if (view === "upcoming" || params.has("next")) return 3 * 60 * 60;
  if (view === "finished" || params.has("last")) return 6 * 60 * 60;
  if (params.has("from") || params.has("to")) return 3 * 60 * 60;
  return 10 * 60;
}

function localizedName(value: unknown): string {
  if (typeof value === "string") return value;
  if (Array.isArray(value)) {
    const first = value.find((entry) => entry && typeof entry === "object") as Record<string, unknown> | undefined;
    if (first) return String(first.Description ?? first.description ?? first.Name ?? "");
  }
  if (value && typeof value === "object") {
    const item = value as Record<string, unknown>;
    return String(item.Description ?? item.description ?? item.Name ?? item.name ?? "");
  }
  return "";
}

function asNumber(value: unknown): number | null {
  if (value === null || value === undefined || value === "") return null;
  const parsed = typeof value === "number" ? value : Number(value);
  return Number.isFinite(parsed) ? parsed : null;
}

async function fetchFifaRanking(gender: string): Promise<Record<string, unknown>> {
  const base = "https://api.fifa.com/api/v3";
  const headers = {
    "Accept": "application/json",
    "Accept-Language": "en",
    "Origin": "https://www.fifa.com",
    "Referer": "https://www.fifa.com/",
    "User-Agent": "Mozilla/5.0 (compatible; ROYALPlusSports/1.0)",
  };
  const scheduleUrl = new URL(`${base}/rankingschedules/all`);
  scheduleUrl.searchParams.set("type", "0");
  scheduleUrl.searchParams.set("gender", gender);
  scheduleUrl.searchParams.set("language", "en");
  scheduleUrl.searchParams.set("idClient", "64e9afa8-c5c0-413d-882b-bc9e6a81e264");

  const scheduleResponse = await fetch(scheduleUrl, {
    headers,
    signal: AbortSignal.timeout(12000),
  });
  if (!scheduleResponse.ok) throw new Error("fifa_schedule_unavailable");
  const scheduleBody = await scheduleResponse.json() as Record<string, unknown>;
  const schedules = Array.isArray(scheduleBody.Results)
    ? scheduleBody.Results as Record<string, unknown>[]
    : Array.isArray(scheduleBody.results)
    ? scheduleBody.results as Record<string, unknown>[]
    : [];
  if (schedules.length === 0) throw new Error("fifa_schedule_empty");

  const now = Date.now();
  const dated = schedules.map((entry) => ({
    entry,
    date: Date.parse(String(entry.OfficialDate ?? entry.RankingDate ?? entry.PubDate ?? entry.PublicationDate ?? "")),
  })).filter((item) => Number.isFinite(item.date));
  const eligible = dated.filter((item) => item.date <= now + 24 * 60 * 60 * 1000);
  const selected = (eligible.length ? eligible : dated)
    .sort((a, b) => b.date - a.date)[0]?.entry;
  const scheduleId = selected?.IdRankingSchedule ?? selected?.idRankingSchedule ??
    selected?.RankingScheduleId ?? selected?.Id ?? selected?.id;
  if (scheduleId === undefined || scheduleId === null || String(scheduleId).trim() === "") {
    throw new Error("fifa_schedule_id_missing");
  }

  const rankingUrl = new URL(`${base}/rankingsbyschedule`);
  rankingUrl.searchParams.set("rankingScheduleId", String(scheduleId));
  rankingUrl.searchParams.set("language", "en");
  const rankingResponse = await fetch(rankingUrl, {
    headers,
    signal: AbortSignal.timeout(15000),
  });
  if (!rankingResponse.ok) throw new Error("fifa_ranking_unavailable");
  const rankingBody = await rankingResponse.json() as Record<string, unknown>;
  const resultRows = Array.isArray(rankingBody.Results)
    ? rankingBody.Results as Record<string, unknown>[]
    : Array.isArray(rankingBody.results)
    ? rankingBody.results as Record<string, unknown>[]
    : [];
  if (resultRows.length === 0) throw new Error("fifa_ranking_empty");

  const response = resultRows.map((row) => {
    const previousRank = asNumber(row.PrevRank ?? row.PreviousRank ?? row.previousRank);
    const movementValue = asNumber(row.RankingMovement ?? row.Movement ?? row.movement);
    const rank = asNumber(row.Rank ?? row.rank) ?? 0;
    const points = asNumber(row.DecimalTotalPoints ?? row.TotalPoints ?? row.Points ?? row.points) ?? 0;
    const country = localizedName(row.TeamName ?? row.CountryName ?? row.Country ?? row.Name);
    const code = String(row.IdCountry ?? row.CountryCode ?? row.Code ?? "").toUpperCase();
    // FIFA IdCountry is the official three-letter country code (ISO-style alpha-3).
    // Build the documented FIFA flag-image URL from that validated code.
    const countryCode = /^[A-Z]{3}$/.test(code) ? code : "";
    const flag = countryCode
      ? `https://api.fifa.com/api/v3/picture/flags-sq-2/${countryCode}`
      : "";
    const movement = movementValue ?? (previousRank !== null ? previousRank - rank : null);
    return {
      rank,
      country,
      code: countryCode,
      points,
      previousRank,
      movement,
      flag,
    };
  }).filter((row) => row.rank >= 1 && row.rank <= 100 && row.country.length > 0)
    .sort((a, b) => a.rank - b.rank)
    .slice(0, 100);

  if (response.length === 0) throw new Error("fifa_ranking_rows_invalid");
  return {
    response,
    rankingDate: String(selected?.OfficialDate ?? selected?.RankingDate ?? selected?.PubDate ?? ""),
    gender,
  };
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "GET") return json({ error: "method_not_allowed" }, 405);

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!supabaseUrl || !serviceRoleKey) {
    return json({ error: "server_configuration_incomplete" }, 503);
  }

  const authHeader = req.headers.get("Authorization") ?? "";
  const token = authHeader.startsWith("Bearer ") ? authHeader.slice(7) : "";
  if (!token) return json({ error: "authentication_required" }, 401);

  const admin = createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: authData, error: authError } = await admin.auth.getUser(token);
  if (authError || !authData.user) return json({ error: "invalid_session" }, 401);

  const incoming = new URL(req.url);
  const resourceValue = incoming.searchParams.get("resource") ?? "fixtures";
  if (!["fixtures", "standings", "fifa_rankings"].includes(resourceValue)) {
    return json({ error: "unsupported_resource" }, 400);
  }
  const resource = resourceValue as SportsResource;

  // "view" controls cache policy only; it is never forwarded to upstream scoreboards.
  const view = incoming.searchParams.get("view") ?? "";
  if (resource === "fixtures" && !["", "live", "upcoming", "finished"].includes(view)) {
    return json({ error: "unsupported_fixture_view" }, 400);
  }
  if (resource !== "fixtures" && view !== "") {
    return json({ error: "view_not_supported_for_resource" }, 400);
  }

  const allowedByResource: Record<SportsResource, Set<string>> = {
    fixtures: new Set([
      "date", "league", "season", "team", "id", "live", "last", "next",
      "from", "to", "round", "status", "timezone", "venue",
    ]),
    standings: new Set(["league", "season"]),
    fifa_rankings: new Set(["gender"]),
  };
  const params = new URLSearchParams();
  for (const [key, value] of incoming.searchParams.entries()) {
    if (key === "resource" || key === "view") continue;
    if (!allowedByResource[resource].has(key) || value.length > 100) {
      return json({ error: "unsupported_query_parameter", parameter: key }, 400);
    }
    params.append(key, value);
  }

  if (resource === "standings") {
    const league = params.get("league") ?? "";
    const season = params.get("season") ?? "";
    if (!/^\d{1,6}$/.test(league) || !/^\d{4}$/.test(season)) {
      return json({ error: "standings_require_league_and_season" }, 400);
    }
  } else if (resource === "fixtures" && (view === "upcoming" || view === "finished" || params.has("from") || params.has("to"))) {
    const from = params.get("from") ?? "";
    const to = params.get("to") ?? "";
    const fromTime = Date.parse(`${from}T00:00:00Z`);
    const toTime = Date.parse(`${to}T00:00:00Z`);
    const utcToday = Date.parse(`${new Date().toISOString().slice(0, 10)}T00:00:00Z`);
    const dayMs = 24 * 60 * 60 * 1000;
    const maxWindowMs = 7 * dayMs;
    const oldestAllowed = utcToday - (view === "upcoming" ? 1 : 8) * dayMs;
    const newestAllowed = utcToday + (view === "finished" ? 1 : 8) * dayMs;
    if (
      !/^\d{4}-\d{2}-\d{2}$/.test(from) ||
      !/^\d{4}-\d{2}-\d{2}$/.test(to) ||
      !Number.isFinite(fromTime) ||
      !Number.isFinite(toTime) ||
      new Date(fromTime).toISOString().slice(0, 10) !== from ||
      new Date(toTime).toISOString().slice(0, 10) !== to ||
      toTime < fromTime ||
      toTime - fromTime > maxWindowMs ||
      fromTime < oldestAllowed ||
      toTime > newestAllowed
    ) {
      return json({ error: "fixture_view_requires_current_seven_day_window" }, 400);
    }  } else if (resource === "fixtures" && view === "live" && params.get("live") !== "all" && !params.has("date")) {
    return json({ error: "live_view_requires_all_live_fixtures_or_today_date" }, 400);
  } else if (resource === "fifa_rankings") {
    const gender = params.get("gender") ?? "1";
    if (gender !== "1" && gender !== "2") {
      return json({ error: "unsupported_fifa_gender" }, 400);
    }
    params.set("gender", gender);
  } else if ([...params.keys()].length === 0) {
    return json({ error: "fixture_filter_required" }, 400);
  }

  const canonicalQuery = [...params.entries()]
    .sort(([keyA, valueA], [keyB, valueB]) =>
      keyA.localeCompare(keyB) || valueA.localeCompare(valueB)
    )
    .map(([key, value]) => `${encodeURIComponent(key)}=${encodeURIComponent(value)}`)
    .join("&");
  const cacheKey = resource === "standings"
    ? `standings:provider-v9:${canonicalQuery}`
    : resource === "fixtures"
    ? `fixtures:espn-v3:${view || "default"}:${canonicalQuery}`
    : `${resource}:${view || "default"}:${canonicalQuery}`;
  if (cacheKey.length > 512) {
    return json({ error: "query_too_large" }, 400);
  }
  const ttlSeconds = cacheTtlSeconds(resource, params, view);
  const now = new Date();

  const { data: cached, error: cacheReadError } = await admin
    .from("royalplus_sports_response_cache")
    .select("payload,cached_at,expires_at")
    .eq("cache_key", cacheKey)
    .maybeSingle();

  if (cacheReadError) {
    return json({ error: "sports_cache_unavailable" }, 503);
  }

  const cachedSyrianStandingsValid = resource !== "standings" || params.get("league") !== "425" || (() => {
    try { validateSyrianStandings(cached?.payload as Record<string, unknown>, params.get("season") ?? "", "cached"); return true; }
    catch { return false; }
  })();
  const isFreshCache = cached && Date.parse(cached.expires_at) > now.getTime() && cachedSyrianStandingsValid;
  if (isFreshCache) {
    return json({
      data: cached.payload,
      cache: { hit: true, stale: false, cached_at: cached.cached_at },
      quota: resource === "standings"
        ? { source: params.get("league") === "425" ? "SofaScore/ScoreMondo/OrcaScore/Rotascore/AFC" : "ESPN", cache_hit: true }
        : resource === "fifa_rankings"
        ? { source: "FIFA", cache_hit: true }
        : { limit: 1000, cache_hit: true },
    });
  }

  let budget: Record<string, unknown> | null = null;
  if (resource === "fixtures") {
    const { data, error: budgetError } = await admin.rpc("consume_royalplus_sports_request");
    if (budgetError || !data) {
      return json({ error: "request_budget_unavailable" }, 503);
    }
    budget = data as Record<string, unknown>;
    if (budget.allowed !== true) {
      const staleIsUsable = cached &&
        Date.parse(cached.cached_at) > now.getTime() - 24 * 60 * 60 * 1000;

      if (staleIsUsable) {
        return json({
          data: cached.payload,
          cache: { hit: true, stale: true, cached_at: cached.cached_at },
          quota: {
            limit: 1000,
            rolling_24h_remaining: budget.rolling_24h_remaining,
            utc_day_remaining: budget.utc_day_remaining,
            minute_remaining: budget.minute_remaining,
            exhausted: true,
          },
        });
      }

      return json({
        error: "daily_or_rate_limit_reached",
        limit: budget.limit,
        rolling_24h_remaining: budget.rolling_24h_remaining,
        utc_day_remaining: budget.utc_day_remaining,
        minute_remaining: budget.minute_remaining,
        resets_at_utc: budget.resets_at_utc,
      }, 429, { "Retry-After": "60" });
    }
  }

  try {
    let payload: unknown;
    if (resource === "fifa_rankings") {
      payload = await fetchFifaRanking(params.get("gender") ?? "1");
    } else if (resource === "standings") {
      const leagueId = params.get("league") ?? "";
      const season = params.get("season") ?? "";
      if (ESPN_STANDINGS_LEAGUES[leagueId]) {
        payload = await fetchEspnStandings(leagueId, season);
      } else if (leagueId === "425") {
        // Prefer SofaScore's structured standings API. The AFC page parser remains
        // an independent fallback if the JSON provider is temporarily unavailable.
        let sofaScoreError = "not_run";
        let scoreMondoError = "not_run";
        let orcaScoreError = "not_run";
        let rotascoreError = "not_run";
        try {
          payload = validateSyrianStandings(await fetchSofaScoreStandings(leagueId, season), season, "SofaScore");
        } catch (error) {
          sofaScoreError = error instanceof Error ? error.message : String(error);
          try {
            payload = validateSyrianStandings(await fetchScoreMondoSyriaStandings(season), season, "ScoreMondo");
          } catch (error) {
            scoreMondoError = error instanceof Error ? error.message : String(error);
            try {
              payload = validateSyrianStandings(await fetchOrcaScoreSyriaStandings(season), season, "OrcaScore");
            } catch (error) {
              orcaScoreError = error instanceof Error ? error.message : String(error);
              try {
                payload = validateSyrianStandings(await fetchRotascoreSyriaStandings(season), season, "Rotascore");
              } catch (error) {
                rotascoreError = error instanceof Error ? error.message : String(error);
                try {
                  payload = validateSyrianStandings(await fetchAfcSyriaStandings(season), season, "AFC");
                } catch (afcError) {
                  const afcErrorMessage = afcError instanceof Error ? afcError.message : String(afcError);
                  console.error("[royalplus-sports] Syrian standings providers failed", JSON.stringify({
                    league: leagueId, season, sofaScore: sofaScoreError, scoreMondo: scoreMondoError,
                    orcaScore: orcaScoreError, rotascore: rotascoreError, afc: afcErrorMessage,
                  }));
                  throw new Error("standings_all_providers_failed");
                }
              }
            }
          }
        }
      } else {
        payload = await fetchSofaScoreStandings(leagueId, season);
      }
    } else {
      // ESPN provides free public scoreboards; TheSportsDB adds the Syrian league.
      payload = await fetchEspnFixtures(params, view);
    }

    const cachedAt = new Date().toISOString();
    const expiresAt = new Date(now.getTime() + ttlSeconds * 1000).toISOString();
    const { error: cacheWriteError } = await admin
      .from("royalplus_sports_response_cache")
      .upsert({
        cache_key: cacheKey,
        payload,
        cached_at: cachedAt,
        expires_at: expiresAt,
      }, { onConflict: "cache_key" });

    return json({
      data: payload,
      cache: { hit: false, stale: false, cached_at: cachedAt, ttl_seconds: ttlSeconds },
      cache_warning: cacheWriteError ? "cache_write_failed" : undefined,
      quota: resource === "fifa_rankings"
        ? { source: "FIFA", cache_ttl_seconds: ttlSeconds }
        : resource === "standings"
        ? { source: params.get("league") === "425" ? "SofaScore/ScoreMondo/AFC" : "ESPN", cache_ttl_seconds: ttlSeconds }
        : {
          source: "ESPN+TheSportsDB",
          limit: 1000,
          rolling_24h_remaining: budget?.rolling_24h_remaining,
          utc_day_remaining: budget?.utc_day_remaining,
          minute_remaining: budget?.minute_remaining,
        },
    });
  } catch (error) {
    const errorCode = error instanceof Error ? error.message : "upstream_unavailable";
    console.error("[royalplus-sports] request failed", JSON.stringify({
      resource,
      league: params.get("league") ?? "",
      season: params.get("season") ?? "",
      error: errorCode,
    }));
    if (resource === "fifa_rankings") {
      return json({ error: errorCode.startsWith("fifa_") ? errorCode : "fifa_ranking_unavailable" }, 502);
    }
    if (resource === "standings") {
      const allowedError = errorCode.startsWith("standings_") ? errorCode : "standings_provider_unavailable";
      return json({ error: allowedError }, 502);
    }
    return json({ error: "football_provider_unreachable" }, 502);
  }
});
