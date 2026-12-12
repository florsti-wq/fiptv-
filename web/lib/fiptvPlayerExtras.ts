// fIPTV (wie mtivi): Bildformat, Schlaf-Timer, Inkognito, Live-TV-Start, Programmführer (Tag/Zoom),
// eigene Wörter aus Titeln. Gleiche Funktionen wie am Fire TV.
const listeners = new Set<() => void>();
const emit = () => listeners.forEach((l) => l());
export const subscribeExtras = (l: () => void) => { listeners.add(l); return () => { listeners.delete(l); }; };
const get = (k: string, d: string) => { try { return localStorage.getItem(k) ?? d; } catch { return d; } };
const put = (k: string, v: string) => { try { localStorage.setItem(k, v); } catch { /* privat */ } emit(); };

// ---------- Bildformat ----------
export const PICTURE_LABELS = ["Einpassen", "Füllen (zuschneiden)", "Strecken"];
const FITS = ["contain", "cover", "fill"];
export const pictureMode = () => Math.min(2, Math.max(0, Number(get("fiptv.pictureMode", "0")) || 0));
export function applyPicture() { if (typeof document !== "undefined") document.documentElement.style.setProperty("--fiptv-fit", FITS[pictureMode()]); }
export function cyclePicture() { put("fiptv.pictureMode", String((pictureMode() + 1) % 3)); applyPicture(); }

// ---------- Schlaf-Timer ----------
export const SLEEP_CHOICES = [0, 30, 60, 90, 120];
let sleepEnds = 0, sleepMinutes = 0, warnTimer = 0, endTimer = 0;
export let sleepWarning = false;
export const sleepState = () => ({ minutes: sleepMinutes, endsAt: sleepEnds });
export function sleepLabel() {
  if (!sleepEnds) return "Aus";
  return `${sleepMinutes} Min. (noch ca. ${Math.max(0, Math.round((sleepEnds - Date.now()) / 60_000)) + 1} Min.)`;
}
export function setSleep(min: number) {
  window.clearTimeout(warnTimer); window.clearTimeout(endTimer);
  sleepWarning = false; sleepMinutes = min;
  if (!min) { sleepEnds = 0; emit(); return; }
  sleepEnds = Date.now() + min * 60_000;
  warnTimer = window.setTimeout(() => { sleepWarning = true; emit(); }, Math.max(0, (min - 1) * 60_000));
  endTimer = window.setTimeout(() => {
    sleepWarning = false; sleepEnds = 0; sleepMinutes = 0;
    document.querySelectorAll("video").forEach((v) => { try { v.pause(); } catch { /* egal */ } });
    window.dispatchEvent(new CustomEvent("fiptv-sleep-end"));
    emit();
  }, min * 60_000);
  emit();
}
export const cycleSleep = () => setSleep(SLEEP_CHOICES[(SLEEP_CHOICES.indexOf(sleepMinutes) + 1) % SLEEP_CHOICES.length]);
export const extendSleep = () => setSleep(30);

// ---------- Inkognito (bis zum Schließen der App, absichtlich nicht gespeichert) ----------
let incognito = false;
export const incognitoEnabled = () => incognito;
export function setIncognito(v: boolean) { incognito = v; emit(); }

// ---------- Live TV beginnt mit ----------
export const LIVE_START_LABELS = ["Alle Sender", "Alle Sender", "Favoriten", "Startseite"];
/** 0 Alle Sender, 2 Favoriten, 3 TV-Startseite (Standard) */
export const liveStartView = () => { const v = Number(get("fiptv.liveStart", "3")); return v === 0 || v === 2 || v === 3 ? v : 3; };
export const setLiveStartView = (v: number) => put("fiptv.liveStart", String(v));

// ---------- Programmführer: Tag und Zoom ----------
export const GUIDE_ZOOM_LABELS = ["Klein (6 Std.)", "Mittel", "Normal", "Groß"];
export const GUIDE_ZOOM_FACTORS = [0.5, 0.75, 1, 1.5];
export const guideZoom = () => Math.min(3, Math.max(0, Number(get("fiptv.guideZoom", "2"))));
export const setGuideZoom = (v: number) => put("fiptv.guideZoom", String(v));

// ---------- Eigene Wörter aus Titeln ----------
let wordRe: RegExp | null | undefined;
export const titleWords = () => get("fiptv.titleWords", "").split(/[,;\n]/).map((w) => w.trim()).filter(Boolean);
export function setTitleWords(raw: string) { wordRe = undefined; put("fiptv.titleWords", raw.split(/[,;\n]/).map((w) => w.trim()).filter(Boolean).join(", ")); }
export function cleanTitle(t: string): string {
  if (wordRe === undefined) {
    const w = titleWords().sort((a, b) => b.length - a.length).map((x) => x.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"));
    wordRe = w.length ? new RegExp(w.join("|"), "gi") : null;
  }
  if (!wordRe || !t) return t;
  const out = t.replace(wordRe, " ").replace(/\s{2,}/g, " ").trim().replace(/^[-|:•–\s]+|[-|:•–\s]+$/g, "").trim();
  return out || t;
}
