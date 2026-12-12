"use client";
// fIPTV (Idee aus Haven): bester Treffer groß oben in der Suche – wie am Fire TV (FiptvSearchBest.kt).
import type { MediaItem } from "@/lib/types";

const norm = (text: string) => text.toLowerCase().normalize("NFD").replace(/\p{Mn}+/gu, "")
  .replace(/\(\d{4}\)/g, " ").replace(/[^a-z0-9]+/g, " ").trim();

function score(title: string, q: string) {
  const t = norm(title);
  if (!t || !q) return 0;
  if (t === q) return 100;
  if (t.startsWith(`${q} `) || (t.startsWith(q) && q.length >= 4)) return 85 - Math.min(10, Math.floor((t.length - q.length) / 6));
  if (` ${t} `.includes(` ${q} `)) return 70;
  return 0;
}

export function bestHit(items: MediaItem[], query: string): MediaItem | null {
  const q = norm(query);
  if (q.length < 2) return null;
  let best: MediaItem | null = null, top = 0;
  for (const [index, item] of items.slice(0, 20).entries()) {
    const s = score(item.title, q) - index * 0.5; // TMDB-Reihenfolge (Beliebtheit) als Gleichstand-Entscheidung
    if (s >= 70 && s > top) { top = s; best = item; }
  }
  return best;
}

export function FiptvBestHit({ item, onOpen }: { item: MediaItem; onOpen: (item: MediaItem) => void }) {
  const image = item.backdrop || item.image;
  return <section className="fiptv-best-hit" aria-label="Bester Treffer">
    <button type="button" onClick={() => onOpen(item)}>
      <span className={`fiptv-best-art ${item.backdrop ? "is-wide" : ""}`}>{image ? <img src={image} alt="" /> : <em>{item.title.slice(0, 2)}</em>}</span>
      <span className="fiptv-best-text">
        <small>Bester Treffer · {item.mediaType === "tv" ? "Serie" : "Film"}</small>
        <strong>{item.title}</strong>
        {(item.year || item.overview) && <span className="fiptv-best-line">{[item.year, item.overview].filter(Boolean).join(" · ")}</span>}
        <span className="fiptv-best-action">▶ Details und Quellen</span>
      </span>
    </button>
  </section>;
}
