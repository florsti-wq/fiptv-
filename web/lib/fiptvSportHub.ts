// fIPTV Sports-Hub (Optik nach ARVIO 2.5): Sportarten und Sport-Sendungen aus dem eigenen TV-Programm.
// Gleiche Regeln wie am Fire TV (SportHubEvents.kt).
import type { IptvChannel, IptvNowNext, IptvProgram } from "./types";

export type HubSportKey =
  | "FOOTBALL" | "ICE_HOCKEY" | "HANDBALL" | "BASKETBALL" | "AMERICAN_FOOTBALL" | "F1" | "MOTORSPORT" | "TENNIS" | "WINTER"
  | "DARTS" | "FIGHT" | "WRESTLING" | "VOLLEYBALL" | "CYCLING" | "ATHLETICS" | "GOLF" | "SNOOKER" | "TABLE_TENNIS"
  | "RUGBY" | "BASEBALL" | "CRICKET" | "AUSSIE_RULES" | "OTHER";

export interface HubSport { key: HubSportKey; label: string; image: string; terms: RegExp; teams: boolean }

const s = (key: HubSportKey, label: string, image: string, terms: string, teams: boolean): HubSport =>
  ({ key, label, image: `/images/sports/${image}.webp`, terms: new RegExp(` (${terms}) `), teams });

export const HUB_SPORTS: HubSport[] = [
  s("FOOTBALL", "Fußball", "football", "fussball|football|soccer|bundesliga|2 bundesliga|3 liga|champions league|europa league|conference league|premier league|la liga|serie a|ligue 1|eredivisie|dfb pokal|uefa|fifa|em qualifikation|wm qualifikation|nations league|frauen bundesliga", true),
  s("ICE_HOCKEY", "Eishockey", "hockey", "eishockey|ice hockey|nhl|penny del|del2|ice hockey league|hockey", true),
  s("HANDBALL", "Handball", "other", "handball|hbl|ehf", true),
  s("BASKETBALL", "Basketball", "basketball", "basketball|nba|wnba|bbl|euroleague|eurocup basketball", true),
  s("AMERICAN_FOOTBALL", "American Football", "american_football", "american football|nfl|ncaa football|super bowl|elf european league|gfl", true),
  s("F1", "Formel 1", "motor_sports", "formel 1|formula 1|formula one|f1", false),
  s("MOTORSPORT", "Motorsport", "motor_sports", "motorsport|motogp|moto gp|moto2|moto3|dtm|nascar|indycar|superbike|formel e|formula e|rallye|rally|wec|le mans|nurburgring|speedway|motocross|formel 2|formula 2", false),
  s("AUSSIE_RULES", "Australian Football", "afl", "australian football|afl|aussie rules", true),
  s("TENNIS", "Tennis", "tennis", "tennis|atp|wta|davis cup|billie jean king|wimbledon|roland garros|french open|us open|australian open|laver cup|united cup", true),
  s("WINTER", "Wintersport", "other", "biathlon|ski alpin|alpine ski|ski alpine|skispringen|ski jumping|langlauf|cross country skiing|nordische kombination|nordic combined|rodeln|rennrodeln|luge|bobsport|bob weltcup|skeleton|eisschnelllauf|speed skating|snowboard|freestyle ski|eiskunstlauf|figure skating|vierschanzentournee|skiflug", false),
  s("DARTS", "Darts", "darts", "darts|pdc|premier league darts", true),
  s("FIGHT", "Kampfsport", "fight", "boxen|boxing|boxkampf|ufc|mma|bellator|pfl|kickboxen|kickboxing|glory|oktagon|ksw", true),
  s("WRESTLING", "Wrestling", "fight", "wwe|aew|wrestling|smackdown|wwe raw|nxt|dynamite|collision|rampage|royal rumble|wrestlemania|summerslam|survivor series", false),
  s("VOLLEYBALL", "Volleyball", "other", "volleyball|beachvolleyball|beach volleyball", true),
  s("CYCLING", "Radsport", "other", "radsport|cycling|tour de france|giro d italia|vuelta|bahnrad|radrennen|paris roubaix|tour de suisse", false),
  s("ATHLETICS", "Leichtathletik", "other", "leichtathletik|athletics|diamond league|marathon|track and field", false),
  s("GOLF", "Golf", "golf", "golf|pga|lpga|ryder cup|solheim cup|dp world tour|liv golf", false),
  s("SNOOKER", "Snooker", "billiards", "snooker|billard|billiards|pool billard", true),
  s("TABLE_TENNIS", "Tischtennis", "other", "tischtennis|table tennis|ttbl|wtt", true),
  s("RUGBY", "Rugby", "rugby", "rugby|six nations", true),
  s("BASEBALL", "Baseball", "baseball", "baseball|mlb|world series", true),
  s("CRICKET", "Cricket", "cricket", "cricket|t20|ipl|the ashes", true),
  { key: "OTHER", label: "Weitere Sportarten", image: "/images/sports/other.webp", terms: /$^/, teams: false },
];
export const hubSport = (key: HubSportKey) => HUB_SPORTS.find((x) => x.key === key) ?? HUB_SPORTS[HUB_SPORTS.length - 1];

