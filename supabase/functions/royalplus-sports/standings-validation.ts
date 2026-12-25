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

/**
 * Validate the season attached to the page's identity metadata/headings only.
 * Searching the complete HTML is unsafe: season selectors commonly contain
 * archived seasons even while the displayed standings belong to another year.
 */
export function assertSeasonMatchesHtml(html: string, season: string, provider: string): void {
  const requested = Number(season);
  if (!Number.isInteger(requested) || requested < 2000 || requested > 2100) {
    throw new Error(provider + "_season_invalid_" + season);
  }
  const withoutNoise = html
    .replace(/<!--[\s\S]*?-->/g, " ")
    .replace(/<(script|style|noscript)\b[^>]*>[\s\S]*?<\/\1>/gi, " ");
  const headings = [
    ...withoutNoise.matchAll(/<(title|h1|h2|h3)\b[^>]*>([\s\S]*?)<\/\1>/gi),
  ].map((match) => match[2]
    .replace(/<[^>]+>/g, " ")
    .replace(/&(?:nbsp|#160);/gi, " ")
    .replace(/&amp;/gi, "&")
    .replace(/\s+/g, " ")
    .trim());
  const competitionHeadings = headings.filter((heading) => /syrian|syria/i.test(heading));
  const hasRequestedSeason = competitionHeadings.some((heading) =>
    [...heading.matchAll(/(?:20\d{2}|\d{2})\s*[-/–]\s*(?:20)?\d{2}/g)]
      .some((match) => seasonStartYear(match[0]) === requested)
  );
  if (!hasRequestedSeason) {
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
    const wins = asNumber(all.win);
    const draws = asNumber(all.draw);
    const losses = asNumber(all.lose);
    const goals = all.goals && typeof all.goals === "object"
      ? all.goals as Record<string, unknown>
      : {};
    const goalsFor = asNumber(goals.for);
    const goalsAgainst = asNumber(goals.against);
    const goalsDiff = asNumber(row.goalsDiff);
    const points = asNumber(row.points);

    if (
      rank === null || !Number.isInteger(rank) || rank < 1 || rank > 14 || !name ||
      played === null || !Number.isInteger(played) ||
      wins === null || !Number.isInteger(wins) ||
      draws === null || !Number.isInteger(draws) ||
      losses === null || !Number.isInteger(losses) ||
      goalsFor === null || !Number.isInteger(goalsFor) ||
      goalsAgainst === null || !Number.isInteger(goalsAgainst) ||
      goalsDiff === null || !Number.isInteger(goalsDiff) ||
      points === null || !Number.isInteger(points) ||
      played < 0 || wins < 0 || draws < 0 || losses < 0 ||
      goalsFor < 0 || goalsAgainst < 0 || points < 0 ||
      played !== wins + draws + losses ||
      goalsDiff !== goalsFor - goalsAgainst
    ) {
      throw new Error(provider + "_row_stats_incomplete_or_inconsistent");
    }
    if (ranks.has(rank) || teams.has(name)) {
      throw new Error(provider + "_duplicate_row");
    }
    ranks.add(rank);
    teams.add(name);
    playedTotal += played;
    pointsTotal += points;
  }
  if (ranks.size !== 14 || [...ranks].some((rank) => rank < 1 || rank > 14) ||
      playedTotal === 0 || pointsTotal === 0) {
    throw new Error(provider + "_stale_or_empty_table");
  }
  return payload;
}
