"use client";
// fIPTV Sports-Hub im Stil von ARVIO 2.5 (Apache 2.0): Leiste mit Tag und Sportarten (Anzahl, live),
// Sprung-Chips, großes Spiel oben, Reihen mit Teamfarben-Karten. fIPTV-Besonderheiten bleiben:
// ESPN-Ergebnisse, Meine Teams, Quellen-Suche (Sender + Stremio), Spieldetails und alle Sport-Sendungen
// aus dem eigenen TV-Programm.
import { CalendarDays, Info, LayoutGrid, Pin, Play, Star, Tv } from "lucide-react";
import { useEffect, useMemo, useRef, useState } from "react";
import type { GameSources } from "@/lib/fiptvSportSources";
import { hubOf, leagueLabel, type SportMatch, type SportTeam } from "@/lib/fiptvSport";
import { followsLeague, sportVisible, togglePin, useSportPrefs } from "@/lib/fiptvSportPrefs";
import {
  HUB_SPORTS, hubChannelBadge, hubFallbackColor, hubNorm, hubSport, hubTeamCode, logoColor, readableOn,
  type HubSportKey, type SportGuideEvent
} from "@/lib/fiptvSportHub";
import type { IptvChannel } from "@/lib/types";

const SOON = 3 * 3600_000;
type Day = "y" | "t" | "m" | "l";
const DAYS: Array<[Day, string]> = [["y", "Gestern"], ["t", "Heute"], ["m", "Morgen"], ["l", "Weitere Tage"]];

interface Entry {
  id: string; game?: SportMatch; event?: SportGuideEvent; sport: HubSportKey; start: number; end: number;
  title: string; competition: string; home?: string; away?: string; homeLogo?: string; awayLogo?: string; rowKey: string;
}

const dayOff = (ms: number) => {
  const d = new Date(ms), t = new Date();
  return Math.round((Date.UTC(d.getFullYear(), d.getMonth(), d.getDate()) - Date.UTC(t.getFullYear(), t.getMonth(), t.getDate())) / 86_400_000);
};
const clock = (ms: number) => new Date(ms).toLocaleTimeString("de-DE", { hour: "2-digit", minute: "2-digit" });
const dayLabel = (ms: number) => {
  const o = dayOff(ms);
  return o === 0 ? "Heute" : o === 1 ? "Morgen" : o === -1 ? "Gestern" : new Date(ms).toLocaleDateString("de-DE", { weekday: "short", day: "2-digit", month: "2-digit" });
};
const countdown = (start: number, now: number) => {
  if (start <= now || start - now > SOON) return null;
  const min = Math.max(1, Math.floor((start - now) / 60_000));
  return min < 60 ? `in ${min} Min` : `in ${Math.floor(min / 60)} Std ${String(min % 60).padStart(2, "0")}`;
};

function entryOfGame(g: SportMatch): Entry {
  const start = Date.parse(g.date);
  return { id: "g" + g.id, game: g, sport: hubOf(g.league) as HubSportKey, start, end: start + 115 * 60_000, title: `${g.home.name} – ${g.away.name}`,
    competition: leagueLabel(g.league), home: g.home.name, away: g.away.name, homeLogo: g.home.logo, awayLogo: g.away.logo, rowKey: leagueLabel(g.league) };
}
function entryOfEvent(e: SportGuideEvent): Entry {
  const label = hubSport(e.sport).label;
  return { id: "e" + e.id, event: e, sport: e.sport, start: e.programme.startUtcMillis, end: e.programme.endUtcMillis, title: e.title,
    competition: label, home: e.home, away: e.away, rowKey: label };
}
const isLive = (e: Entry, now: number) => e.game ? e.game.state === "in" : now >= e.start && now < e.end;
const isDone = (e: Entry, now: number) => e.game ? e.game.state === "post" : e.end <= now;
const score = (e: Entry) => e.game && e.game.state !== "pre" ? `${e.game.home.score || "0"} : ${e.game.away.score || "0"}` : null;

