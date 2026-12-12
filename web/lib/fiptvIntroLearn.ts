// fIPTV: Intro überspringen, das dazulernt (wie am Fire TV, fiptv/player/FiptvIntroLearn.kt).
// Zweimal das Intro einer Serie von Hand überspringen (Knopf oder Sprung nach vorn um 30 s–4 Min.
// in den ersten 15 Minuten an ähnlicher Stelle) → ab dann automatisch. Zurückspulen direkt danach
// lässt fIPTV die Serie wieder vergessen. Gespeichert pro Gerät/Browser.
const STORE = "fiptv.introLearn";
const MAX_START = 15 * 60_000, MIN_JUMP = 30_000, MAX_JUMP = 240_000, TOL = 30_000;
const INTRO_TYPES = new Set(["intro", "op", "mixed-op", "recap"]);

type Jump = { from: number; to: number };
type Entry = { buttons?: number; jumps?: Jump[] };

function readAll(): Record<string, Entry> {
  try { return JSON.parse(localStorage.getItem(STORE) || "{}") as Record<string, Entry>; } catch { return {}; }
}
function write(all: Record<string, Entry>) {
  try { localStorage.setItem(STORE, JSON.stringify(all)); } catch { /* voll/privat */ }
}

let lastAuto: { key: string; end: number; at: number } | null = null;

export const isIntroType = (type?: string | null) => INTRO_TYPES.has((type ?? "").toLowerCase());

export function introKey(item: { mediaType?: string; tmdbId?: number | null; id?: number | string } | null | undefined): string | null {
  if (!item || item.mediaType !== "tv") return null;
  const id = item.tmdbId ?? item.id;
  return id ? `tv:${id}` : null;
}

export function noteIntroButton(key: string | null) {
  if (!key) return;
  const all = readAll();
  all[key] = { ...all[key], buttons: (all[key]?.buttons ?? 0) + 1 };
  write(all);
}

export function noteIntroSeek(key: string | null, fromMs: number, toMs: number) {
  if (!key) return;
  if (lastAuto && lastAuto.key === key && Date.now() - lastAuto.at < 20_000 && toMs < lastAuto.end - 20_000) {
    const all = readAll(); delete all[key]; write(all); lastAuto = null; return;
  }
  const jump = toMs - fromMs;
  if (fromMs > MAX_START || jump < MIN_JUMP || jump > MAX_JUMP) return;
  const all = readAll();
  const jumps = [...(all[key]?.jumps ?? []), { from: fromMs, to: toMs }].slice(-4);
  all[key] = { ...all[key], jumps };
  write(all);
}

export function learnedIntro(key: string | null): { startMs: number; endMs: number } | null {
  if (!key) return null;
  const jumps = readAll()[key]?.jumps ?? [];
  for (let i = jumps.length - 1; i >= 1; i--) for (let j = i - 1; j >= 0; j--) {
    const a = jumps[i], b = jumps[j];
    if (Math.abs(a.from - b.from) <= TOL && Math.abs(a.to - b.to) <= TOL) return { startMs: Math.min(a.from, b.from), endMs: (a.to + b.to) / 2 };
  }
  return null;
}

export function introAuto(key: string | null): boolean {
  if (!key) return false;
  return (readAll()[key]?.buttons ?? 0) >= 2 || learnedIntro(key) !== null;
}

export function markIntroAuto(key: string | null, endMs: number) {
  if (key) lastAuto = { key, end: endMs, at: Date.now() };
}
