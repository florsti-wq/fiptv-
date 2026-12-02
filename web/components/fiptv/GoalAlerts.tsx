"use client";
// fIPTV: Tor-Hinweise für gefolgte Teams (wie am Fire TV) – Tor, VAR, Anpfiff, Abpfiff als kurzer
// Hinweis oben rechts, auch während ein Film oder Sender läuft.
import "./goalAlerts.css";

import { useEffect, useRef, useState } from "react";
import { useAppPick } from "@/lib/store";
import { kidsLevelOf } from "@/lib/kids";
import { FiptvIcon } from "./FiptvIcon";
import { currentScoreboard, decodeTeams, leagueLabel, matchDetail, sportOf, teamMatches, type SportMatch } from "@/lib/fiptvSport";
import { sportPrefs, unpin, useSportPrefs } from "@/lib/fiptvSportPrefs";

const KEY = "fiptv.goalAlerts";
export const goalAlertsEnabled = () => { try { return localStorage.getItem(KEY) !== "off"; } catch { return true; } };

type Alert = { key: string; title: string; match: SportMatch; line: string; mine: boolean };

export function GoalAlertToggle() {
  const [on, setOn] = useState(true);
  useEffect(() => setOn(goalAlertsEnabled()), []);
  return (
    <div className="sp-head" style={{ marginBottom: 8 }}>
      <button type="button" className={`sp-btn ${on ? "on" : ""}`} onClick={() => {
        const next = !on; setOn(next);
        try { localStorage.setItem(KEY, next ? "on" : "off"); } catch { /* egal */ }
      }}><FiptvIcon name="Bell" size={16} /> {on ? "Tor-Hinweise: an" : "Tor-Hinweise: aus"}</button>
      <small style={{ opacity: 0.65 }}>Tore, Anpfiff und Abpfiff deiner Teams als kurzer Hinweis – auch während du etwas anderes schaust.</small>
    </div>
  );
}

