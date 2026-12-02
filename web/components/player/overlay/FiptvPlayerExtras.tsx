"use client";
// fIPTV (wie mtivi): Bild, Schlaf-Timer, an Fernseher senden (DLNA) und Spielinfos direkt im Player.
import { useEffect, useMemo, useState } from "react";
import { Check } from "lucide-react";
import { useAppPick } from "@/lib/store";
import { PICTURE_LABELS, cyclePicture, cycleSleep, extendSleep, pictureMode, setSleep, sleepLabel, sleepState, sleepWarning, subscribeExtras } from "@/lib/fiptvPlayerExtras";
import { LEAGUES, currentScoreboard, matchDetail, type MatchDetail, type SportMatch } from "@/lib/fiptvSport";
import { followsLeague, leagueEnabled, sportPrefs } from "@/lib/fiptvSportPrefs";
import { hubNorm } from "@/lib/fiptvSportHub";

type Dlna = { name: string; controlUrl: string };
type DesktopApi = { dlnaDiscover?: () => Promise<Dlna[]>; dlnaPlay?: (i: { controlUrl: string; url: string; title: string; mime: string }) => Promise<boolean>; dlnaStop?: (c: string) => Promise<boolean> };
const desktop = (): DesktopApi | null => (typeof window !== "undefined" && "fiptvDesktop" in window ? (window as unknown as { fiptvDesktop: DesktopApi }).fiptvDesktop : null);

export function FiptvPlayerExtrasRows({ streamUrl, title, liveTv }: { streamUrl: string; title: string; liveTv: boolean }) {
  const [, bump] = useState(0);
  useEffect(() => subscribeExtras(() => bump((v) => v + 1)), []);
  const { iptvSnapshot } = useAppPick("iptvSnapshot");
  const programme = useMemo(() => {
    if (!liveTv || !streamUrl) return null;
    const all = iptvSnapshot.allChannels?.length ? iptvSnapshot.allChannels : iptvSnapshot.channels;
    const ch = all.find((c) => c.streamUrl === streamUrl);
    return ch ? iptvSnapshot.nowNext?.[ch.id]?.now ?? null : null;
  }, [liveTv, streamUrl, iptvSnapshot]);
  const [dlna, setDlna] = useState<{ list: Dlna[] | null; status: string } | null>(null);
  const [matchOpen, setMatchOpen] = useState(false);
  const pm = pictureMode();
  const api = desktop();
  return (
    <>
      <p className="player-panel-section-title" style={{ margin: "14px 12px 4px", fontSize: 12, opacity: 0.7, textTransform: "uppercase", letterSpacing: 1 }}>Bild und mehr</p>
      <button type="button" className={`player-panel-row ${pm ? "is-active" : ""}`} onClick={cyclePicture}>
        <span className="player-row-icon">{pm ? <Check size={17} /> : ""}</span>
        <span><strong>Bildformat: {PICTURE_LABELS[pm]}</strong><em>Einpassen, Füllen (zuschneiden) oder Strecken</em></span>
      </button>
      <button type="button" className={`player-panel-row ${sleepLabel() !== "Aus" ? "is-active" : ""}`} onClick={cycleSleep}>
        <span className="player-row-icon">{sleepLabel() !== "Aus" ? <Check size={17} /> : ""}</span>
        <span><strong>Schlaf-Timer: {sleepLabel()}</strong><em>Eine Minute vorher kommt ein Hinweis mit „Weiterschauen“</em></span>
      </button>
      {api?.dlnaDiscover && streamUrl && (
        <button type="button" className="player-panel-row" onClick={async () => {
          setDlna({ list: null, status: "Suche Fernseher im Netzwerk …" });
          const list = await api.dlnaDiscover!().catch(() => [] as Dlna[]);
          setDlna({ list, status: list.length ? "Fernseher wählen:" : "Kein DLNA-Fernseher gefunden (Fernseher an, gleiches Netz, „Medien teilen“ aktiv?)." });
        }}>
          <span className="player-row-icon" />
          <span><strong>Auf Fernseher streamen (DLNA)</strong><em>Smart-TVs im Heimnetz (Samsung, LG, Sony …)</em></span>
        </button>
      )}
      {dlna && (
        <div style={{ margin: "4px 12px 8px", fontSize: 13 }}>
          <div style={{ opacity: 0.8, marginBottom: 6 }}>{dlna.status}</div>
          {dlna.list?.map((d) => (
            <button key={d.controlUrl} type="button" className="player-panel-row" onClick={async () => {
              setDlna({ ...dlna, status: `Sende an ${d.name} …` });
              try {
                await api!.dlnaPlay!({ controlUrl: d.controlUrl, url: streamUrl, title, mime: /\.m3u8/i.test(streamUrl) ? "application/x-mpegURL" : liveTv ? "video/mp2t" : "video/mp4" });
                document.querySelectorAll("video").forEach((v) => v.pause());
                setDlna({ ...dlna, status: `Läuft auf ${d.name}.` });
              } catch (e) { setDlna({ ...dlna, status: `Fehler: ${e instanceof Error ? e.message : "Fernseher lehnt ab"}` }); }
            }}><span className="player-row-icon" /><span><strong>{d.name}</strong></span></button>
          ))}
        </div>
      )}
      {programme && (
        <button type="button" className="player-panel-row" onClick={() => setMatchOpen(true)}>
          <span className="player-row-icon" />
          <span><strong>Spielinfos anzeigen</strong><em>Stand, Ereignisse und Statistik zu „{programme.title}“</em></span>
        </button>
      )}
      {matchOpen && programme && <MatchInfo title={programme.title} start={programme.startUtcMillis} onClose={() => setMatchOpen(false)} />}
    </>
  );
}

