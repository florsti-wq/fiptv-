"use client";
// fIPTV: Startseite im TV-Reiter (wie Fire TV FiptvTvStart.kt, Idee aus Haven):
// laufende Sendung groß, „Startet gleich“, Favoriten, „Was läuft, nach Art“ (ohne Sport – dafür gibt es den Sports-Hub).
import { useEffect, useMemo, useState } from "react";
import type { IptvChannel, IptvNowNext, IptvProgram } from "@/lib/types";

type Now = { channel: IptvChannel; now?: IptvProgram; next?: IptvProgram };
type Soon = { channel: IptvChannel; program: IptvProgram };
const KINDS: Array<[string, string, RegExp]> = [
  ["movies", "Filme", /movie|cinema|film|kino/i],
  ["series", "Serien", /series|serie|show/i],
  ["kids", "Kinder", /kids|kinder|cartoon|child|family|disney|nick|kika|junior/i],
  ["news", "Nachrichten", /news|nachricht|cnn|n-tv|ntv|welt|tagesschau/i],
  ["docs", "Dokus", /doc|doku|history|discovery|nat ?geo|planet|animal/i],
  ["music", "Musik", /music|musik|mtv|hits/i],
];
const SPORT = /sport|espn|uefa|dazn|eurosport|sky sport/i;
const hm = (ms: number) => new Date(ms).toLocaleTimeString("de-DE", { hour: "2-digit", minute: "2-digit" });
const nowOf = (g: IptvNowNext | undefined, t: number) =>
  [g?.now, ...(g?.upcoming ?? []), g?.next].find((p) => p && t >= p.startUtcMillis && t < p.endUtcMillis);
const nextOf = (g: IptvNowNext | undefined, t: number) =>
  [g?.next, g?.later, ...(g?.upcoming ?? [])].filter((p): p is IptvProgram => Boolean(p && p.startUtcMillis > t)).sort((a, b) => a.startUtcMillis - b.startUtcMillis)[0];
const kindOf = (c: IptvChannel) => {
  const text = `${c.group ?? ""} ${c.name}`;
  if (SPORT.test(text)) return null;
  return KINDS.find(([, , re]) => re.test(text))?.[0] ?? "general";
};