export function SportHub({ games, events, eventsLoading, loading, sources, myTeams, toggle, onOpenGame, onOpenEvent, onPlay }: {
  games: SportMatch[]; events: SportGuideEvent[]; eventsLoading: boolean; loading: boolean; sources: Record<string, GameSources>;
  myTeams: SportTeam[]; toggle: (t: SportTeam) => void; onOpenGame: (m: SportMatch) => void; onOpenEvent: (e: SportGuideEvent) => void;
  onPlay: (c: IptvChannel) => void;
}) {
  const [now, setNow] = useState(Date.now());
  useEffect(() => { const t = window.setInterval(() => setNow(Date.now()), 30_000); return () => window.clearInterval(t); }, []);
  const [day, setDay] = useState<Day>("t");
  const [filter, setFilter] = useState<string>("all");
  const [focusId, setFocusId] = useState<string | null>(null);
  const rowRefs = useRef<Record<string, HTMLElement | null>>({});
  const prefs = useSportPrefs();

  const mineIds = useMemo(() => new Set(myTeams.map((t) => t.id)), [myTeams]);
  const mineWords = useMemo(() => myTeams.flatMap((t) => hubNorm(t.name).trim().split(" ").filter((w) => w.length >= 4)), [myTeams]);
  const isMine = (e: Entry) => e.game ? mineIds.has(e.game.home.id) || mineIds.has(e.game.away.id) || followsLeague(prefs, e.game.league) || !!prefs.pins[e.game.id]
    : mineWords.some((w) => hubNorm(e.title).includes(` ${w} `));

  const all = useMemo(() => [...games.map(entryOfGame), ...events.filter((e) => e.programme.endUtcMillis > now || dayOff(e.programme.startUtcMillis) < 0).map(entryOfEvent)]
    .filter((e) => sportVisible(prefs, e.sport)),
    [games, events, Math.floor(now / 60_000), prefs.hiddenSports.join(",")]); // eslint-disable-line react-hooks/exhaustive-deps
  const ofDay = all.filter((e) => {
    const off = dayOff(e.start), live = isLive(e, now);
    const ok = day === "y" ? off === -1 && !live : day === "t" ? off === 0 || live : day === "m" ? off === 1 && !live : off >= 2 && !live;
    return ok && (day === "y" || !!e.game || !isDone(e, now));
  });
  const shown = ofDay.filter((e) => filter === "all" ? true : filter === "mine" ? isMine(e) : e.sport === filter)
    .sort((a, b) => Number(isLive(b, now)) - Number(isLive(a, now)) || a.start - b.start);

  const rows: Array<{ id: string; title: string; list: Entry[]; live?: boolean }> = [];
  const live = shown.filter((e) => isLive(e, now));
  const soon = shown.filter((e) => !isLive(e, now) && !isDone(e, now) && e.start - now <= SOON);
  if (live.length) rows.push({ id: "live", title: "Live jetzt", list: live, live: true });
  if (soon.length) rows.push({ id: "soon", title: "Gleich", list: soon });
  const groups = new Map<string, Entry[]>();
  for (const e of shown) if (!isLive(e, now) && !isDone(e, now) && e.start - now > SOON) groups.set(e.rowKey, [...(groups.get(e.rowKey) ?? []), e]);
  [...groups.entries()].sort((a, b) => a[1][0].start - b[1][0].start).forEach(([k, v]) => rows.push({ id: "r:" + k, title: k, list: v }));
  const done = shown.filter((e) => isDone(e, now) && e.game).sort((a, b) => b.start - a.start);
  if (done.length) rows.push({ id: "done", title: "Ergebnisse", list: done });

  const hero = shown.find((e) => e.id === focusId) ?? rows[0]?.list[0];

  const sportCounts = new Map<HubSportKey, Entry[]>();
  for (const e of ofDay) sportCounts.set(e.sport, [...(sportCounts.get(e.sport) ?? []), e]);
  const filters = [
    { key: "all", label: "Alle", list: ofDay, icon: <LayoutGrid size={18} /> },
    { key: "mine", label: "Meine", list: ofDay.filter(isMine), icon: <Star size={18} /> },
    ...[...sportCounts.entries()].sort((a, b) => Number(b[0] === "FOOTBALL") - Number(a[0] === "FOOTBALL") || b[1].length - a[1].length)
      .map(([k, list]) => ({ key: k as string, label: hubSport(k).label, list, icon: <img className="hub-thumb" src={hubSport(k).image} alt="" /> })),
  ];

  const open = (e: Entry) => {
    if (e.game) onOpenGame(e.game);
    else if (e.event) { if (isLive(e, now) && e.event.channels[0]) onPlay(e.event.channels[0]); else onOpenEvent(e.event); }
  };
  const status = (e: Entry) => isLive(e, now) ? (e.game?.clock ? `LIVE · ${e.game.clock}` : "LIVE") : isDone(e, now) ? "Beendet"
    : (countdown(e.start, now)?.replace(/^i/, "I") ?? `${dayLabel(e.start)} · ${clock(e.start)}`);
  const channelNames = (e: Entry) => e.event ? e.event.channels.map((c) => hubChannelBadge(c.name))
    : (sources[e.game!.id]?.tv ?? []).map((t) => hubChannelBadge(t.channel.name));
  const progress = (e: Entry) => isLive(e, now) ? Math.min(1, Math.max(0.02, (now - e.start) / (e.end - e.start))) : 0;
  const loadingNote = loading && !all.length ? "Spiele werden geladen …" : eventsLoading ? "Durchsuche dein TV-Programm nach Sport …" : null;

  return (
    <div className="hub">
      <aside className="hub-rail">
        <div className="hub-rail-label">Tag</div>
        {DAYS.map(([k, label]) => (
          <button key={k} type="button" className={`hub-rail-item ${day === k ? "on" : ""}`} onClick={() => { setDay(k); setFocusId(null); }}>
            <i /><CalendarDays size={18} /><span><b>{label}</b></span>
          </button>
        ))}
        <div className="hub-rail-label">Sportarten</div>
        {filters.map((f) => {
          const lv = f.list.filter((e) => isLive(e, now)).length;
          return (
            <button key={f.key} type="button" className={`hub-rail-item ${filter === f.key ? "on" : ""}`} onClick={() => { setFilter(f.key); setFocusId(null); }}>
              <i />{f.icon}
              <span><b>{f.label}</b>{(f.list.length > 0 || lv > 0) && <small>{f.list.length} {f.list.length === 1 ? "Eintrag" : "Einträge"}{lv > 0 && <em> · {lv} live</em>}</small>}</span>
            </button>
          );
        })}
      </aside>
      <div className="hub-main">
        {rows.length > 0 && (
          <div className="hub-chips">
            <span className="hub-chips-label">Springen zu</span>
            {rows.map((r) => (
              <button key={r.id} type="button" className="hub-chip" onClick={() => rowRefs.current[r.id]?.scrollIntoView({ behavior: "smooth", block: "start" })}>
                {r.live && <i className="hub-dot" />}{r.title}<small>{r.list.length}</small>
              </button>
            ))}
          </div>
        )}
        {loadingNote && <div className="hub-note">{loadingNote}</div>}
        {hero ? (
          <section className="hub-hero">
            <div className="hub-hero-art">
              <Art e={hero} large />
              {isLive(hero, now) && <span className="hub-pill live hub-hero-live">● {status(hero)}</span>}
            </div>
            <div className="hub-hero-body">
              <div className="hub-hero-top"><span className="hub-comp">{hero.competition}</span><span className={isLive(hero, now) ? "hub-status live" : "hub-status"}>{status(hero)}</span></div>
              <h2>{hero.title}{score(hero) && <b> {score(hero)}</b>}</h2>
              <div className="hub-time">
                {hero.event ? `${dayLabel(hero.start)} · ${clock(hero.start)}–${clock(hero.end)}` : `${dayLabel(hero.start)} · ${clock(hero.start)} Uhr`}
                {hero.game && sources[hero.game.id] && (() => { const s = sources[hero.game.id]; return [s.tv.length ? ` · ${s.tv.length} Sender` : "", s.addons.length ? ` · ${s.addons.length} Stremio` : ""].join(""); })()}
              </div>
              {channelNames(hero).length > 0 && (
                <div className="hub-chans">Auf {channelNames(hero).slice(0, 3).map((n) => <span key={n}>{n}</span>)}{channelNames(hero).length > 3 && <em>+{channelNames(hero).length - 3}</em>}</div>
              )}
              <div className="hub-actions">
                {hero.game ? (
                  <>
                    {hero.game.state !== "post" && <button type="button" className="hub-btn hub-primary" onClick={() => onOpenGame(hero.game!)}><Play size={16} /> Ansehen{sources[hero.game.id] ? ` · ${sources[hero.game.id].tv.length + sources[hero.game.id].addons.length}` : ""}</button>}
                    <button type="button" className={`hub-btn ${hero.game.state === "post" ? "hub-primary" : ""}`} onClick={() => onOpenGame(hero.game!)}><Info size={16} /> Spieldetails</button>
                    {hero.game.state !== "post" && <button type="button" className={`hub-btn ${prefs.pins[hero.game.id] ? "active" : ""}`} onClick={() => togglePin(hero.game!)}><Pin size={16} /> {prefs.pins[hero.game.id] ? "Angeheftet" : "Anheften"}</button>}
                    {[hero.game.home, hero.game.away].map((side) => {
                      const on = mineIds.has(side.id);
                      return <button key={side.id} type="button" className={`hub-btn ${on ? "active" : ""}`}
                        onClick={() => toggle({ id: side.id, name: side.name, logo: side.logo, league: hero.game!.league })}>
                        <Star size={16} fill={on ? "currentColor" : "none"} /> {hubTeamCode(side.name)}</button>;
                    })}
                  </>
                ) : hero.event ? (
                  <>
                    {isLive(hero, now) && hero.event.channels[0] && <button type="button" className="hub-btn hub-primary" onClick={() => onPlay(hero.event!.channels[0])}><Play size={16} /> Ansehen</button>}
                    <button type="button" className={`hub-btn ${isLive(hero, now) ? "" : "hub-primary"}`} onClick={() => onOpenEvent(hero.event!)}><Tv size={16} /> Alle Sender · {hero.event.channels.length}</button>
                  </>
                ) : null}
              </div>
              {progress(hero) > 0 && <div className="hub-progress"><i style={{ width: `${progress(hero) * 100}%` }} /></div>}
            </div>
          </section>
        ) : !loadingNote && <div className="hub-note">{filter === "mine" ? "Keine Spiele deiner Teams an diesem Tag." : "Nichts gefunden an diesem Tag."}</div>}
        {rows.map((r) => (
          <section key={r.id} className="hub-row" ref={(el) => { rowRefs.current[r.id] = el; }}>
            <h3>{r.live && <i className="hub-dot" />}{r.title}<small>{r.list.length}</small></h3>
            <div className="hub-cards">
              {r.list.map((e) => {
                const followed = e.game && (mineIds.has(e.game.home.id) || mineIds.has(e.game.away.id));
                const badge = e.event?.channels[0] ? hubChannelBadge(e.event.channels[0].name)
                  : e.game && sources[e.game.id] ? (sources[e.game.id].tv[0] ? hubChannelBadge(sources[e.game.id].tv[0].channel.name) : sources[e.game.id].addons.length ? "Stremio" : null) : null;
                return (
                  <button key={r.id + e.id} type="button" className="hub-card" onClick={() => open(e)} onFocus={() => setFocusId(e.id)} onMouseEnter={() => setFocusId(e.id)}>
                    <div className="hub-card-art">
                      <Art e={e} />
                      <div className="hub-card-pills">
                        {isLive(e, now) ? <span className="hub-pill live">● {e.game?.clock ? `LIVE · ${e.game.clock}` : "LIVE"}</span>
                          : isDone(e, now) ? <span className="hub-pill">ENDE</span>
                          : <span className="hub-pill">{(countdown(e.start, now) ?? clock(e.start)).toUpperCase()}</span>}
                        {followed && <span className="hub-star">★</span>}
                        <span style={{ flex: 1 }} />
                        {badge && <span className="hub-pill ch">{badge}</span>}
                      </div>
                    </div>
                    <div className="hub-card-text">
                      <b>{e.title}</b>
                      <small>{e.competition}{!isLive(e, now) && !isDone(e, now) ? ` · ${dayLabel(e.start)} ${clock(e.start)}` : ""}{e.event && e.event.channels.length > 1 ? ` · ${e.event.channels.length} Sender` : ""}</small>
                    </div>
                  </button>
                );
              })}
            </div>
          </section>
        ))}
      </div>
    </div>
  );
}