async function findMatch(title: string, at: number): Promise<SportMatch | null> {
  const p = sportPrefs();
  const leagues = LEAGUES.filter((l) => leagueEnabled(p, l) || followsLeague(p, l.id));
  const lists = await Promise.allSettled(leagues.map((l) => currentScoreboard(l.id)));
  const t = hubNorm(title);
  const words = (n: string) => hubNorm(n).trim().split(" ").filter((w) => w.length >= 4);
  let best: SportMatch | null = null, bestScore = 0;
  for (const r of lists) {
    if (r.status !== "fulfilled") continue;
    for (const g of r.value) {
      if (Math.abs(Date.parse(g.date) - at) > 4 * 3600_000 && g.state !== "in") continue;
      const score = Number(words(g.home.name).some((w) => t.includes(` ${w} `))) + Number(words(g.away.name).some((w) => t.includes(` ${w} `)));
      if (score > bestScore) { best = g; bestScore = score; }
    }
  }
  return best;
}

function MatchInfo({ title, start, onClose }: { title: string; start: number; onClose: () => void }) {
  const [m, setM] = useState<SportMatch | null | undefined>(undefined);
  const [d, setD] = useState<MatchDetail | null>(null);
  useEffect(() => {
    let off = false; let timer = 0;
    void findMatch(title, start).then((g) => {
      if (off) return; setM(g);
      if (!g) return;
      const load = () => matchDetail(g.id, g.league).then((x) => { if (!off) setD(x); }).catch(() => {});
      void load(); timer = window.setInterval(load, 30_000);
    });
    return () => { off = true; window.clearInterval(timer); };
  }, [title, start]);
  const g = d?.match ?? m;
  return (
    <div style={{ margin: "6px 12px 10px", padding: 12, borderRadius: 12, background: "rgba(255,255,255,.06)", fontSize: 13 }}>
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 6 }}>
        <strong>Spielinfos</strong><button type="button" className="player-panel-retry" onClick={onClose}>Schließen</button>
      </div>
      {m === undefined ? <div style={{ opacity: 0.7 }}>Suche das Spiel …</div>
        : !g ? <div style={{ opacity: 0.7 }}>Kein Spiel mit Ergebnissen gefunden.</div>
        : <>
          <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 8, margin: "6px 0" }}>
            <span style={{ flex: 1, textAlign: "right" }}>{g.home.name}</span>
            <b style={{ fontSize: 22 }}>{g.home.score || "-"} : {g.away.score || "-"}</b>
            <span style={{ flex: 1 }}>{g.away.name}</span>
          </div>
          <div style={{ textAlign: "center", opacity: 0.7, marginBottom: 6 }}>{g.state === "in" ? g.clock || "LIVE" : g.state === "post" ? "Beendet" : new Date(g.date).toLocaleTimeString("de-DE", { hour: "2-digit", minute: "2-digit" })}</div>
          {d?.events.slice().reverse().map((e, i) => (
            <div key={i} style={{ display: "flex", gap: 8, padding: "3px 0", textAlign: e.teamId === g.away.id ? "right" : "left" }}>
              <span style={{ opacity: 0.6, width: 40 }}>{e.minute}</span><span style={{ flex: 1 }}>{e.text || e.player}</span>
            </div>
          ))}
          {d?.stats.slice(0, 8).map((s) => (
            <div key={s.label} style={{ display: "flex", padding: "2px 0" }}><b style={{ width: 50 }}>{s.home}</b><span style={{ flex: 1, textAlign: "center", opacity: 0.6 }}>{s.label}</span><b style={{ width: 50, textAlign: "right" }}>{s.away}</b></div>
          ))}
        </>}
    </div>
  );
}

/** Hinweis eine Minute vor Ablauf des Schlaf-Timers */
export function FiptvSleepWarning() {
  const [, bump] = useState(0);
  const [now, setNow] = useState(Date.now());
  useEffect(() => subscribeExtras(() => bump((v) => v + 1)), []);
  useEffect(() => { const t = window.setInterval(() => setNow(Date.now()), 1000); return () => window.clearInterval(t); }, []);
  if (!sleepWarning) return null;
  const left = Math.max(0, Math.round((sleepState().endsAt - now) / 1000));
  return (
    <div className="fiptv-sleep-warning" role="alertdialog">
      <b>Schlaf-Timer</b>
      <span>Die Wiedergabe endet in {left} Sekunden.</span>
      <div>
        <button type="button" className="primary-choice" onClick={extendSleep} autoFocus>Weiterschauen (+30 Min.)</button>
        <button type="button" onClick={() => setSleep(0)}>Timer aus</button>
      </div>
    </div>
  );
}
