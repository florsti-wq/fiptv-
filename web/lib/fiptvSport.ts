// fIPTV: Sport – Port des Android-SportRepository (Fußball-Wettbewerbe, Statistik).
// Daten kommen von der öffentlichen ESPN-Schnittstelle über /api/fiptv/espn.

export type League = string;
export type LeagueGroup = "top" | "germany" | "europe" | "europe_more" | "cups" | "world" | "women" | "national" | "friendly"
  | "basketball" | "hockey" | "us_football" | "baseball" | "aussie";
export type LeagueInfo = {
  id: League; label: string; short: string; group: LeagueGroup; table: boolean; stats: boolean; national?: boolean;
  /** ESPN-Sportart (Standard „soccer“) */ sport?: string;
  /** Sportart im Sports-Hub (HubSportKey) */ hub?: string;
  /** standardmäßig im Sports-Hub */ on?: boolean;
};
export const LEAGUE_GROUPS: Array<{ id: LeagueGroup; label: string; soccer: boolean }> = [
  { id: "top", label: "Top-Ligen Europas", soccer: true },
  { id: "germany", label: "Deutschland", soccer: true },
  { id: "europe", label: "Europapokal", soccer: true },
  { id: "europe_more", label: "Weitere Ligen Europas", soccer: true },
  { id: "cups", label: "Pokale", soccer: true },
  { id: "world", label: "Amerika, Asien & Welt", soccer: true },
  { id: "women", label: "Frauen", soccer: true },
  { id: "national", label: "Nationalmannschaften", soccer: true },
  { id: "friendly", label: "Freundschaftsspiele", soccer: true },
  { id: "basketball", label: "Basketball", soccer: false },
  { id: "hockey", label: "Eishockey", soccer: false },
  { id: "us_football", label: "American Football", soccer: false },
  { id: "baseball", label: "Baseball", soccer: false },
  { id: "aussie", label: "Australian Football", soccer: false }
];
const L = (id: string, label: string, short: string, group: LeagueGroup, extra: Partial<LeagueInfo> = {}): LeagueInfo =>
  ({ id, label, short, group, table: true, stats: true, ...extra });
