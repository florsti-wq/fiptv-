"use client";
// fIPTV (wie mtivi): Trailer-Mix – Stimmung wählen, Trailer laufen nacheinander (YouTube-Einbettung).
import { useEffect, useState } from "react";
import { tmdb } from "@/lib/tmdb";

const MOODS: Array<{ label: string; genres?: string; upcoming?: boolean }> = [
  { label: "Beliebt" }, { label: "Demnächst im Kino", upcoming: true }, { label: "Action", genres: "28" }, { label: "Spannung", genres: "53|80" },
  { label: "Gruselig", genres: "27" }, { label: "Zum Lachen", genres: "35" }, { label: "Gefühl", genres: "10749|18" }, { label: "Science-Fiction", genres: "878" },
  { label: "Fantasy & Abenteuer", genres: "14|12" }, { label: "Familie & Animation", genres: "10751|16" }, { label: "Dokumentarfilm", genres: "99" },
];
type Item = { id: number; title: string; year: string; overview: string; key: string; rating: number };
type Tm = { id: number; title?: string; release_date?: string; overview?: string; vote_average?: number };

export function TrailerMix({ onClose, onDetails }: { onClose: () => void; onDetails?: (id: number) => void }) {
  const [mood, setMood] = useState(-1);
  const [items, setItems] = useState<Item[]>([]);
  const [index, setIndex] = useState(0);
  const [loading, setLoading] = useState(false);
  useEffect(() => {
    if (mood < 0) return;
    let off = false;
    setItems([]); setIndex(0); setLoading(true);
    (async () => {
      const m = MOODS[mood];
      const today = new Date().toISOString().slice(0, 10);
      const later = new Date(Date.now() + 120 * 86_400_000).toISOString().slice(0, 10);
      const past = new Date(Date.now() - 3 * 365 * 86_400_000).toISOString().slice(0, 10);
      const pages = await Promise.all([1, 2].map((page) => tmdb<{ results: Tm[] }>("discover/movie", m.upcoming
        ? { language: "de-DE", page, sort_by: "popularity.desc", "primary_release_date.gte": today, "primary_release_date.lte": later }
        : { language: "de-DE", page, sort_by: "popularity.desc", "vote_count.gte": 200, with_genres: m.genres, "primary_release_date.gte": past }).catch(() => ({ results: [] as Tm[] }))));
      const list = pages.flatMap((p) => p.results).filter((x, i, a) => a.findIndex((y) => y.id === x.id) === i).sort(() => Math.random() - 0.5).slice(0, 30);
      for (const it of list) {
        if (off) return;
        const v = await tmdb<{ results: Array<{ site: string; type: string; key: string }> }>(`movie/${it.id}/videos`, { language: "de-DE" })
          .then((r) => r.results.length ? r : tmdb<{ results: Array<{ site: string; type: string; key: string }> }>(`movie/${it.id}/videos`, {})).catch(() => ({ results: [] }));
        const t = v.results.find((x) => x.site === "YouTube" && x.type === "Trailer") ?? v.results.find((x) => x.site === "YouTube");
        if (t && !off) setItems((prev) => [...prev, { id: it.id, title: it.title ?? "", year: (it.release_date ?? "").slice(0, 4), overview: it.overview ?? "", key: t.key, rating: it.vote_average ?? 0 }]);
      }
      if (!off) setLoading(false);
    })();
    return () => { off = true; };
  }, [mood]);
  const cur = items[index];
  return (
    <div className="trailer-mix" role="dialog" aria-label="Trailer-Mix">
      {mood < 0 ? (
        <div className="tm-moods">
          <h2>Trailer-Mix</h2>
          <p>Worauf hast du Lust? Danach laufen passende Trailer nacheinander.</p>
          <div>{MOODS.map((m, i) => <button key={m.label} type="button" onClick={() => setMood(i)} autoFocus={i === 0}>{m.label}</button>)}</div>
          <button type="button" className="tm-close" onClick={onClose}>Schließen</button>
        </div>
      ) : !cur ? (
        <div className="tm-moods"><p>{loading ? "Trailer werden gesucht …" : "Keine Trailer gefunden."}</p><button type="button" onClick={() => setMood(-1)}>Andere Stimmung</button></div>
      ) : (
        <>
          <iframe key={cur.key} src={`https://www.youtube-nocookie.com/embed/${cur.key}?autoplay=1&rel=0&hl=de`} title={cur.title}
            allow="autoplay; encrypted-media; picture-in-picture; fullscreen" allowFullScreen />
          <div className="tm-info">
            <small>{MOODS[mood].label.toUpperCase()} · {index + 1}/{items.length}</small>
            <h2>{cur.title}</h2>
            <span>{[cur.year, cur.rating ? `★ ${cur.rating.toFixed(1)}` : ""].filter(Boolean).join(" · ")}</span>
            <p>{cur.overview}</p>
            <div>
              <button type="button" className="tm-primary" onClick={() => setIndex((index + 1) % items.length)} autoFocus>Weiter ▶</button>
              {onDetails && <button type="button" onClick={() => onDetails(cur.id)}>Details</button>}
              <button type="button" onClick={() => setIndex((index - 1 + items.length) % items.length)}>◀ Zurück</button>
              <button type="button" onClick={() => setMood(-1)}>Andere Stimmung</button>
              <button type="button" onClick={onClose}>Schließen</button>
            </div>
          </div>
        </>
      )}
    </div>
  );
}
