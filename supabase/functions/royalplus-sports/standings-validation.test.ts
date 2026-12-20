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
    goalsDiff: 1,
    points,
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

function mustReject(action: () => unknown, message: string): void {
  let rejected = false;
  try { action(); } catch { rejected = true; }
  if (!rejected) throw new Error(message);
}

Deno.test("season resolver accepts supported season labels", () => {
  for (const label of ["2026", "26/27", "2026/27", "2026/2027"]) {
    if (seasonStartYear(label) !== 2026) throw new Error("season label not resolved: " + label);
  }
});

Deno.test("season must belong to the competition page heading, not an archive selector", () => {
  assertSeasonMatchesHtml("<title>Syrian Premier League 2026/27 Standings</title><h1>Syrian Premier League</h1>", "2026", "test");
  mustReject(
    () => assertSeasonMatchesHtml("<title>Syrian Premier League 2025/26 Standings</title><h1>Syrian Premier League</h1><select><option>2026/27</option></select>", "2026", "test"),
    "old season HTML was accepted",
  );
  mustReject(
    () => assertSeasonMatchesHtml("<title>Syrian Premier League Standings</title><h1>Syrian Premier League</h1><select><option>2026/27</option></select>", "2026", "test"),
    "season selector alone must not validate the displayed table",
  );
  mustReject(
    () => assertSeasonMatchesHtml("<title>Syrian Premier League 2025/26 Standings</title>", "2026", "test"),
    "wrong season heading must be rejected",
  );
});

Deno.test("valid 14-team table with complete consistent statistics is accepted", () => {
  validateSyrianStandings(validTable(), "2026", "test");
});

Deno.test("empty and unplayed standings are rejected", () => {
  const empty = validTable();
  ((empty.response as Record<string, unknown>[])[0].league as Record<string, unknown>).standings = [];
  mustReject(() => validateSyrianStandings(empty, "2026", "test"), "empty table was accepted");
  mustReject(() => validateSyrianStandings(validTable({ played: 0, points: 0 }), "2026", "test"), "unplayed stale table was accepted");
});

Deno.test("wrong season is rejected", () => {
  mustReject(() => validateSyrianStandings(validTable({ season: 2025 }), "2026", "test"), "wrong season was accepted");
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
    goalsDiff: 1,
    points,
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

function mustReject(action: () => unknown, message: string): void {
  let rejected = false;
  try { action(); } catch { rejected = true; }
  if (!rejected) throw new Error(message);
}

Deno.test("season resolver accepts supported season labels", () => {
  for (const label of ["2026", "26/27", "2026/27", "2026/2027"]) {
    if (seasonStartYear(label) !== 2026) throw new Error("season label not resolved: " + label);
  }
});

Deno.test("season must belong to the competition page heading, not an archive selector", () => {
  assertSeasonMatchesHtml("<title>Syrian Premier League 2026/27 Standings</title><h1>Syrian Premier League</h1>", "2026", "test");
  mustReject(
    () => assertSeasonMatchesHtml("<title>Syrian Premier League 2025/26 Standings</title><h1>Syrian Premier League</h1><select><option>2026/27</option></select>", "2026", "test"),
    "old season HTML was accepted",
  );
  mustReject(
    () => assertSeasonMatchesHtml("<title>Syrian Premier League Standings</title><h1>Syrian Premier League</h1><select><option>2026/27</option></select>", "2026", "test"),
    "season selector alone must not validate the displayed table",
  );
  mustReject(
    () => assertSeasonMatchesHtml("<title>Syrian Premier League 2025/26 Standings</title>", "2026", "test"),
    "wrong season heading must be rejected",
  );
});

Deno.test("valid 14-team table with complete consistent statistics is accepted", () => {
  validateSyrianStandings(validTable(), "2026", "test");
});

Deno.test("empty and unplayed standings are rejected", () => {
  const empty = validTable();
  ((empty.response as Record<string, unknown>[])[0].league as Record<string, unknown>).standings = [];
  mustReject(() => validateSyrianStandings(empty, "2026", "test"), "empty table was accepted");
  mustReject(() => validateSyrianStandings(validTable({ played: 0, points: 0 }), "2026", "test"), "unplayed stale table was accepted");
});

Deno.test("wrong season is rejected", () => {
  mustReject(() => validateSyrianStandings(validTable({ season: 2025 }), "2026", "test"), "wrong season was accepted");
  for (const duplicate of ["rank", "team"]) {
    const payload = validTable();
    const league = (payload.response as Record<string, unknown>[])[0].league as Record<string, unknown>;
    const rows = (league.standings as Record<string, unknown>[][])[0];
    if (duplicate === "rank") rows[1].rank = rows[0].rank;
    else (rows[1].team as Record<string, unknown>).name = (rows[0].team as Record<string, unknown>).name;
    mustReject(() => validateSyrianStandings(payload, "2026", "test"), "duplicate " + duplicate + " was accepted");
  }
});

Deno.test("duplicate team names and ranks are rejected", () => {
});

Deno.test("missing and negative fallback statistics are rejected", () => {
  for (const corrupt of ["missing-win", "negative-draw", "missing-goals", "inconsistent-played", "inconsistent-goal-difference"]) {
    const payload = validTable();
    const league = (payload.response as Record<string, unknown>[])[0].league as Record<string, unknown>;
    const row = (league.standings as Record<string, unknown>[][])[0][0];
    const all = row.all as Record<string, unknown>;
    if (corrupt === "missing-win") delete all.win;
    if (corrupt === "negative-draw") all.draw = -1;
    if (corrupt === "missing-goals") all.goals = { for: null, against: 1 };
    if (corrupt === "inconsistent-played") all.played = 9;
    if (corrupt === "inconsistent-goal-difference") row.goalsDiff = -4;
    mustReject(() => validateSyrianStandings(payload, "2026", "test"), corrupt + " was accepted");
  }
});