const off = { on: false };
export const LEAGUES: LeagueInfo[] = [
  L("ger.1", "Bundesliga", "BL", "top"), L("eng.1", "Premier League", "PL", "top"), L("esp.1", "LaLiga", "LL", "top"),
  L("ita.1", "Serie A", "SA", "top"), L("fra.1", "Ligue 1", "L1", "top"),
  L("ger.2", "2. Bundesliga", "BL2", "germany"), L("ger.dfb_pokal", "DFB-Pokal", "DFB", "germany", { table: false }),
  L("uefa.champions", "Champions League", "CL", "europe"), L("uefa.europa", "Europa League", "EL", "europe"),
  L("uefa.europa.conf", "Conference League", "ECL", "europe"), L("uefa.super_cup", "UEFA Super Cup", "SC", "europe", { table: false, stats: false }),
  L("aut.1", "Österreich – Bundesliga", "AUT", "europe_more"), L("sui.1", "Schweiz – Super League", "SUI", "europe_more"),
  L("ned.1", "Niederlande – Eredivisie", "NED", "europe_more"), L("por.1", "Portugal – Liga Portugal", "POR", "europe_more"),
  L("bel.1", "Belgien – Pro League", "BEL", "europe_more"), L("tur.1", "Türkei – Süper Lig", "TUR", "europe_more"),
  L("sco.1", "Schottland – Premiership", "SCO", "europe_more"), L("eng.2", "England – Championship", "EFL", "europe_more"),
  L("esp.2", "Spanien – LaLiga 2", "LL2", "europe_more", off), L("ita.2", "Italien – Serie B", "SB", "europe_more", off),
  L("fra.2", "Frankreich – Ligue 2", "L2", "europe_more", off), L("den.1", "Dänemark – Superliga", "DEN", "europe_more", off),
  L("nor.1", "Norwegen – Eliteserien", "NOR", "europe_more", off), L("swe.1", "Schweden – Allsvenskan", "SWE", "europe_more", off),
  L("gre.1", "Griechenland – Super League", "GRE", "europe_more", off),
  L("eng.fa", "FA Cup", "FA", "cups", { table: false }), L("eng.league_cup", "EFL Cup", "EFL", "cups", { table: false }),
  L("esp.copa_del_rey", "Copa del Rey", "CDR", "cups", { table: false }), L("ita.coppa_italia", "Coppa Italia", "CI", "cups", { table: false }),
  L("fra.coupe_de_france", "Coupe de France", "CDF", "cups", { table: false, on: false }),
  L("usa.1", "USA – MLS", "MLS", "world"), L("sau.1", "Saudi-Arabien – Pro League", "SPL", "world", off),
  L("bra.1", "Brasilien – Série A", "BRA", "world", off), L("arg.1", "Argentinien – Liga Profesional", "ARG", "world", off),
  L("mex.1", "Mexiko – Liga MX", "MEX", "world", off), L("conmebol.libertadores", "Copa Libertadores", "LIB", "world", off),
  L("fifa.cwc", "FIFA Klub-WM", "KWM", "world"),
  L("uefa.wchampions", "Champions League Frauen", "CLF", "women", off), L("eng.w.1", "England – Women's Super League", "WSL", "women", off),
  L("fifa.wwc", "Frauen-Weltmeisterschaft", "WWM", "women", { national: true }),
  L("fifa.world", "Weltmeisterschaft", "WM", "national", { national: true }), L("uefa.euro", "Europameisterschaft", "EM", "national", { national: true }),
  L("uefa.nations", "UEFA Nations League", "UNL", "national", { national: true }),
  L("fifa.worldq.uefa", "WM-Qualifikation Europa", "WMQ", "national", { national: true }),
  L("uefa.euroq", "EM-Qualifikation", "EMQ", "national", { national: true }),
  L("fifa.friendly", "Länderspiele (Freundschaft)", "LS", "friendly", { table: false, stats: false, national: true }),
  L("club.friendly", "Vereins-Testspiele", "TS", "friendly", { table: false, stats: false }),
  L("nba", "NBA", "NBA", "basketball", { sport: "basketball", hub: "BASKETBALL" }),
  L("wnba", "WNBA", "WNBA", "basketball", { sport: "basketball", hub: "BASKETBALL", on: false }),
  L("mens-college-basketball", "College-Basketball (NCAA)", "NCAA", "basketball", { sport: "basketball", hub: "BASKETBALL", table: false, on: false }),
  L("nhl", "NHL", "NHL", "hockey", { sport: "hockey", hub: "ICE_HOCKEY" }),
  L("nfl", "NFL", "NFL", "us_football", { sport: "football", hub: "AMERICAN_FOOTBALL" }),
  L("college-football", "College Football (NCAA)", "CFB", "us_football", { sport: "football", hub: "AMERICAN_FOOTBALL", table: false, on: false }),
  L("mlb", "MLB", "MLB", "baseball", { sport: "baseball", hub: "BASEBALL" }),
  L("afl", "AFL", "AFL", "aussie", { sport: "australian-football", hub: "AUSSIE_RULES", on: false })
];
export const sportOf = (id: string) => LEAGUES.find((l) => l.id === id)?.sport ?? "soccer";
export const hubOf = (id: string) => LEAGUES.find((l) => l.id === id)?.hub ?? "FOOTBALL";
const site = (league: string) => `/apis/site/v2/sports/${sportOf(league)}/${league}`;
const v2 = (league: string) => `/apis/v2/sports/${sportOf(league)}/${league}`;
export const leagueInfo = (id: string) => LEAGUES.find((l) => l.id === id);