const PRIORITY: HubSportKey[] = ["WRESTLING", "AUSSIE_RULES", "AMERICAN_FOOTBALL", "F1", "MOTORSPORT", "WINTER", "ICE_HOCKEY", "HANDBALL", "BASKETBALL",
  "VOLLEYBALL", "TABLE_TENNIS", "TENNIS", "DARTS", "FIGHT", "CYCLING", "ATHLETICS", "GOLF", "SNOOKER", "RUGBY", "BASEBALL", "CRICKET", "FOOTBALL"];

/** klein, ohne Umlaute/Akzente, nur a-z0-9, Leerzeichen an den Rändern */
export function hubNorm(t: string): string {
  const x = t.toLowerCase().replace(/ä/g, "a").replace(/ö/g, "o").replace(/ü/g, "u").replace(/ß/g, "ss")
    .normalize("NFD").replace(/\p{M}+/gu, "");
  return " " + x.replace(/[^a-z0-9]+/g, " ").trim() + " ";
}

export function classifySport(normText: string): HubSportKey | undefined {
  return PRIORITY.find((k) => hubSport(k).terms.test(normText));
}

const NON_EVENT = / (highlights?|zusammenfassung|zusammenfassungen|magazin|magazine|news|nachrichten|aktuell|talk|doppelpass|sportschau|sportstudio|replay|re live|wiederholung|classic|klassiker|review|vorschau|preview|rueckblick|ruckblick|best of|dokumentation|documentary|teleshopping|sendepause|off air|no signal|abgesagt|cancelled|canceled|postponed|tor des monats|die tore|alle tore|spieltagsanalyse) /;
const LIVE_CUE = / (live|live ab|direkt|ubertragung|uebertragung|event|ppv) /;
const SPORTS_CHANNEL = / (sport|sports|dazn|eurosport|sport1|sportdigital|magentasport|magenta sport|bein|espn|tnt sports|arena sport|sportdeutschland|red bull tv|redbull tv|laola|laola1|dyn|orf sport|sky sport news) /;
const TITLE_PREFIX = /^(?:\s*(?:live|live:|re-live|sport|sport live)\s*[:|-]\s*)+/i;

export function hubMatchup(title: string): [string, string] | null {
  let t = title.replace(TITLE_PREFIX, "").replace(/\s*[([][^)\]]*[)\]]\s*$/, "").trim();
  if (t.includes(":")) t = t.slice(t.lastIndexOf(":") + 1).trim();
  const parts = t.split(/\s+(?:vs\.?|v|gegen|–|—|-)\s+/i);
  if (parts.length !== 2) return null;
  const a = parts[0].trim().replace(/[,.]+$/, "");
  const b = parts[1].split(",")[0].trim().replace(/\.+$/, "");
  if (a.length < 2 || a.length > 30 || b.length < 2 || b.length > 30) return null;
  if (a.split(" ").length > 4 || b.split(" ").length > 4) return null;
  return [a, b];
}

export function hubChannelKey(name: string): string {
  const base = name.includes("|") ? name.slice(name.indexOf("|") + 1) : name;
  return hubNorm(base.replace(/^[A-Z]{2,3}\s*:\s*/, "")).replace(/ (hd|fhd|uhd|4k|sd|hevc|h265|raw|de|ger|at|ch|backup|plus|1080p?|720p?) /g, " ").replace(/ +/g, " ").trim();
}

export function hubChannelBadge(name: string): string {
  let c = name.includes("|") ? name.slice(name.indexOf("|") + 1) : name;
  c = c.replace(/^[A-Z]{2,3}\s*[:|]\s*/, "").replace(/\s+(hd|fhd|uhd|4k|sd|hevc|raw|backup|1080p?|720p?)\b/gi, "").trim();
  return (c || name).slice(0, 22);
}

