"use client";
// fIPTV Sport wie mtivi: Spielzentrale (Abschnitte, direkter Vergleich, Schiedsrichter, Wetter, Tabelle,
// beste Spieler, Highlights), Golf-Rangliste, UFC-Kampfabende und „Sport anpassen“.
import { Loader2, Pin, Star } from "lucide-react";
import { useEffect, useState } from "react";
import { LEAGUES, LEAGUE_GROUPS, leagueInfo, type MatchDetail, type SportMatch } from "@/lib/fiptvSport";
import { golf, ufcNights, type FightNight, type GolfTournament } from "@/lib/fiptvMoreSports";
import { HUB_SPORTS } from "@/lib/fiptvSportHub";
import {
  cycleLanguage, cycleLead, followsLeague, languageLabel, leagueEnabled, sportVisible, toggleFollowLeague, toggleLeague, togglePin,
  toggleQuality, toggleSport, useSportPrefs
} from "@/lib/fiptvSportPrefs";
import { goalAlertsEnabled } from "@/components/fiptv/GoalAlerts";

const day = (ms: number) => (ms ? new Date(ms).toLocaleDateString("de-DE", { weekday: "short", day: "2-digit", month: "2-digit" }) : "");
const clock = (ms: number) => (ms ? new Date(ms).toLocaleTimeString("de-DE", { hour: "2-digit", minute: "2-digit" }) : "");

/** Zusätze unter der Spielseite */
export function MatchCentre({ d, m }: { d: MatchDetail; m: SportMatch }) {
  const prefs = useSportPrefs();
  const lg = leagueInfo(m.league);
  const info: Array<[string, string]> = [];
  const venue = [m.venue, d.city].filter(Boolean).join(", ");
  if (venue) info.push(["Stadion", venue]);
  if (d.weather) info.push(["Wetter", d.weather]);
  if (d.attendance) info.push(["Zuschauer", d.attendance]);
  [m.home, m.away].forEach((side) => { const c = d.lineups.find((l) => l.teamId === side.id)?.coach; if (c) info.push([`Trainer ${side.name}`, c]); });
  d.officials.slice(0, 5).forEach((o) => info.push([o.role, o.name]));
  const q = encodeURIComponent(`${m.home.alt?.[1] ?? m.home.name} ${m.away.alt?.[1] ?? m.away.name} highlights`);
  return (
    <>
      <div className="sp-actions">
        {m.state !== "post" && <button type="button" className={`sp-btn ${prefs.pins[m.id] ? "on" : ""}`} onClick={() => togglePin(m)}><Pin size={16} /> {prefs.pins[m.id] ? "Angeheftet" : "Spielstand anheften"}</button>}
        {lg && <button type="button" className={`sp-btn ${followsLeague(prefs, lg.id) ? "on" : ""}`} onClick={() => toggleFollowLeague(lg)}><Star size={16} /> {followsLeague(prefs, lg.id) ? `Folge ${lg.label}` : `${lg.label} folgen`}</button>}
        {m.state === "post" && <a className="sp-btn" href={`https://www.youtube.com/results?search_query=${q}`} target="_blank" rel="noopener noreferrer">Highlights auf YouTube</a>}
      </div>
      {d.periods.length > 0 && (
        <section className="sp-section"><h2>Spielstand nach Abschnitten</h2>
          {d.periods.map((p) => <div key={p.label} className="sp-stat"><div className="sp-stat-top"><b>{p.home}</b><span>{p.label}</span><b>{p.away}</b></div></div>)}
        </section>
      )}
      {d.leaders.length > 0 && (
        <section className="sp-section"><h2>Beste Spieler</h2>
          <div className="sp-kv">{d.leaders.map((l, i) => (
            <div key={i}><span>{(l.teamId === m.away.id ? m.away : m.home).name} · {l.category}</span><b>{l.player} <small>{l.value}</small></b></div>
          ))}</div>
        </section>
      )}
      {info.length > 0 && (
        <section className="sp-section"><h2>Spielinfos</h2>
          <div className="sp-kv">{info.map(([k, v], i) => <div key={i}><span>{k}</span><b>{v}</b></div>)}</div>
        </section>
      )}
      {d.h2h.length > 0 && (
        <section className="sp-section"><h2>Direkter Vergleich – letzte Duelle</h2>
          <div className="sp-kv">{d.h2h.map((g) => (
            <div key={g.id}><span>{g.date ? new Date(g.date).toLocaleDateString("de-DE") : ""} · {g.competition}</span><b>{g.home} {g.homeScore} : {g.awayScore} {g.away}</b></div>
          ))}</div>
        </section>
      )}
      {d.table.length >= 3 && (
        <section className="sp-section"><h2>Tabelle</h2>
          <table className="sp-table"><thead><tr><th>#</th><th>Team</th><th>Sp</th><th>S</th><th>U</th><th>N</th><th>Pkt</th></tr></thead>
            <tbody>{d.table.map((r) => (
              <tr key={r.team.id} className={r.team.id === m.home.id || r.team.id === m.away.id ? "mine" : ""}>
                <td>{r.rank}</td><td className="team">{r.team.logo && <img src={r.team.logo} alt="" width={20} height={20} />} {r.team.name}</td>
                <td>{r.played}</td><td>{r.wins}</td><td>{r.draws}</td><td>{r.losses}</td><td><b>{r.points}</b></td>
              </tr>
            ))}</tbody>
          </table>
        </section>
      )}
    </>
  );
}

