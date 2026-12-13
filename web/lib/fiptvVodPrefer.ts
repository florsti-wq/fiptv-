/**
 * fIPTV: Wird ein Titel aus dem VOD-Bereich geöffnet, steht die IPTV-Quelle des Anbieters
 * an erster Stelle (auch beim automatischen Abspielen). Stremio & Co. bleiben als
 * Ausweichmöglichkeit darunter. Von der Startseite oder der Suche aus bleibt alles wie bisher.
 */
let pending: number | null = null;
let active: number | null = null;

/** Aus dem VOD-Bereich vor dem Öffnen der Detailseite. */
export function markVodPrefer(tmdbId: number) { pending = tmdbId; }

/** Detailseite zeigt einen Titel: gilt nur, wenn er aus dem VOD-Bereich kam. */
export function enterVodPrefer(tmdbId: number) {
  active = pending === tmdbId ? tmdbId : (active === tmdbId && pending === null ? tmdbId : null);
  pending = null;
}

/** 0 = IPTV-Quelle oder keine Bevorzugung, 1 = andere Quelle */
export function vodPreferRank(stream: { addonId?: string }) {
  return active !== null && stream.addonId !== "iptv_xtream_vod" ? 1 : 0;
}