export type SportTeam = { id: string; name: string; logo: string; league: string };
export type MatchSide = { id: string; name: string; logo: string; score: string; winner: boolean; /** Originalnamen (englisch) für die Sendersuche */ alt?: string[] };
export type MatchState = "pre" | "in" | "post";
export type SportMatch = {
  id: string; league: League; date: string; state: MatchState; clock: string; detail: string;
  home: MatchSide; away: MatchSide; venue?: string;
};
export type TableRow = {
  rank: number; team: SportTeam; played: number; wins: number; draws: number; losses: number;
  goalsFor: number; goalsAgainst: number; diff: number; points: number; group?: string;
};
export type MatchEvent = { minute: string; type: string; text: string; teamId: string; player: string };
export type LineupPlayer = { name: string; jersey: string; position: string; starter: boolean };
export type MatchDetail = {
  match: SportMatch; events: MatchEvent[];
  lineups: Array<{ teamId: string; formation: string; players: LineupPlayer[]; coach?: string }>;
  stats: Array<{ label: string; home: string; away: string }>;
  /** fIPTV-Spielzentrale (wie mtivi) */
  periods: Array<{ label: string; home: string; away: string }>;
  h2h: Array<{ id: string; date: string; home: string; away: string; homeScore: string; awayScore: string; competition: string }>;
  officials: Array<{ role: string; name: string }>;
  weather?: string; attendance?: string; city?: string;
  table: TableRow[];
  leaders: Array<{ teamId: string; category: string; player: string; value: string }>;
};


const GERMAN: Record<string, string> = {
  "Bayern Munich": "FC Bayern", "Borussia Dortmund": "Dortmund", "Bayer Leverkusen": "Leverkusen",
  "RB Leipzig": "RB Leipzig", "VfB Stuttgart": "Stuttgart", "Eintracht Frankfurt": "Frankfurt",
  "SC Freiburg": "Freiburg", "TSG Hoffenheim": "Hoffenheim", "1. FC Heidenheim 1846": "Heidenheim",
  "Werder Bremen": "Werder Bremen", "FC Augsburg": "Augsburg", "VfL Wolfsburg": "Wolfsburg",
  "Mainz": "Mainz 05", "Borussia Mönchengladbach": "Gladbach", "Borussia Monchengladbach": "Gladbach",
  "Union Berlin": "Union Berlin", "St. Pauli": "St. Pauli", "FC St. Pauli": "St. Pauli",
  "1. FC Köln": "Köln", "FC Cologne": "Köln", "Hamburg SV": "HSV", "Hamburger SV": "HSV",
  "VfL Bochum": "Bochum", "Holstein Kiel": "Kiel", "Real Madrid": "Real Madrid", "Barcelona": "FC Barcelona",
  "Paris Saint-Germain": "Paris SG", "Internazionale": "Inter Mailand", "AC Milan": "AC Mailand",
  "Juventus": "Juventus Turin", "Bayern München": "FC Bayern",
  "Germany": "Deutschland", "Austria": "Österreich", "Switzerland": "Schweiz", "Netherlands": "Niederlande", "France": "Frankreich",
  "Spain": "Spanien", "Italy": "Italien", "Belgium": "Belgien", "Croatia": "Kroatien", "Denmark": "Dänemark", "Poland": "Polen",
  "Czechia": "Tschechien", "Czech Republic": "Tschechien", "Hungary": "Ungarn", "Scotland": "Schottland", "Turkey": "Türkei",
  "Türkiye": "Türkei", "Sweden": "Schweden", "Norway": "Norwegen", "Luxembourg": "Luxemburg", "Brazil": "Brasilien",
  "Argentina": "Argentinien", "United States": "USA", "Greece": "Griechenland", "Serbia": "Serbien", "Slovakia": "Slowakei",
  "Slovenia": "Slowenien", "Romania": "Rumänien", "Republic of Ireland": "Irland", "Ireland": "Irland", "Northern Ireland": "Nordirland",
  "Iceland": "Island", "Finland": "Finnland", "Albania": "Albanien", "Georgia": "Georgien", "Mexico": "Mexiko", "Morocco": "Marokko"
};
export const germanName = (name: string) => GERMAN[name] ?? name;
const logoFallback = (id: string, league = "") => `https://a.espncdn.com/i/teamlogos/${sportOf(league) === "soccer" ? "soccer" : league}/500/${id}.png`;

type Json = Record<string, any>; // eslint-disable-line @typescript-eslint/no-explicit-any

export async function espn(path: string, params: Record<string, string> = {}): Promise<Json> {
  const query = new URLSearchParams({ path, ...params });
  const response = await fetch(`/api/fiptv/espn?${query}`, { cache: "no-store" });
  if (!response.ok) throw new Error(`Sportdaten nicht erreichbar (${response.status})`);
  return response.json();
}