export interface SportGuideEvent {
  id: string; sport: HubSportKey; title: string; programme: IptvProgram; channels: IptvChannel[]; home?: string; away?: string;
}

/**
 * Sport-Sendungen aus dem Programmführer (jetzt, als Nächstes und kommende Sendungen je Sender).
 * [skip] verwirft Fußballspiele, die schon von ESPN im Hub stehen.
 */
export function collectSportGuideEvents(channels: IptvChannel[], guide: Record<string, IptvNowNext>, from: number, to: number,
  skip: (sport: HubSportKey, p: IptvProgram) => boolean): SportGuideEvent[] {
  const byId = new Map(channels.map((c) => [c.id, c] as const));
  const hits = new Map<string, { sport: HubSportKey; p: IptvProgram; ch: IptvChannel[] }>();
  for (const [id, nn] of Object.entries(guide)) {
    const ch = byId.get(id);
    if (!ch) continue;
    const label = hubNorm(`${ch.name} ${ch.group}`);
    const sportsChannel = SPORTS_CHANNEL.test(label);
    const seen = new Set<number>();
    for (const p of [nn.now, nn.next, nn.later, ...(nn.upcoming ?? []), ...(nn.recent ?? [])]) {
      if (!p || seen.has(p.startUtcMillis)) continue;
      seen.add(p.startUtcMillis);
      if (p.endUtcMillis <= from || p.startUtcMillis >= to) continue;
      const minutes = (p.endUtcMillis - p.startUtcMillis) / 60_000;
      if (minutes < 20 || minutes > 720) continue;
      const title = hubNorm(p.title);
      if (NON_EVENT.test(title)) continue;
      const category = hubNorm(p.category ?? "");
      const sportCategory = category.includes(" sport");
      const live = LIVE_CUE.test(title);
      const sport = classifySport(title)
        ?? ((sportCategory || sportsChannel) ? classifySport(category) : undefined)
        ?? (sportsChannel && live ? (classifySport(label) ?? "OTHER") : undefined);
      if (!sport) continue;
      if (!sportsChannel && !sportCategory && !live && hubSport(sport).teams && !hubMatchup(p.title)) continue;
      if (skip(sport, p)) continue;
      const key = `${sport}|${title.trim()}|${Math.floor(p.startUtcMillis / 300_000)}`;
      const hit = hits.get(key) ?? { sport, p, ch: [] };
      hit.ch.push(ch);
      hits.set(key, hit);
    }
  }
  const out: SportGuideEvent[] = [];
  for (const [key, h] of hits) {
    const seenCh = new Set<string>();
    const list = h.ch.filter((c) => { const k = hubChannelKey(c.name); if (seenCh.has(k)) return false; seenCh.add(k); return true; })
      .sort((a, b) => Number(/\b(uhd|4k|fhd|hd)\b/i.test(b.name)) - Number(/\b(uhd|4k|fhd|hd)\b/i.test(a.name)) || a.name.length - b.name.length);
    const teams = hubSport(h.sport).teams ? hubMatchup(h.p.title) : null;
    out.push({ id: "epg:" + key, sport: h.sport, title: h.p.title.replace(TITLE_PREFIX, "").trim() || h.p.title, programme: h.p, channels: list,
      home: teams?.[0], away: teams?.[1] });
  }
  return out.sort((a, b) => a.programme.startUtcMillis - b.programme.startUtcMillis).slice(0, 400);
}

const IGNORED = new Set(["fc", "cf", "afc", "sc", "ac", "as", "sv", "ssc", "club", "de", "the", "cd", "fk", "sk", "bk", "if", "sl", "vfl", "vfb", "tsg", "fsv", "1", "rb", "hc", "ehc", "thw", "ec"]);
const KNOWN: Record<string, string> = { "bayern münchen": "FCB", "fc bayern münchen": "FCB", "bayern": "FCB", "borussia dortmund": "BVB", "dortmund": "BVB",
  "bayer leverkusen": "B04", "leverkusen": "B04", "rb leipzig": "RBL", "leipzig": "RBL", "eintracht frankfurt": "SGE", "frankfurt": "SGE",
  "vfb stuttgart": "VFB", "stuttgart": "VFB", "borussia mönchengladbach": "BMG", "gladbach": "BMG", "mönchengladbach": "BMG", "1. fc köln": "KOE",
  "köln": "KOE", "hamburger sv": "HSV", "hsv": "HSV", "werder bremen": "SVW", "bremen": "SVW", "thw kiel": "THW", "sc magdeburg": "SCM",
  "paris saint-germain": "PSG", "manchester city": "MCI", "manchester united": "MUN", "real madrid": "RMA", "barcelona": "BAR", "fc barcelona": "BAR",
  "inter": "INT", "juventus": "JUV" };

