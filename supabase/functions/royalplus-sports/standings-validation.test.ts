import {
  assertSeasonMatchesHtml,
  seasonStartYear,
  validateSyrianStandings,
} from "./standings-validation.ts";

function validTable(options: { season?: number; played?: number; points?: number } = {}): Record<string, unknown> {
  const season = options.season ?? 2026;
  const played = options.played ?? 2;
  const points = options.points ?? 3;
  const rows = Array.from({ length: 14 }, (_, index) => ({
    rank: index + 1,
    team: { id: index + 1, name: "Syrian Club " + (index + 1) },
    all: { played, win: 1, draw: 0, lose: 1, goals: { for: 2, against: 1 } },
    points: index === 0 ? points : 0,
  }));
  return {
    response: [{
      league: {
        id: 425,
        name: "Syrian Premier League",
        season,
        standings: [rows],
      },
    }],
    source: "test",
  };
}

Deno.test("season resolver accepts API-Football year and SofaScore season labels", () => {
  for (const label of ["2026", "26/27", "2026/27", "2026/2027"]) {
    if (seasonStartYear(label) !== 2026) throw new Error("season label not resolved: " + label);
  }
});

Deno.test("provider HTML must identify the requested season", () => {
  assertSeasonMatchesHtml("<h1>Syrian Premier League 2026/27</h1>", "2026", "test");
  let rejected = false;
  try {
    assertSeasonMatchesHtml("<h1>Syrian Premier League 2025/26</h1>", "2026", "test");
  } catch {
    rejected = true;
  }
  if (!rejected) throw new Error("old season HTML was accepted");
});

Deno.test("valid 14-team Syrian standings are accepted", () => {
  validateSyrianStandings(validTable(), "2026", "test");
});

Deno.test("empty standings are rejected", () => {
  const payload = validTable();
  const response = payload.response as Record<string, unknown>[];
  const league = response[0].league as Record<string, unknown>;
  league.standings = [];
  let rejected = false;
  try {
    validateSyrianStandings(payload, "2026", "test");
  } catch {
    rejected = true;
  }
  if (!rejected) throw new Error("empty table was accepted");
});

Deno.test("unplayed stale standings are rejected", () => {
  let rejected = false;
  try {
    validateSyrianStandings(validTable({ played: 0, points: 0 }), "2026", "test");
  } catch {
    rejected = true;
  }
  if (!rejected) throw new Error("unplayed stale table was accepted");
});

Deno.test("wrong season is rejected", () => {
  let rejected = false;
  try {
    validateSyrianStandings(validTable({ season: 2025 }), "2026", "test");
  } catch {
    rejected = true;
  }
  if (!rejected) throw new Error("wrong season was accepted");
});

Deno.test("duplicate team names and ranks are rejected", () => {
  for (const duplicate of ["rank", "team"]) {
    const payload = validTable();
    const response = payload.response as Record<string, unknown>[];
    const league = response[0].league as Record<string, unknown>;
    const groups = league.standings as Record<string, unknown>[][];
    const rows = groups[0];
    if (duplicate === "rank") rows[1].rank = rows[0].rank;
    else {
      const secondTeam = rows[1].team as Record<string, unknown>;
      const firstTeam = rows[0].team as Record<string, unknown>;
      secondTeam.name = firstTeam.name;
    }
    let rejected = false;
    try {
      validateSyrianStandings(payload, "2026", "test");
    } catch {
      rejected = true;
    }
    if (!rejected) throw new Error("duplicate " + duplicate + " was accepted");
  }
});