export function TvStart({ channels, favorites, nowNext, lastChannelId, loadGuide, onPlay, onOpenGuide, onToggleFavorite }: {
  channels: IptvChannel[]; favorites: IptvChannel[]; nowNext: Record<string, IptvNowNext>; lastChannelId: string | null;
  loadGuide: (channels: IptvChannel[]) => Promise<void>; onPlay: (c: IptvChannel) => void; onOpenGuide: (category: string) => void; onToggleFavorite: (id: string) => void;
}) {
  const [clock, setClock] = useState(() => Date.now());
  useEffect(() => { const id = window.setInterval(() => setClock(Date.now()), 30_000); return () => window.clearInterval(id); }, []);
  const [openKind, setOpenKind] = useState<string | null>(null);
  const [allSoon, setAllSoon] = useState(false);

  // Programmdaten für eine überschaubare Auswahl laden: Favoriten, zuletzt gesehen, je Art bis zu 20 Sender
  const sample = useMemo(() => {
    const byKind = new Map<string, IptvChannel[]>();
    for (const c of channels) { const k = kindOf(c); if (!k) continue; const list = byKind.get(k) ?? []; if (list.length < 20) { list.push(c); byKind.set(k, list); } }
    const last = channels.find((c) => c.id === lastChannelId);
    const seen = new Set<string>();
    return [...(last ? [last] : []), ...favorites, ...[...byKind.values()].flat()].filter((c) => !seen.has(c.id) && seen.add(c.id)).slice(0, 180);
  }, [channels, favorites, lastChannelId]);
  useEffect(() => { void loadGuide(sample); }, [sample]); // eslint-disable-line react-hooks/exhaustive-deps

  const data = useMemo(() => {
    const t = clock;
    const favIds = new Set(favorites.map((c) => c.id));
    const tvNow = (c: IptvChannel): Now => ({ channel: c, now: nowOf(nowNext[c.id], t), next: nextOf(nowNext[c.id], t) });
    const heroChannel = sample.find((c) => c.id === lastChannelId) ?? favorites.find((c) => nowOf(nowNext[c.id], t)) ?? sample.find((c) => nowOf(nowNext[c.id], t));
    const soonAll: Soon[] = [];
    for (const c of sample) { const p = nextOf(nowNext[c.id], t); if (p && p.startUtcMillis - t <= 3_600_000) soonAll.push({ channel: c, program: p }); }
    const seen = new Set<string>();
    const soon = soonAll.sort((a, b) => Number(!favIds.has(a.channel.id)) - Number(!favIds.has(b.channel.id)) || a.program.startUtcMillis - b.program.startUtcMillis)
      .filter((s) => { const k = `${s.program.title.toLowerCase()}|${s.program.startUtcMillis}`; if (seen.has(k)) return false; seen.add(k); return true; });
    const live = sample.map(tvNow).filter((n) => n.now);
    const kinds = [...KINDS.map(([id, label]) => [id, label] as const), ["general", "Unterhaltung"] as const]
      .map(([id, label]) => ({ id, label, items: live.filter((n) => kindOf(n.channel) === id) }))
      .filter((k) => k.items.length);
    return { hero: heroChannel ? tvNow(heroChannel) : null, soon, favorites: favorites.map(tvNow), kinds, live: live.length };
  }, [sample, favorites, nowNext, lastChannelId, clock]);

  const progress = (p: IptvProgram) => Math.max(0, Math.min(100, ((clock - p.startUtcMillis) / Math.max(1, p.endUtcMillis - p.startUtcMillis)) * 100));
  const kind = data.kinds.find((k) => k.id === openKind);
  const soonRow = (s: Soon) => <button key={s.channel.id + s.program.startUtcMillis} type="button" className="tvs-row" onClick={() => onPlay(s.channel)}>
    <i className="tvs-mark" /><span className="tvs-logo">{s.channel.logo ? <img src={s.channel.logo} alt="" /> : s.channel.name.slice(0, 10)}</span>
    <span className="tvs-text"><strong>{s.program.title}</strong><small><b>{hm(s.program.startUtcMillis)}</b> · {s.channel.name}</small></span>
    <em>in {Math.max(0, Math.round((s.program.startUtcMillis - clock) / 60_000))} Min.</em>
  </button>;
  const nowRow = (n: Now) => <button key={n.channel.id} type="button" className="tvs-row" onClick={() => onPlay(n.channel)}>
    <span className="tvs-logo">{n.channel.logo ? <img src={n.channel.logo} alt="" /> : n.channel.name.slice(0, 10)}</span>
    <span className="tvs-text"><strong>{n.now?.title ?? "–"}</strong><small>{n.channel.name}</small></span>
    {n.now && <span className="tvs-bar"><i style={{ width: `${progress(n.now)}%` }} /></span>}
  </button>;

  return <div className="tv-start">
    <nav className="tvs-tabs">
      <button type="button" className="is-active" onClick={() => { setOpenKind(null); setAllSoon(false); }}>Startseite</button>
      <button type="button" onClick={() => onOpenGuide("all")}>Programmführer</button>
      {favorites.length > 0 && <button type="button" onClick={() => onOpenGuide("favorites")}>Favoriten</button>}
    </nav>
    {kind ? <section><h2>{kind.label} · läuft gerade <small>{kind.items.length} Sender</small></h2><div className="tvs-list">{kind.items.map(nowRow)}</div></section>
      : allSoon ? <section><h2>Startet gleich <small>{data.soon.length} in der nächsten Stunde</small></h2><div className="tvs-list">{data.soon.map(soonRow)}</div></section>
      : <>
        {data.hero && <section className="tvs-hero">
          <div className="tvs-hero-text">
            <h1>{data.hero.now?.title ?? data.hero.channel.name}</h1>
            <p className="tvs-meta">{data.hero.channel.name}{data.hero.now && <> · {hm(data.hero.now.startUtcMillis)} bis {hm(data.hero.now.endUtcMillis)}
              <span className="tvs-bar"><i style={{ width: `${progress(data.hero.now)}%` }} /></span><b>noch {Math.max(0, Math.round((data.hero.now.endUtcMillis - clock) / 60_000))} Min.</b></>}</p>
            {data.hero.now?.description && <p className="tvs-desc">{data.hero.now.description}</p>}
            {data.hero.next && <p className="tvs-next">Als Nächstes {hm(data.hero.next.startUtcMillis)} {data.hero.next.title}</p>}
            <div className="tvs-actions">
              <button type="button" className="tvs-primary" onClick={() => onPlay(data.hero!.channel)}>▶ Ansehen</button>
              <button type="button" onClick={() => onToggleFavorite(data.hero!.channel.id)}>{favorites.some((f) => f.id === data.hero!.channel.id) ? "★ Favorit entfernen" : "☆ Favorit hinzufügen"}</button>
            </div>
          </div>
          <div className="tvs-hero-art">{data.hero.now?.artworkUrl ? <img src={data.hero.now.artworkUrl} alt="" /> : data.hero.channel.logo ? <img className="is-logo" src={data.hero.channel.logo} alt="" /> : null}
            <span><i />Live · {data.hero.channel.name}</span></div>
        </section>}
        {data.soon.length > 0 && <section><h2>Startet gleich <small>{Math.min(4, data.soon.length)} von {data.soon.length}</small>
          {data.soon.length > 4 && <button type="button" className="tvs-more" onClick={() => setAllSoon(true)}>Alle anzeigen ›</button>}</h2>
          <div className="tvs-list">{data.soon.slice(0, 4).map(soonRow)}</div></section>}
        <section><h2>Favoriten</h2>
          {data.favorites.length ? <div className="tvs-favs">{data.favorites.map((f) => <button key={f.channel.id} type="button" className="tvs-fav" onClick={() => onPlay(f.channel)}>
            <span className="tvs-logo">{f.channel.logo ? <img src={f.channel.logo} alt="" /> : f.channel.name.slice(0, 10)}</span>
            <strong>{f.now?.title ?? f.channel.name}</strong>{f.now && <span className="tvs-bar"><i style={{ width: `${progress(f.now)}%` }} /></span>}
          </button>)}</div> : <p className="tvs-empty">☆ Sender zu Favoriten hinzufügen: oben „Favorit hinzufügen“ oder im Programmführer per Rechtsklick.</p>}
        </section>
        {data.kinds.length > 0 && <section><h2>Was läuft, nach Art <small>{data.live} laufen gerade</small></h2>
          <div className="tvs-kinds">{data.kinds.map((k) => { const art = k.items.find((n) => n.now?.artworkUrl)?.now?.artworkUrl; return <button key={k.id} type="button" className="tvs-kind" onClick={() => setOpenKind(k.id)}
            style={art ? { backgroundImage: `linear-gradient(transparent, rgba(0,0,0,.85)), url("${art}")` } : undefined}>
            <strong>{k.label}</strong><small>{k.items[0]?.now?.title}</small><em>{k.items.length} Sender</em></button>; })}</div></section>}
      </>}
  </div>;
}