function useLoad<T>(load: () => Promise<T>, deps: unknown[]) {
  const [state, set] = useState<{ data: T | null; error: string }>({ data: null, error: "" });
  useEffect(() => {
    let off = false;
    set({ data: null, error: "" });
    load().then((d) => !off && set({ data: d, error: "" })).catch((e) => !off && set({ data: null, error: e instanceof Error ? e.message : "Fehler" }));
    return () => { off = true; };
  }, deps); // eslint-disable-line react-hooks/exhaustive-deps
  return state;
}

export function GolfView() {
  const [tour, setTour] = useState<"pga" | "eur" | "lpga">("pga");
  const [tab, setTab] = useState(0);
  const { data, error } = useLoad(() => golf(tour), [tour]);
  const cur = data?.find((t) => t.players.length);
  return (
    <>
      <div className="sp-tabs sp-subtabs">
        {([["pga", "PGA Tour"], ["eur", "DP World Tour"], ["lpga", "LPGA"]] as const).map(([k, l]) => <button key={k} type="button" className={tour === k ? "active" : ""} onClick={() => setTour(k)}>{l}</button>)}
        <span style={{ width: 14 }} />
        {["Rangliste", "Turniere"].map((l, i) => <button key={l} type="button" className={tab === i ? "active" : ""} onClick={() => setTab(i)}>{l}</button>)}
      </div>
      {!data ? <div className="sp-empty">{error || <><Loader2 className="spin" /> Lädt …</>}</div>
        : tab === 0 ? (cur ? <GolfBoard t={cur} /> : <div className="sp-empty">Gerade läuft kein Turnier.</div>)
        : <section className="sp-section"><h2>Turniere der Saison</h2>
            <div className="sp-kv">{data.filter((t) => !t.end || t.end > Date.now() - 7 * 86_400_000).map((t) => (
              <div key={t.id + t.start}><span>{day(t.start)} – {day(t.end)}</span><b>{t.name} {t.state === "in" && <small className="sp-live">läuft</small>}</b></div>
            ))}</div>
          </section>}
    </>
  );
}

function GolfBoard({ t }: { t: GolfTournament }) {
  return (
    <section className="sp-section"><h2>{t.name}</h2>
      <div className="sp-empty" style={{ padding: "0 0 8px" }}>{[t.venue, `${day(t.start)} – ${day(t.end)}`, t.detail].filter(Boolean).join(" · ")}</div>
      <table className="sp-table"><thead><tr><th>Pl.</th><th>Spieler</th><th>Gesamt</th><th>Runde</th><th>Loch</th><th>R1–R4</th></tr></thead>
        <tbody>{t.players.slice(0, 80).map((p) => (
          <tr key={p.name + p.pos}><td>{p.pos}</td><td className="team">{p.flag && <img src={p.flag} alt="" width={20} height={14} />} {p.name}</td>
            <td><b style={{ color: p.toPar.startsWith("-") ? "#ff6b60" : undefined }}>{p.toPar}</b></td><td>{p.today}</td><td>{p.thru}</td><td>{p.rounds.join(" ")}</td></tr>
        ))}</tbody>
      </table>
    </section>
  );
}