const ymd = (date: Date) => `${date.getFullYear()}${String(date.getMonth() + 1).padStart(2, "0")}${String(date.getDate()).padStart(2, "0")}`;
const normDate = (value: string) => (/T\d\d:\d\dZ$/.test(value) ? value.replace(/Z$/, ":00Z") : value);
const scoreOf = (score: unknown) => {
  if (score == null) return "";
  if (typeof score === "object") return String((score as Json).displayValue ?? (score as Json).value ?? "");
  return String(score);
};

function side(c: Json | undefined): MatchSide {
  const team = c?.team ?? {};
  const id = String(team.id ?? "");
  return {
    id,
    name: germanName(String(team.shortDisplayName ?? team.displayName ?? team.name ?? "?")),
    logo: String(team.logo ?? team.logos?.[0]?.href ?? (id ? logoFallback(id) : "")),
    score: scoreOf(c?.score),
    winner: Boolean(c?.winner),
    alt: [team.shortDisplayName, team.displayName, team.name].filter((n): n is string => typeof n === "string" && Boolean(n))
  };
}

function parseCompetition(event: Json, comp: Json, league: League): SportMatch {
  const competitors: Json[] = comp?.competitors ?? [];
  const home = competitors.find((c) => c.homeAway === "home") ?? competitors[0];
  const away = competitors.find((c) => c.homeAway === "away") ?? competitors[1];
  const status = comp?.status ?? event?.status ?? {};
  const state = String(status.type?.state ?? "pre") as MatchState;
  return {
    id: String(event?.id ?? comp?.id ?? ""),
    league,
    date: normDate(String(comp?.date ?? event?.date ?? "")),
    state: state === "in" || state === "post" ? state : "pre",
    clock: String(status.displayClock ?? ""),
    detail: String(status.type?.shortDetail ?? status.type?.detail ?? ""),
    home: side(home),
    away: side(away),
    venue: comp?.venue?.fullName
  };
}

export async function matches(league: League): Promise<SportMatch[]> {
  // ESPN lehnt Datumsbereiche (JJJJMMTT-JJJJMMTT) seit Nov. 2026 mit Fehler 400 ab → ganze Monate holen und filtern
  const from = new Date(); from.setDate(from.getDate() - 3); from.setHours(0, 0, 0, 0);
  const to = new Date(); to.setDate(to.getDate() + 9); to.setHours(0, 0, 0, 0);
  const months = [...new Set([from, to].map((d) => ymd(d).slice(0, 6)))];
  const lists = await Promise.allSettled(months.map((m) => espn(`${site(league)}/scoreboard`, { dates: m, limit: "300" })));
  const seen = new Set<string>();
  let events: Json[] = lists.flatMap((r) => (r.status === "fulfilled" ? r.value.events ?? [] : []))
    .filter((e: Json) => { const id = String(e.id); if (seen.has(id)) return false; seen.add(id); return true; })
    .filter((e: Json) => {
      const t = Date.parse(e.date);
      return e.status?.type?.state === "in" || (t >= from.getTime() && t < to.getTime());
    });
  if (!events.length) events = (await espn(`${site(league)}/scoreboard`)).events ?? [];
  return events
    .map((e: Json) => parseCompetition(e, e.competitions?.[0], league))
    .sort((a: SportMatch, b: SportMatch) => a.date.localeCompare(b.date));
}

export async function allMatches(only?: (l: LeagueInfo) => boolean): Promise<SportMatch[]> {
  const lists = await Promise.allSettled(LEAGUES.filter((l) => !only || only(l)).map((l) => matches(l.id)));
  const all = lists.flatMap((r) => (r.status === "fulfilled" ? r.value : []));
  if (!all.length && lists.every((r) => r.status === "rejected")) throw (lists[0] as PromiseRejectedResult).reason;
  return all.sort((a, b) => a.date.localeCompare(b.date));
}

/** Aktueller Spieltag (für Live-Stände) */
export async function currentScoreboard(league: League): Promise<SportMatch[]> {
  const data = await espn(`${site(league)}/scoreboard`);
  return (data.events ?? []).map((e: Json) => parseCompetition(e, e.competitions?.[0], league));
}

