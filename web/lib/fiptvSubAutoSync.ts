/**
 * fIPTV: Untertitel automatisch synchronisieren (Windows/Web).
 *
 * Während der Film läuft, wird im Browser gemessen, wann gesprochen wird (Energie im
 * Sprachbereich 300–3400 Hz, nichts wird aufgenommen oder verschickt). Dieses Muster wird mit den
 * Zeiten der Untertitel-Zeilen verglichen; der Versatz mit der besten Übereinstimmung wird
 * übernommen, wenn er eindeutig ist. Eigene Umsetzung.
 */
import { tapVideoAudio } from "./fiptvEffects";
import { cueFileSpans } from "./playerSubtitles";

const ENABLED_KEY = "fiptv.subAutoSync";
const DONE_KEY = "fiptv.subAutoSync.done.v1";

export function subAutoSyncEnabled(): boolean {
  if (typeof window === "undefined") return true;
  try { return localStorage.getItem(ENABLED_KEY) !== "0"; } catch { return true; }
}
export function setSubAutoSyncEnabled(on: boolean) {
  try { localStorage.setItem(ENABLED_KEY, on ? "1" : "0"); } catch { /* egal */ }
}

function doneKeys(): string[] {
  try { const v = JSON.parse(localStorage.getItem(DONE_KEY) ?? "[]"); return Array.isArray(v) ? v : []; } catch { return []; }
}
export function markSubAutoSyncDone(key: string) {
  try { localStorage.setItem(DONE_KEY, JSON.stringify([...doneKeys().filter((k) => k !== key), key].slice(-300))); } catch { /* egal */ }
}

const BIN = 0.1;            // 100 ms
const MAX_SHIFT = 300;      // ±30 s in Schritten zu 100 ms
const MIN_BINS = 900;       // 90 s Film mit Ton
const GIVE_UP_BINS = 6000;  // nach 10 Minuten Ton aufhören

export type AutoSyncResult = { offsetMs: number };

/**
 * Startet die Messung. [onResult] wird höchstens einmal gerufen, mit der neuen Verzögerung.
 * Gibt eine Stopp-Funktion zurück.
 */
export function startSubAutoSync(opts: {
  video: HTMLVideoElement;
  track: TextTrack;
  key: string;
  getDelayMs: () => number;
  onResult: (r: AutoSyncResult) => void;
}): () => void {
  let stopped = false;
  let timer = 0;
  let release: (() => void) | null = null;
  const stop = () => { stopped = true; window.clearInterval(timer); release?.(); release = null; };
  if (!subAutoSyncEnabled() || doneKeys().includes(opts.key)) return stop;

  void (async () => {
    // Erst kurz warten, bis der Film wirklich läuft.
    await new Promise((r) => window.setTimeout(r, 4000));
    if (stopped) return;
    const tap = await tapVideoAudio(opts.video);
    if (!tap || stopped) { tap?.release(); return; }
    release = tap.release;
    const { analyser, ctx } = tap;
    const spectrum = new Float32Array(analyser.frequencyBinCount);
    const hz = ctx.sampleRate / analyser.fftSize;
    const lo = Math.max(1, Math.floor(300 / hz)), hi = Math.min(spectrum.length - 1, Math.ceil(3400 / hz));
    const bins = new Map<number, number>();
    let lastCheck = 0;
    let agreeSmall = 0;

    timer = window.setInterval(() => {
      const v = opts.video;
      if (stopped || v.paused || v.seeking || v.playbackRate !== 1 || v.readyState < 3) return;
      analyser.getFloatFrequencyData(spectrum);
      let speech = 0, rest = 0;
      for (let i = 1; i < spectrum.length; i += 1) {
        const p = Math.pow(10, spectrum[i] / 10);
        if (i >= lo && i <= hi) speech += p; else rest += p;
      }
      // Sprache: viel Energie im Sprachbereich, im Verhältnis zum Rest (Musik/Effekte)
      const value = Math.log10(speech + 1e-12) + 0.6 * Math.log10((speech + 1e-12) / (rest + speech + 1e-12));
      bins.set(Math.round(v.currentTime / BIN), value);
      if (bins.size >= GIVE_UP_BINS) { stop(); return; }
      if (bins.size >= MIN_BINS && bins.size - lastCheck >= 300) {
        lastCheck = bins.size;
        const result = analyse(bins, cueFileSpans(opts.track, opts.getDelayMs()));
        if (!result) return;
        const current = opts.getDelayMs();
        if (Math.abs(result.offsetMs - current) < 400) {
          // Passt schon – nach zwei Bestätigungen nicht weiter messen.
          agreeSmall += 1;
          if (agreeSmall >= 2) { markSubAutoSyncDone(opts.key); stop(); }
          return;
        }
        markSubAutoSyncDone(opts.key);
        stop();
        opts.onResult(result);
      }
    }, 100);
  })();
  return stop;
}

/** Bester Versatz (ms) zwischen Sprach-Signal und Untertitel-Zeilen, oder null wenn nicht eindeutig. */
export function analyse(bins: Map<number, number>, spans: { start: number; end: number }[]): AutoSyncResult | null {
  if (spans.length < 10) return null;
  const keys = [...bins.keys()].sort((a, b) => a - b);
  const values = keys.map((k) => bins.get(k)!);
  // robust normalisieren
  const sorted = [...values].sort((a, b) => a - b);
  const median = sorted[Math.floor(sorted.length / 2)];
  const mad = [...values.map((x) => Math.abs(x - median))].sort((a, b) => a - b)[Math.floor(values.length / 2)] || 1;
  const z = values.map((x) => Math.max(-3, Math.min(3, (x - median) / (1.4826 * mad))));

  const minK = keys[0] - MAX_SHIFT - 1, maxK = keys[keys.length - 1] + MAX_SHIFT + 1;
  const size = maxK - minK + 1;
  const active = new Float32Array(size);
  let cuesInRange = 0;
  for (const span of spans) {
    const a = Math.max(minK, Math.round(span.start / BIN)), b = Math.min(maxK, Math.round(span.end / BIN));
    if (b <= a) continue;
    cuesInRange += 1;
    for (let k = a; k <= b; k += 1) active[k - minK] = 1;
  }
  if (cuesInRange < 15) return null;
  let mean = 0;
  for (let i = 0; i < size; i += 1) mean += active[i];
  mean /= size;

  const scores = new Float64Array(2 * MAX_SHIFT + 1);
  for (let o = -MAX_SHIFT; o <= MAX_SHIFT; o += 1) {
    let s = 0;
    for (let i = 0; i < keys.length; i += 1) s += z[i] * (active[keys[i] - o - minK] - mean);
    scores[o + MAX_SHIFT] = s;
  }
  let best = 0;
  for (let i = 1; i < scores.length; i += 1) if (scores[i] > scores[best]) best = i;
  let avg = 0;
  for (const s of scores) avg += s;
  avg /= scores.length;
  let variance = 0;
  for (const s of scores) variance += (s - avg) ** 2;
  const sd = Math.sqrt(variance / scores.length) || 1;
  const peak = (scores[best] - avg) / sd;
  // zweitbester Gipfel außerhalb von ±1,5 s
  let second = -Infinity;
  for (let i = 0; i < scores.length; i += 1) if (Math.abs(i - best) > 15 && scores[i] > second) second = scores[i];
  const secondPeak = (second - avg) / sd;
  if (peak < 4 || secondPeak > peak * 0.8) return null;
  return { offsetMs: Math.round((best - MAX_SHIFT) * BIN * 1000) };
}