export function FightsView() {
  const { data, error } = useLoad<FightNight[]>(() => ufcNights(), []);
  if (!data) return <div className="sp-empty">{error || <><Loader2 className="spin" /> Lädt …</>}</div>;
  if (!data.length) return <div className="sp-empty">Keine UFC-Kampfabende gefunden.</div>;
  return (
    <>{data.map((n) => (
      <section key={n.id} className="sp-section">
        <h2>{n.name}</h2>
        <div className="sp-empty" style={{ padding: "0 0 8px" }}>{[`${day(n.start)} ${clock(n.start)} Uhr`, n.venue, n.state === "in" ? "LÄUFT" : n.state === "post" ? "beendet" : ""].filter(Boolean).join(" · ")}</div>
        <div className="sp-fights">{n.bouts.map((b) => (
          <div key={b.id} className="sp-fight">
            <small>{b.weight}{b.segment ? ` · ${b.segment}` : ""}</small>
            <span className={b.f1.winner ? "win" : ""}>{b.f1.flag && <img src={b.f1.flag} alt="" />}{b.f1.name} <em>{b.f1.record}</em></span>
            <i>{b.state === "post" ? "–" : "vs"}</i>
            <span className={b.f2.winner ? "win" : ""}>{b.f2.flag && <img src={b.f2.flag} alt="" />}{b.f2.name} <em>{b.f2.record}</em></span>
            <small className={b.state === "in" ? "sp-live" : ""}>{b.state === "in" ? "LIVE" : b.state === "post" ? b.detail : clock(b.start)}</small>
          </div>
        ))}</div>
      </section>
    ))}</>
  );
}

export function SportSettingsView() {
  const prefs = useSportPrefs();
  const [goal, setGoal] = useState(true);
  useEffect(() => setGoal(goalAlertsEnabled()), []);
  const row = (label: string, value: string, onClick: () => void, off = false) => (
    <button type="button" className="sp-setting" onClick={onClick}><span>{label}</span><b className={off ? "off" : ""}>{value}</b></button>
  );
  return (
    <>
      <div className="sp-empty" style={{ padding: "0 0 6px" }}>Sportarten ausblenden, Ligen ein- und ausschalten, Ligen folgen und festlegen, welche Sender zuerst kommen. Ausgeschaltete Ligen lädt der Sports-Hub nicht (schneller).</div>
      <section className="sp-section"><h2>Sender und Hinweise</h2>
        {row("Sender-Sprache zuerst", languageLabel(prefs.language), cycleLanguage)}
        {row("Beste Bildqualität zuerst (4K, FHD)", prefs.qualityFirst ? "An" : "Aus", toggleQuality, !prefs.qualityFirst)}
        {row("Erinnerung vor Anpfiff (gefolgte Teams, angeheftete Spiele)", prefs.kickoffLead ? `${prefs.kickoffLead} Min. vorher` : "Aus", cycleLead, !prefs.kickoffLead)}
        {row("Tor-Alarm, Anpfiff und Endstand", goal ? "An" : "Aus", () => {
          const next = !goal; setGoal(next);
          try { localStorage.setItem("fiptv.goalAlerts", next ? "on" : "off"); } catch { /* egal */ }
        }, !goal)}
      </section>
      <section className="sp-section"><h2>Sportarten im Sports-Hub</h2>
        <div className="sp-settings-grid">{HUB_SPORTS.map((s) => row(s.label, sportVisible(prefs, s.key) ? "Sichtbar" : "Ausgeblendet", () => toggleSport(s.key), !sportVisible(prefs, s.key)))}</div>
      </section>
      {LEAGUE_GROUPS.map((g) => (
        <section key={g.id} className="sp-section"><h2>Ligen: {g.label}</h2>
          {LEAGUES.filter((l) => l.group === g.id).map((l) => (
            <div key={l.id} className="sp-setting-line">
              {row(l.label, leagueEnabled(prefs, l) ? "Im Hub" : "Aus", () => toggleLeague(l), !leagueEnabled(prefs, l))}
              <button type="button" className={`sp-btn ${followsLeague(prefs, l.id) ? "on" : ""}`} onClick={() => toggleFollowLeague(l)}>{followsLeague(prefs, l.id) ? "★ Gefolgt" : "☆ Folgen"}</button>
            </div>
          ))}
        </section>
      ))}
    </>
  );
}