export function GoalAlerts() {
  const { settings, activeProfile } = useAppPick("settings", "activeProfile");
  const teamsJson = settings.fiptvSportTeamsJson;
  const kids = Boolean(kidsLevelOf(activeProfile));
  const [alert, setAlert] = useState<Alert | null>(null);
  const queue = useRef<Alert[]>([]);
  const prefs = useSportPrefs();
  const pinKey = Object.keys(prefs.pins).sort().join(",");
  const [pinned, setPinned] = useState<SportMatch[]>([]);

  useEffect(() => {
    if (kids) return;
    let stopped = false;
    let timer = 0;
    let schedule: SportMatch[] = [];
    let scheduleAt = 0;
    let scheduleKey = "";
    const known = new Map<string, { h: number; a: number; state: string }>();

    const reminded = new Set<string>();
    let pinnedNow: SportMatch[] = [];
    const tick = async (): Promise<number> => {
      const alertsOn = goalAlertsEnabled();
      const p = sportPrefs();
      const followed = alertsOn ? decodeTeams(teamsJson) : [];
      const pins = p.pins;
      if (!followed.length && !Object.keys(pins).length) { setPinned([]); return 5 * 60_000; }
      const ids = new Set(followed.map((t) => t.id));
      const now = Date.now();
      const key = [...ids].sort().join(",");
      if (key !== scheduleKey || now - scheduleAt > 30 * 60_000) {
        const lists = await Promise.allSettled(followed.map((t) => teamMatches(t)));
        const seen = new Set<string>();
        schedule = lists.flatMap((r) => (r.status === "fulfilled" ? r.value : []))
          .filter((m) => { const t = Date.parse(m.date); return t > now - 4 * 3600_000 && t < now + 36 * 3600_000; })
          .filter((m) => (seen.has(m.id) ? false : (seen.add(m.id), true)));
        scheduleAt = now; scheduleKey = key;
      }
      // Erinnerung vor Anpfiff (gefolgte Teams, angeheftete Spiele)
      if (p.kickoffLead > 0) {
        for (const m of [...schedule, ...pinnedNow]) {
          const t = Date.parse(m.date);
          if (m.state === "pre" && t - now >= 0 && t - now <= p.kickoffLead * 60_000 && !reminded.has(m.id)) {
            reminded.add(m.id);
            queue.current.push({ key: `${m.id}:soon`, title: `Gleich geht's los – in ${Math.max(1, Math.round((t - now) / 60_000))} Min.`, match: m,
              line: `${leagueLabel(m.league)} · ${new Date(t).toLocaleTimeString("de-DE", { hour: "2-digit", minute: "2-digit" })} Uhr`, mine: ids.has(m.home.id) || ids.has(m.away.id) });
          }
        }
      }
      const active = schedule.filter((m) => { const t = Date.parse(m.date); return m.state === "in" || (m.state !== "post" && now > t - 10 * 60_000 && now < t + 150 * 60_000); });
      const leagues = [...new Set([...active.map((m) => m.league), ...Object.values(pins)])];
      if (!leagues.length) {
        const next = schedule.filter((m) => m.state === "pre" && Date.parse(m.date) > now).map((m) => Date.parse(m.date)).sort((a, b) => a - b)[0];
        return next ? Math.min(15 * 60_000, Math.max(60_000, next - now - Math.max(10, p.kickoffLead) * 60_000)) : 15 * 60_000;
      }
      const seenPins: SportMatch[] = [];
      for (const league of leagues) {
        const games = await currentScoreboard(league).catch(() => [] as SportMatch[]);
        const goalSport = sportOf(league) === "soccer" || sportOf(league) === "hockey";
        for (const g of games) {
          const isPinned = Boolean(pins[g.id]);
          if (isPinned) seenPins.push(g);
          if (!ids.has(g.home.id) && !ids.has(g.away.id) && !isPinned) continue;
          const h = Number(g.home.score) || 0, a = Number(g.away.score) || 0;
          const before = known.get(g.id);
          known.set(g.id, { h, a, state: g.state });
          schedule = schedule.map((m) => (m.id === g.id ? g : m));
          if (!before || !alertsOn) continue;
          if (goalSport && (h > before.h || a > before.a)) {
            const side = h > before.h ? g.home : g.away;
            let line = g.clock;
            try {
              const d = await matchDetail(g.id, league);
              const goal = [...d.events].reverse().find((e) => /goal/i.test(e.type) && e.teamId === side.id);
              if (goal) line = `${goal.player || goal.text} (${goal.minute})`;
            } catch { /* ohne Torschütze */ }
            queue.current.push({ key: `${g.id}:${h}:${a}`, title: `TOR für ${side.name}!`, match: g, line, mine: ids.has(side.id) });
          } else if (goalSport && (h < before.h || a < before.a)) {
            queue.current.push({ key: `${g.id}:var:${h}:${a}`, title: "Tor zurückgenommen (VAR)", match: g, line: g.clock, mine: false });
          }
          const soccer = sportOf(league) === "soccer";
          if (before.state !== "post" && g.state === "post") queue.current.push({ key: `${g.id}:end`, title: soccer ? "Abpfiff" : "Spielende", match: g, line: "", mine: false });
          else if (before.state === "pre" && g.state === "in") queue.current.push({ key: `${g.id}:start`, title: soccer ? "Anpfiff" : "Spielbeginn", match: g, line: "", mine: false });
        }
      }
      const missing = new Set(Object.keys(pins).filter((id) => !seenPins.some((g) => g.id === id)));
      pinnedNow = [...seenPins, ...pinnedNow.filter((m) => missing.has(m.id))];
      pinnedNow.filter((m) => m.state === "post" && now - Date.parse(m.date) > 5 * 3600_000).forEach((m) => unpin(m.id));
      setPinned(pinnedNow);
      return pinnedNow.some((m) => m.state === "in") || active.length ? 40_000 : 3 * 60_000;
    };

    const loop = async () => {
      if (stopped) return;
      const wait = await tick().catch(() => 120_000);
      if (!stopped) timer = window.setTimeout(loop, wait);
    };
    timer = window.setTimeout(loop, pinKey ? 500 : 15_000);
    return () => { stopped = true; window.clearTimeout(timer); };
  }, [teamsJson, kids, pinKey]);

  // Warteschlange nacheinander anzeigen (je 9 Sekunden)
  useEffect(() => {
    const t = window.setInterval(() => {
      setAlert((current) => current ?? queue.current.shift() ?? null);
    }, 1_000);
    return () => window.clearInterval(t);
  }, []);
  useEffect(() => {
    if (!alert) return;
    const t = window.setTimeout(() => setAlert(null), 9_000);
    return () => window.clearTimeout(t);
  }, [alert]);

  const pins = pinned.filter((m) => prefs.pins[m.id]);
  const bar = pins.length > 0 && !kids ? (
    <div className="pinned-scores">
      {pins.map((m) => (
        <span key={m.id} className={m.state === "in" ? "live" : ""} title="Angeheftetes Spiel">
          {m.home.logo && <img src={m.home.logo} alt="" />}<b>{m.home.score || "-"} : {m.away.score || "-"}</b>{m.away.logo && <img src={m.away.logo} alt="" />}
          <small>{m.state === "in" ? (m.clock || "LIVE") : m.state === "post" ? "Ende" : new Date(m.date).toLocaleTimeString("de-DE", { hour: "2-digit", minute: "2-digit" })}</small>
          <button type="button" aria-label="Lösen" onClick={() => unpin(m.id)}>×</button>
        </span>
      ))}
    </div>
  ) : null;
  if (!alert) return bar;
  const m = alert.match;
  return (
    <>{bar}<div className={`goal-alert ${alert.mine ? "mine" : ""}`} role="status" onClick={() => setAlert(null)}>
      <b className="goal-title"><FiptvIcon name={alert.title.startsWith("TOR") ? "Goal" : "Football"} size={20} /> {alert.title}</b>
      <div className="goal-score">
        {m.home.logo && <img src={m.home.logo} alt="" />}
        <span>{m.home.name} <b>{m.home.score || "0"} : {m.away.score || "0"}</b> {m.away.name}</span>
        {m.away.logo && <img src={m.away.logo} alt="" />}
      </div>
      {alert.line && <small>{alert.line}</small>}
    </div></>
  );
}