/** Wettbewerbe, in denen ein Team spielen kann */
export function competitionsOf(team: SportTeam): League[] {
  const own = leagueInfo(team.league) ?? LEAGUES[0];
  if (own.sport && own.sport !== "soccer") return [own.id];
  if (own.national) return LEAGUES.filter((l) => l.national).map((l) => l.id);
  const country = own.id.split(".")[0];
  return Array.from(new Set([own.id, ...LEAGUES.filter((l) => !l.sport && !l.national && l.id.startsWith(`${country}.`)).map((l) => l.id),
    ...LEAGUES.filter((l) => l.group === "europe").map((l) => l.id), "club.friendly"]));
}

export async function teams(league: League): Promise<SportTeam[]> {
  const data = await espn(`${site(league)}/teams`);
  const list: Json[] = data.sports?.[0]?.leagues?.[0]?.teams ?? [];
  return list.map(({ team }) => ({
    id: String(team.id),
    name: germanName(String(team.shortDisplayName ?? team.displayName)),
    logo: String(team.logos?.[0]?.href ?? logoFallback(String(team.id))),
    league
  })).sort((a, b) => a.name.localeCompare(b.name, "de"));
}

export async function table(league: League): Promise<TableRow[]> {
  const data = await espn(`${v2(league)}/standings`);
  const groups: Json[] = data.children?.length ? data.children : [data];
  const rows: TableRow[] = [];
  for (const group of groups) {
    for (const entry of group.standings?.entries ?? []) {
      const stat = (name: string) => Number((entry.stats as Json[] | undefined)?.find((s) => s.name === name || s.type === name)?.value ?? 0);
      const team = entry.team ?? {};
      rows.push({
        rank: stat("rank"),
        team: { id: String(team.id), name: germanName(String(team.shortDisplayName ?? team.displayName)), logo: String(team.logos?.[0]?.href ?? logoFallback(String(team.id))), league },
        played: stat("gamesPlayed"), wins: stat("wins"), draws: stat("ties") || stat("otLosses"), losses: stat("losses"),
        goalsFor: stat("pointsFor"), goalsAgainst: stat("pointsAgainst"), diff: stat("pointDifferential"),
        points: sportOf(league) === "soccer" || sportOf(league) === "hockey" ? stat("points") : Math.round(stat("winPercent") * 1000) / 1000,
        group: groups.length > 1 ? String(group.name ?? group.abbreviation ?? "") : undefined
      });
    }
  }
  return rows.sort((a, b) => (a.group ?? "").localeCompare(b.group ?? "") || (a.rank || 99) - (b.rank || 99) || b.points - a.points);
}

export async function teamMatches(team: SportTeam): Promise<SportMatch[]> {
  const found = new Map<string, SportMatch>();
  const leagues = competitionsOf(team);
  await Promise.allSettled(leagues.flatMap((league) => [false, true].map(async (fixture) => {
    const data = await espn(`${site(league)}/teams/${team.id}/schedule`, fixture ? { fixture: "true" } : {});
    for (const e of data.events ?? []) {
      const m = parseCompetition(e, e.competitions?.[0], league);
      if (m.id && !found.has(m.id)) found.set(m.id, m);
    }
  })));
  return [...found.values()].sort((a, b) => a.date.localeCompare(b.date));
}

export type StatLeader = { rank: number; name: string; team: string; logo: string; value: string; detail: string };
export async function leaders(league: League): Promise<Array<{ title: string; leaders: StatLeader[] }>> {
  const data = await espn(`${site(league)}/statistics`);
  return (data.stats ?? []).map((cat: Json) => ({
    title: cat.name === "goalsLeaders" ? "Torjäger" : cat.name === "assistsLeaders" ? "Vorlagen" : String(cat.displayName ?? ""),
    leaders: (cat.leaders ?? []).slice(0, 20).map((l: Json, i: number) => ({
      rank: i + 1,
      name: String(l.athlete?.displayName ?? ""),
      team: germanName(String(l.athlete?.team?.shortDisplayName ?? l.athlete?.team?.displayName ?? "")),
      logo: String(l.athlete?.team?.logos?.[0]?.href ?? ""),
      value: Number.isFinite(Number(l.value)) ? String(Math.round(Number(l.value))) : String(l.displayValue ?? ""),
      detail: String(l.displayValue ?? "").replace("Matches", "Spiele").replace("Goals", "Tore").replace("Assists", "Vorlagen")
    }))
  })).filter((c: { leaders: StatLeader[] }) => c.leaders.length);
}

