// fIPTV Sport-Einstellungen (wie Fire TV FiptvSportPrefs, Vorbild mtivi): Ligen ein/aus, Sportarten ausblenden,
// Ligen folgen, angeheftete Spiele, Erinnerung vor Anpfiff, Sender-Sprache und -Qualität. Pro Gerät (localStorage).
import { useEffect, useState } from "react";
import type { LeagueInfo, SportMatch } from "./fiptvSport";

export type SportPrefs = {
  toggled: string[]; hiddenSports: string[]; followedLeagues: string[];
  /** angeheftete Spiele: ID → Liga */
  pins: Record<string, string>;
  kickoffLead: number; language: string; qualityFirst: boolean;
};
const KEY = "fiptv.sportPrefs";
const DEFAULTS: SportPrefs = { toggled: [], hiddenSports: [], followedLeagues: [], pins: {}, kickoffLead: 15, language: "de", qualityFirst: true };
const listeners = new Set<() => void>();
let cache: SportPrefs | null = null;

export function sportPrefs(): SportPrefs {
  if (cache) return cache;
  try { cache = { ...DEFAULTS, ...JSON.parse(localStorage.getItem(KEY) || "{}") }; } catch { cache = { ...DEFAULTS }; }
  return cache!;
}
function save(next: SportPrefs) {
  cache = next;
  try { localStorage.setItem(KEY, JSON.stringify(next)); } catch { /* privat */ }
  listeners.forEach((l) => l());
}
const flip = (list: string[], v: string) => (list.includes(v) ? list.filter((x) => x !== v) : [...list, v]);

export const leagueEnabled = (p: SportPrefs, l: LeagueInfo) => (l.on !== false) !== p.toggled.includes(l.id);
export const sportVisible = (p: SportPrefs, key: string) => !p.hiddenSports.includes(key);
export const followsLeague = (p: SportPrefs, id: string) => p.followedLeagues.includes(id);

export function toggleLeague(l: LeagueInfo) { const p = sportPrefs(); save({ ...p, toggled: flip(p.toggled, l.id) }); }
export function toggleSport(key: string) { const p = sportPrefs(); save({ ...p, hiddenSports: flip(p.hiddenSports, key) }); }
export function toggleFollowLeague(l: LeagueInfo) {
  const p = sportPrefs();
  let next = { ...p, followedLeagues: flip(p.followedLeagues, l.id) };
  if (followsLeague(next, l.id) && !leagueEnabled(next, l)) next = { ...next, toggled: flip(next.toggled, l.id) };
  save(next);
}
export function togglePin(m: SportMatch) {
  const p = sportPrefs();
  const pins = { ...p.pins };
  if (pins[m.id]) delete pins[m.id];
  else { pins[m.id] = m.league; const keys = Object.keys(pins); if (keys.length > 4) delete pins[keys[0]]; }
  save({ ...p, pins });
}
export function unpin(id: string) { const p = sportPrefs(); const pins = { ...p.pins }; delete pins[id]; save({ ...p, pins }); }
export function cycleLead() { const p = sportPrefs(); const s = [0, 5, 15, 30, 60]; save({ ...p, kickoffLead: s[(Math.max(0, s.indexOf(p.kickoffLead)) + 1) % s.length] }); }
export function cycleLanguage() { const p = sportPrefs(); const s = ["de", "en", "fr", ""]; save({ ...p, language: s[(Math.max(0, s.indexOf(p.language)) + 1) % s.length] }); }
export function toggleQuality() { const p = sportPrefs(); save({ ...p, qualityFirst: !p.qualityFirst }); }
export const languageLabel = (c: string) => ({ de: "Deutsch", en: "Englisch", fr: "Französisch" } as Record<string, string>)[c] ?? "Egal";

/** Sprache eines Senders aus Name/Gruppe */
export function channelLanguage(text: string): string | null {
  const n = ` ${text.toUpperCase().replace(/[^A-Z0-9]+/g, " ")} `;
  if (/ (DE|GER|DEU|GERMANY|DEUTSCH|AT|AUT|CH) /.test(n)) return "de";
  if (/ (UK|GB|EN|ENG|US|USA|CA|AU) /.test(n)) return "en";
  if (/ (FR|FRA|FRANCE) /.test(n)) return "fr";
  return null;
}

export function useSportPrefs(): SportPrefs {
  const [, bump] = useState(0);
  useEffect(() => { const l = () => bump((v) => v + 1); listeners.add(l); return () => { listeners.delete(l); }; }, []);
  return sportPrefs();
}