export function hubTeamCode(name: string): string {
  const plain = name.trim();
  const known = KNOWN[plain.toLowerCase()];
  if (known) return known;
  const words = plain.split(/[ \-./]/).map((w) => w.trim()).filter((w) => w && /\p{L}/u.test(w[0]) && !IGNORED.has(w.toLowerCase()));
  let code: string;
  if (!words.length) code = plain.replace(/[^\p{L}\p{N}]/gu, "").slice(0, 3);
  else if (words.length === 1) code = words[0].slice(0, 3);
  else if (words.length >= 3) code = words.slice(0, 3).map((w) => w[0]).join("");
  else if (["city", "united", "utd", "town", "county"].includes(words[1].toLowerCase())) code = words[0][0] + words[1].slice(0, 2);
  else code = words[0].slice(0, 3);
  return code.toUpperCase() || "?";
}

const PALETTE = ["#C8102E", "#0B3D91", "#00843D", "#6A1B9A", "#E65100", "#00838F", "#1565C0", "#AD1457", "#2E7D32", "#283593", "#8E0000", "#4E342E"];
function hash(s: string) { let h = 0; for (let i = 0; i < s.length; i++) h = (h * 31 + s.charCodeAt(i)) | 0; return h; }
export function hubFallbackColor(name: string, avoid?: string): string {
  const i = ((hash(name.trim().toLowerCase()) % PALETTE.length) + PALETTE.length) % PALETTE.length;
  return PALETTE[i] === avoid ? PALETTE[(i + 5) % PALETTE.length] : PALETTE[i];
}

const colorCache = new Map<string, string | null>();
/** Kräftigste Farbe eines Wappens (über ein Canvas). null, wenn das Bild keine Freigabe hat. */
export function logoColor(url: string): Promise<string | null> {
  if (colorCache.has(url)) return Promise.resolve(colorCache.get(url) ?? null);
  return new Promise((resolve) => {
    const img = new Image();
    img.crossOrigin = "anonymous";
    img.onload = () => {
      try {
        const c = document.createElement("canvas"); c.width = 32; c.height = 32;
        const g = c.getContext("2d"); if (!g) throw new Error();
        g.drawImage(img, 0, 0, 32, 32);
        const d = g.getImageData(0, 0, 32, 32).data;
        let best: [number, number, number] | null = null; let bestScore = 0;
        const buckets = new Map<string, { n: number; r: number; g: number; b: number }>();
        for (let i = 0; i < d.length; i += 4) {
          if (d[i + 3] < 200) continue;
          const r = d[i], gg = d[i + 1], b = d[i + 2];
          const max = Math.max(r, gg, b), min = Math.min(r, gg, b);
          if (max - min < 40 || max < 40 || min > 225) continue;
          const k = `${r >> 5}-${gg >> 5}-${b >> 5}`;
          const e = buckets.get(k) ?? { n: 0, r: 0, g: 0, b: 0 };
          e.n++; e.r += r; e.g += gg; e.b += b; buckets.set(k, e);
        }
        for (const e of buckets.values()) if (e.n > bestScore) { bestScore = e.n; best = [e.r / e.n, e.g / e.n, e.b / e.n]; }
        const col = best && bestScore > 12 ? `rgb(${best.map((v) => Math.round(v)).join(",")})` : null;
        colorCache.set(url, col); resolve(col);
      } catch { colorCache.set(url, null); resolve(null); }
    };
    img.onerror = () => { colorCache.set(url, null); resolve(null); };
    img.src = url;
  });
}

export function readableOn(color: string): string {
  const m = color.match(/\d+/g)?.map(Number);
  let r = 0, g = 0, b = 0;
  if (color.startsWith("#")) { r = parseInt(color.slice(1, 3), 16); g = parseInt(color.slice(3, 5), 16); b = parseInt(color.slice(5, 7), 16); }
  else if (m) [r, g, b] = m;
  return (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255 > 0.6 ? "#0b0b0d" : "#fff";
}