const STAT_LABELS: Array<[string, string]> = [
  ["possessionPct", "Ballbesitz %"], ["totalShots", "Schüsse"], ["shotsOnTarget", "Aufs Tor"],
  ["wonCorners", "Ecken"], ["foulsCommitted", "Fouls"], ["offsides", "Abseits"],
  ["yellowCards", "Gelbe Karten"], ["redCards", "Rote Karten"], ["saves", "Paraden"]
];

export async function matchDetail(id: string, league: League): Promise<MatchDetail> {
  const data = await espn(`${site(league)}/summary`, { event: id });
  const comp = data.header?.competitions?.[0] ?? {};
  const match = parseCompetition({ id, ...data.header }, comp, league);
  if (data.gameInfo?.venue?.fullName) match.venue = data.gameInfo.venue.fullName;
  const events: MatchEvent[] = (data.keyEvents ?? []).map((e: Json) => ({
    minute: String(e.clock?.displayValue ?? ""),
    type: String(e.type?.type ?? e.type?.text ?? ""),
    text: String(e.text ?? e.type?.text ?? ""),
    teamId: String(e.team?.id ?? ""),
    player: String(e.participants?.[0]?.athlete?.displayName ?? "")
  })).filter((e: MatchEvent) => e.text || e.player);
  const lineups: MatchDetail["lineups"] = (data.rosters ?? []).map((r: Json) => ({
    teamId: String(r.team?.id ?? ""),
    formation: String(r.formation ?? ""),
    players: (r.roster ?? []).map((p: Json) => ({
      name: String(p.athlete?.displayName ?? ""), jersey: String(p.jersey ?? ""),
      position: String(p.position?.abbreviation ?? ""), starter: Boolean(p.starter)
    }))
  }));
  const box: Json[] = data.boxscore?.teams ?? [];
  const byTeam = (teamId: string) => box.find((t) => String(t.team?.id) === teamId)?.statistics ?? [];
  const value = (list: Json[], name: string) => String(list.find((s) => s.name === name)?.displayValue ?? "");
  const homeStats = byTeam(match.home.id), awayStats = byTeam(match.away.id);
  const stats = STAT_LABELS.map(([name, label]) => ({ label, home: value(homeStats, name), away: value(awayStats, name) }))
    .filter((s) => s.home || s.away);
  const info = data.gameInfo ?? {};
  const sport = sportOf(league);
  const lines = (c: Json | undefined) => ((c?.linescores ?? []) as Json[]).map((l) => String(l.displayValue ?? l.value ?? ""));
  const hc = (comp.competitors ?? []).find((c: Json) => c.homeAway === "home"), ac = (comp.competitors ?? []).find((c: Json) => c.homeAway === "away");
  const hl = lines(hc), al = lines(ac);
  const pname = sport === "basketball" || sport === "football" ? "Viertel" : sport === "hockey" ? "Drittel" : sport === "baseball" ? "Inning" : "Halbzeit";
  const periods = hl.length >= 2 && hl.length === al.length ? hl.map((h, i) => ({
    label: sport === "soccer" ? ["1. Halbzeit", "2. Halbzeit", "Verlängerung", "Elfmeter"][i] ?? `${i + 1}.` : `${i + 1}. ${pname}`, home: h, away: al[i]
  })) : [];
  const h2hRoot: Json | undefined = data.headToHeadGames?.[0];
  const ownId = String(h2hRoot?.team?.id ?? "");
  const ownName = ownId === match.home.id ? match.home.name : match.away.name;
  const otherName = ownId === match.home.id ? match.away.name : match.home.name;
  const h2h = ((h2hRoot?.events ?? []) as Json[]).map((e) => {
    const ownHome = !e.homeTeamId || String(e.homeTeamId) === ownId;
    const opp = germanName(String(e.opponent?.shortDisplayName ?? e.opponent?.displayName ?? otherName));
    return { id: String(e.id), date: String(e.gameDate ?? ""), home: ownHome ? ownName : opp, away: ownHome ? opp : ownName,
      homeScore: String(e.homeTeamScore ?? ""), awayScore: String(e.awayTeamScore ?? ""), competition: String(e.leagueName ?? "") };
  }).sort((a, b) => b.date.localeCompare(a.date)).slice(0, 6);
  const role = (r: string) => !r ? "Schiedsrichter" : /video/i.test(r) ? "Video-Schiedsrichter" : /fourth/i.test(r) ? "Vierter Offizieller"
    : /assistant|linesman/i.test(r) ? "Assistent" : /referee/i.test(r) ? "Schiedsrichter" : r;
  const officials = ((info.officials ?? []) as Json[]).map((o) => ({ role: role(String(o.position?.displayName ?? "")), name: String(o.displayName ?? o.fullName ?? "") })).filter((o) => o.name);
  const temp = Number(info.weather?.temperature);
  const weather = [info.weather?.displayValue, Number.isFinite(temp) ? `${Math.round((temp - 32) * 5 / 9)} °C` : ""].filter(Boolean).join(", ") || undefined;
  const attendance = Number(info.attendance) > 0 ? `${Number(info.attendance).toLocaleString("de-DE")} Zuschauer` : undefined;
  const city = [info.venue?.address?.city, info.venue?.address?.country ?? info.venue?.address?.state].filter(Boolean).join(", ") || undefined;
  const groups: Json[] = data.standings?.groups ?? [];
  const group = groups.find((g) => (g.standings?.entries ?? []).some((e: Json) => String(e.id ?? e.team?.id) === match.home.id)) ?? groups[0];
  const tableRows: TableRow[] = ((group?.standings?.entries ?? []) as Json[]).map((e, i) => {
    const st = (n: string) => Number((e.stats as Json[] | undefined)?.find((s) => s.name === n)?.value ?? 0);
    const name = typeof e.team === "string" ? e.team : String(e.team?.displayName ?? "");
    return { rank: st("rank") || i + 1, team: { id: String(e.id ?? e.team?.id ?? ""), name: germanName(name), logo: String(e.logo?.[0]?.href ?? e.team?.logos?.[0]?.href ?? ""), league },
      played: st("gamesPlayed"), wins: st("wins"), draws: st("ties") || st("otLosses"), losses: st("losses"), goalsFor: st("pointsFor"),
      goalsAgainst: st("pointsAgainst"), diff: st("pointDifferential"), points: st("points") || st("winPercent") };
  });
  const leadersList = ((data.leaders ?? []) as Json[]).flatMap((t) => ((t.leaders ?? []) as Json[]).slice(0, 3).map((cat) => ({
    teamId: String(t.team?.id ?? ""), category: String(cat.displayName ?? ""), player: String(cat.leaders?.[0]?.athlete?.displayName ?? ""), value: String(cat.leaders?.[0]?.displayValue ?? "")
  }))).filter((l) => l.player);
  (data.rosters ?? []).forEach((r: Json, i: number) => {
    const c = r.coach?.[0];
    if (c && lineups[i]) lineups[i].coach = [c.firstName, c.lastName].filter(Boolean).join(" ") || String(c.displayName ?? "");
  });
  return { match, events, lineups, stats, periods, h2h, officials, weather, attendance, city, table: tableRows, leaders: leadersList };
}

// Lieblingsteams – gleiches JSON wie in der Fire-TV-App (fiptv_sport_teams)
export function decodeTeams(json: string | undefined): SportTeam[] {
  try {
    const list = JSON.parse(json || "[]");
    return Array.isArray(list) ? list.filter((t) => t && t.id).map((t) => ({ id: String(t.id), name: String(t.name ?? ""), logo: String(t.logo ?? ""), league: String(t.league ?? "ger.1") })) : [];
  } catch { return []; }
}
export const encodeTeams = (list: SportTeam[]) => JSON.stringify(list.map(({ id, name, logo, league }) => ({ id, name, logo, league })));

export const kickoff = (m: SportMatch) => {
  const d = new Date(m.date);
  if (Number.isNaN(d.getTime())) return "";
  return d.toLocaleString("de-DE", { weekday: "short", day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" });
};
export const isToday = (m: SportMatch) => new Date(m.date).toDateString() === new Date().toDateString();
export const leagueLabel = (id: string) => leagueInfo(id)?.label ?? id;
