function asNumber(value: unknown): number | null {
  if (value === null || value === undefined || value === "") return null;
  const parsed = typeof value === "number" ? value : Number(value);
  return Number.isFinite(parsed) ? parsed : null;
}

export function seasonStartYear(value: unknown): number | null {
  const label = String(value ?? "").trim();
  const fullYear = label.match(/(?:^|\D)(20\d{2})(?:\s*[-/]|$)/);
  if (fullYear) return Number(fullYear[1]);
  const shortSeason = label.match(/^([0-9]{2})\s*[-/]\s*(?:[0-9]{2}|20[0-9]{2})$/);
  if (shortSeason) return 2000 + Number(shortSeason[1]);
  return /^20\d{2}$/.test(label) ? Number(label) : null;
}

export function assertSeasonMatchesHtml(html: string, season: string, provider: string): void {
  const requested = Number(season);
  const labels = [...html.matchAll(/(?:20\d{2}|\d{2})\s*[-/–]\s*(?:20)?\d{2}/g)]
    .map((match) => seasonStartYear(match[0]))
    .filter((year): year is number => year !== null);
  if (!labels.includes(requested)) {
    throw new Error(provider + "_season_unverified_" + season);
  }
}

export function validateSyrianStandings(
  payload: Record<string, unknown>,
  season: string,
  provider: string,
): Record<string, unknown> {
  const response = Array.isArray(payload.response)
    ? payload.response as Record<string, unknown>[]
    : [];
  const league = response[0]?.league && typeof response[0].league === "object"
    ? response[0].league as Record<string, unknown>
    : {};
  if (Number(league.id) !== 425 || Number(league.season) !== Number(season)) {
    throw new Error(provider + "_season_mismatch");
  }
  const groups = Array.isArray(league.standings)
    ? league.standings as Record<string, unknown>[][]
    : [];
  const rows = groups.flat();
  if (rows.length !== 14) throw new Error(provider + "_rows_invalid_" + rows.length);
  const ranks = new Set<number>();
  const teams = new Set<string>();
  let playedTotal = 0;
  let pointsTotal = 0;
  for (const row of rows) {
    const rank = asNumber(row.rank);
    const team = row.team && typeof row.team === "object"
      ? row.team as Record<string, unknown>
      : {};
    const name = String(team.name ?? "").trim().toLowerCase();
    const all = row.all && typeof row.all === "object"
      ? row.all as Record<string, unknown>
      : {};
    const played = asNumber(all.played);
    const points = asNumber(row.points);
    if (
      rank === null || rank < 1 || rank > 14 || !name ||
      played === null || played < 0 || points === null || points < 0
    ) {
      throw new Error(provider + "_row_invalid");
    }
    if (ranks.has(rank) || teams.has(name)) {
      throw new Error(provider + "_duplicate_row");
    }
    ranks.add(rank);
    teams.add(name);
    playedTotal += played;
    pointsTotal += points;
  }
  if (playedTotal === 0 || pointsTotal === 0) {
    throw new Error(provider + "_stale_or_empty_table");
  }
  return payload;
}
