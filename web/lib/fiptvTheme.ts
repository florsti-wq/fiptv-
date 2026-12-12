// fIPTV: Themes und Symbolstile (gleich wie Android fiptv/FiptvTheme.kt), je Profil über die Cloud
// (Felder fiptvTheme, fiptvIconStyle). „Neon“ = bisheriges Aussehen.
import type { CSSProperties } from "react";

export type FiptvThemeDef = { id: string; name: string; bg: string; panel: string; panelHi: string; accent: string; accent2: string; galaxy: Array<[number, number, number]> | null };

export const FIPTV_THEMES: FiptvThemeDef[] = [
  { id: "neon", name: "Neon", bg: "#08090a", panel: "#14161c", panelHi: "#1b1f2a", accent: "#5ce1e6", accent2: "#8b5cf6", galaxy: null },
  { id: "abendrot", name: "Abendrot", bg: "#150a1e", panel: "#24132f", panelHi: "#321b40", accent: "#ec4899", accent2: "#8b5cf6", galaxy: [[325, 50, 45], [280, 42, 42], [15, 45, 45]] },
  { id: "oled", name: "OLED-Schwarz", bg: "#000000", panel: "#0e0e0e", panelHi: "#1c1c1c", accent: "#f2f2f2", accent2: "#9ca3af", galaxy: [[220, 8, 32], [240, 6, 26], [200, 6, 28]] },
  { id: "klassisch", name: "Klassisch", bg: "#111111", panel: "#1b1b1b", panelHi: "#282828", accent: "#e50914", accent2: "#b20710", galaxy: [[0, 55, 38], [350, 40, 30], [20, 35, 32]] },
  { id: "ozean", name: "Ozean", bg: "#061120", panel: "#0c1b2d", panelHi: "#13273d", accent: "#38bdf8", accent2: "#2563eb", galaxy: [[205, 55, 42], [220, 50, 38], [185, 45, 40]] },
];

export const FIPTV_ICON_STYLES: Array<[id: string, name: string]> = [["lines", "Linien"], ["filled", "Gefüllt"], ["round", "Rund"], ["colorful", "Bunt"]];

export function fiptvTheme(id?: string | null): FiptvThemeDef {
  return FIPTV_THEMES.find((t) => t.id === id) ?? FIPTV_THEMES[0];
}

export function isDefaultTheme(id?: string | null) {
  return fiptvTheme(id).id === "neon";
}

/** CSS-Variablen fürs App-Gerüst (nur bei anderen Themes als Neon) */
export function fiptvThemeStyle(id?: string | null): CSSProperties {
  const t = fiptvTheme(id);
  if (t.id === "neon") return {};
  return {
    "--bg": t.bg, "--bg-card": t.panel, "--bg-elevated": t.panelHi,
    "--fiptv-accent": t.accent, "--fiptv-accent2": t.accent2, "--fiptv-panel": t.panel, "--fiptv-panel-hi": t.panelHi, "--fiptv-bg": t.bg, background: t.bg,
  } as CSSProperties;
}

/** Symbolstil: gespeicherte Wahl, sonst „Rund“ im Kinderprofil, sonst „Linien“ */
export function fiptvIconStyle(id: string | null | undefined, kids: boolean) {
  return FIPTV_ICON_STYLES.some(([key]) => key === id) ? id! : kids ? "round" : "lines";
}

// Galaxie-Farben des aktuellen Themes (vom Gerüst gesetzt, vom Weltraum-Hintergrund gelesen)
let galaxy: Array<[number, number, number]> | null = null;
export function setThemeGalaxy(value: Array<[number, number, number]> | null) { galaxy = value; }
export function themeGalaxy() { return galaxy; }