function useTeamColor(name: string, logo?: string, avoid?: string) {
  const fallback = hubFallbackColor(name, avoid);
  const [c, setC] = useState<string | null>(null);
  useEffect(() => {
    let off = false;
    setC(null);
    if (logo) void logoColor(logo).then((x) => { if (!off) setC(x); });
    return () => { off = true; };
  }, [logo]);
  return c ?? fallback;
}

function Art({ e, large }: { e: Entry; large?: boolean }) {
  if (e.home && e.away) return <SplitArt e={e} large={large} />;
  const sport = hubSport(e.sport);
  const logo = e.event?.channels.find((c) => c.logo)?.logo;
  return (
    <div className={`hub-art img ${large ? "large" : ""}`} style={{ backgroundImage: `url(${sport.image})` }}>
      <span className="hub-art-sport">{sport.label}</span>
      {logo && <img className="hub-art-logo" src={logo} alt="" loading="lazy" />}
    </div>
  );
}

function SplitArt({ e, large }: { e: Entry; large?: boolean }) {
  const homeC = useTeamColor(e.home!, e.homeLogo);
  const awayC = useTeamColor(e.away!, e.awayLogo, hubFallbackColor(e.home!));
  const sc = score(e);
  return (
    <div className={`hub-art split ${large ? "large" : ""}`} style={{ ["--home" as string]: homeC, ["--away" as string]: awayC }}>
      <div className="hub-side home"><Side name={e.home!} logo={e.homeLogo} color={readableOn(homeC)} /></div>
      <div className="hub-side away"><Side name={e.away!} logo={e.awayLogo} color={readableOn(awayC)} /></div>
      {sc ? <span className="hub-score">{sc}</span> : <span className="hub-vs">VS</span>}
    </div>
  );
}

function Side({ name, logo, color }: { name: string; logo?: string; color: string }) {
  if (logo) return <img src={logo} alt={name} loading="lazy" />;
  return <span className="hub-code" style={{ color }}><b>{hubTeamCode(name)}</b><i style={{ background: color }} /><small>{name}</small></span>;
}

export { HUB_SPORTS };
