
/**
 * fIPTV: Animationen und Töne (Web / Windows).
 * Klänge werden per Web Audio erzeugt, keine Dateien nötig.
 * Abschaltbar in den Einstellungen; Animationen über <html data-fiptv-anim="off">.
 */

const ANIM_KEY = "fiptv.effects.animations";
const SOUND_KEY = "fiptv.effects.sounds";

type Listener = () => void;
const listeners = new Set<Listener>();

function read(key: string): boolean {
  try { return localStorage.getItem(key) !== "0"; } catch { return true; }
}

export function animationsEnabled(): boolean {
  if (typeof window === "undefined") return false;
  return read(ANIM_KEY);
}

export function soundsEnabled(): boolean {
  if (typeof window === "undefined") return false;
  return read(SOUND_KEY);
}

function applyAnimAttr() {
  if (typeof document === "undefined") return;
  document.documentElement.dataset.fiptvAnim = animationsEnabled() ? "on" : "off";
}

export function setAnimations(on: boolean) {
  try { localStorage.setItem(ANIM_KEY, on ? "1" : "0"); } catch { /* ignore */ }
  applyAnimAttr();
  listeners.forEach((l) => l());
}

export function setSounds(on: boolean) {
  try { localStorage.setItem(SOUND_KEY, on ? "1" : "0"); } catch { /* ignore */ }
  listeners.forEach((l) => l());
  if (on) playEffect("ok", true);
}

const SPACE_MODE_KEY = "fiptv.space.mode";
const SPACE_PAL_KEY = "fiptv.space.palette";
export const SPACE_PALETTES = ["Magenta und Türkis", "Feuer und Eis", "Smaragd und Violett", "Bei jedem Start anders"];
const sessionPalette = Math.floor(Math.random() * 3);

/** 0 = aus, 1 = Galaxie */
export function spaceMode(): number {
  if (typeof window === "undefined") return 0;
  try { const v = localStorage.getItem(SPACE_MODE_KEY); return v === null ? 1 : Number(v) || 0; } catch { return 1; }
}
export function setSpaceMode(v: number) {
  try { localStorage.setItem(SPACE_MODE_KEY, String(v)); } catch { /* ignore */ }
  listeners.forEach((l) => l());
}
/** gewählte Farbstimmung 0..2, 3 = zufällig */
export function spacePalette(): number {
  if (typeof window === "undefined") return 3;
  try { const v = localStorage.getItem(SPACE_PAL_KEY); return v === null ? 3 : Number(v) || 0; } catch { return 3; }
}
export function setSpacePalette(v: number) {
  try { localStorage.setItem(SPACE_PAL_KEY, String(v)); } catch { /* ignore */ }
  listeners.forEach((l) => l());
}
export function spacePaletteIndex(): number {
  const p = spacePalette();
  return p === 3 ? sessionPalette : p;
}

export function subscribeEffects(l: Listener): () => void {
  listeners.add(l);
  return () => { listeners.delete(l); };
}

let ctx: AudioContext | null = null;
function audio(): AudioContext | null {
  if (typeof window === "undefined") return null;
  try {
    if (!ctx) {
      const Ctor = window.AudioContext ?? (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
      if (!Ctor) return null;
      ctx = new Ctor();
    }
    if (ctx.state === "suspended") void ctx.resume().catch(() => undefined);
    return ctx;
  } catch { return null; }
}

function tone(a: AudioContext, freq: number, dur: number, at: number, vol: number, type: OscillatorType = "sine") {
  const o = a.createOscillator();
  const g = a.createGain();
  o.type = type;
  o.frequency.value = freq;
  const t0 = a.currentTime + at;
  g.gain.setValueAtTime(0, t0);
  g.gain.linearRampToValueAtTime(vol, t0 + 0.008);
  g.gain.exponentialRampToValueAtTime(0.0008, t0 + dur);
  o.connect(g).connect(a.destination);
  o.start(t0);
  o.stop(t0 + dur + 0.05);
}

export type EffectSound = "start" | "nav" | "ok" | "star";

export function playEffect(which: EffectSound, force = false) {
  if (!force && !soundsEnabled()) return;
  const a = audio();
  if (!a) return;
  switch (which) {
    case "start": [523.25, 659.25, 783.99, 1046.5].forEach((f, i) => tone(a, f, 0.55, 0.05 + i * 0.11, 0.09)); break;
    case "nav": tone(a, 1400, 0.05, 0, 0.035, "triangle"); break;
    case "ok": tone(a, 880, 0.12, 0, 0.07); tone(a, 1318.5, 0.16, 0.07, 0.07); break;
    case "star": tone(a, 987.77, 0.1, 0, 0.07); tone(a, 1318.5, 0.2, 0.06, 0.07); break;
  }
}

let playbackActive = false;
export function setEffectsPlaybackActive(on: boolean) { playbackActive = on; }

/** Läuft gerade ein (fast) bildschirmfüllendes Video? Dann keine Klicks. */
function videoFillsScreen(): boolean {
  if (document.fullscreenElement) return true;
  for (const v of Array.from(document.querySelectorAll("video"))) {
    const r = v.getBoundingClientRect();
    if (r.width >= window.innerWidth * 0.9 && r.height >= window.innerHeight * 0.8) return true;
  }
  return false;
}

let installed = false;
let lastNav = 0;

/** Navigationsklick (Pfeiltasten) und OK-Ton (Enter), einmal global. */
export function installEffects() {
  if (installed || typeof window === "undefined") return;
  installed = true;
  applyAnimAttr();
  window.addEventListener("keydown", (e) => {
    if (!soundsEnabled() || playbackActive || (e.repeat && e.key === "Enter")) return;
    const target = e.target as HTMLElement | null;
    if (target && (target.tagName === "INPUT" || target.tagName === "TEXTAREA" || target.isContentEditable)) return;
    if (videoFillsScreen()) return;
    if (e.key === "ArrowUp" || e.key === "ArrowDown" || e.key === "ArrowLeft" || e.key === "ArrowRight") {
      const now = Date.now();
      if (now - lastNav < 70) return;
      lastNav = now;
      playEffect("nav");
    } else if (e.key === "Enter") {
      playEffect("ok");
    }
  }, { capture: true });
}

// fIPTV: Nachtmodus (Ton) – Kompressor gleicht laute und leise Stellen an.
const NIGHT_KEY = "fiptv.nightMode";
export function nightModeEnabled(): boolean {
  if (typeof window === "undefined") return false;
  try { return localStorage.getItem(NIGHT_KEY) === "1"; } catch { return false; }
}
export function setNightMode(on: boolean) {
  try { localStorage.setItem(NIGHT_KEY, on ? "1" : "0"); } catch { /* ignore */ }
  listeners.forEach((l) => l());
}

// fIPTV: Sprache hervorheben – 0 Aus, 1 Leicht, 2 Stark
const DIALOGUE_KEY = "fiptv.dialogue";
export const DIALOGUE_LABELS = ["Aus", "Leicht", "Stark"];
export function dialogueLevel(): number {
  if (typeof window === "undefined") return 0;
  try { const v = Number(localStorage.getItem(DIALOGUE_KEY)); return v === 1 || v === 2 ? v : 0; } catch { return 0; }
}
export function setDialogueLevel(v: number) {
  try { localStorage.setItem(DIALOGUE_KEY, String(v)); } catch { /* ignore */ }
  listeners.forEach((l) => l());
}

type NightChain = { ctx: AudioContext; source: MediaElementAudioSourceNode; nodes: AudioNode[]; taps?: AudioNode[] };
const nightChains = new WeakMap<HTMLVideoElement, NightChain>();

/**
 * Hängt Nachtmodus und Sprach-Hervorhebung an ein Video. Nur bei Streams über Media Source (blob:),
 * sonst würde fremder Ton ohne CORS stumm. Einmal verbunden, wird bei Änderungen neu verschaltet.
 *
 * Sprache: Sie liegt in der Mitte – bei 5.1/7.1 im Center-Kanal, bei Stereo im Anteil, der links und
 * rechts gleich ist. Dieser wird angehoben, Seiten/Raum/Bass abgesenkt; dazu ein Entzerrer, der den
 * Sprachbereich (1–5 kHz) anhebt. Mehrkanal-Ton wird dabei selbst auf Stereo heruntergemischt.
 */
export function applyNightMode(video: HTMLVideoElement | null) {
  if (!video) return;
  const night = nightModeEnabled();
  const dlg = dialogueLevel();
  let chain = nightChains.get(video);
  if (!chain) {
    if ((!night && !dlg) || !video.currentSrc.startsWith("blob:")) return;
    try {
      const Ctor = window.AudioContext ?? (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
      if (!Ctor) return;
      const ctx = new Ctor();
      const source = ctx.createMediaElementSource(video);
      chain = { ctx, source, nodes: [] };
      nightChains.set(video, chain);
    } catch { return; }
  }
  const c = chain;
  try {
    c.source.disconnect();
    c.nodes.forEach((n) => { try { n.disconnect(); } catch { /* egal */ } });
    c.nodes = [];
    const ctx = c.ctx;
    const keep = <T extends AudioNode>(n: T) => { c.nodes.push(n); return n; };
    let tail: AudioNode = c.source;
    if (dlg) {
      const mid = dlg === 1 ? 1.25 : 1.45, side = dlg === 1 ? 0.55 : 0.3;
      const center = dlg === 1 ? 1.6 : 2.1, others = dlg === 1 ? 0.7 : 0.5, lfe = dlg === 1 ? 0.6 : 0.4;
      const a = (mid + side) / 2, b = (mid - side) / 2;
      const split = keep(ctx.createChannelSplitter(6));
      const merge = keep(ctx.createChannelMerger(2));
      c.source.connect(split);
      const route = (from: number, to: number, g: number) => { const n = keep(ctx.createGain()); n.gain.value = g; split.connect(n, from); n.connect(merge, 0, to); };
      // vorne links/rechts: Mitte anheben, Seiten absenken (bei Stereo ist das die ganze Sache)
      route(0, 0, a); route(1, 0, b); route(1, 1, a); route(0, 1, b);
      // 5.1/7.1: Center in beide Seiten, Bass und Raum leiser
      route(2, 0, center * 0.707); route(2, 1, center * 0.707);
      route(3, 0, lfe * 0.5); route(3, 1, lfe * 0.5);
      route(4, 0, others * 0.707); route(5, 1, others * 0.707);
      const eq: [BiquadFilterType, number, number][] = dlg === 1
        ? [["lowshelf", 120, -4], ["peaking", 350, -1], ["peaking", 1000, 2], ["peaking", 2500, 4], ["peaking", 5000, 2.5], ["highshelf", 12000, -1]]
        : [["lowshelf", 120, -7], ["peaking", 350, -2], ["peaking", 1000, 3], ["peaking", 2500, 6.5], ["peaking", 5000, 4], ["highshelf", 12000, -2]];
      tail = merge;
      for (const [type, f, g] of eq) {
        const q = keep(ctx.createBiquadFilter());
        q.type = type; q.frequency.value = f; q.gain.value = g; q.Q.value = 1;
        tail.connect(q); tail = q;
      }
    }
    if (night) {
      const comp = keep(ctx.createDynamicsCompressor());
      comp.threshold.value = -30; comp.knee.value = 8; comp.ratio.value = 4; comp.attack.value = 0.008; comp.release.value = 0.25;
      const gain = keep(ctx.createGain()); gain.gain.value = 1.8;
      tail.connect(comp); comp.connect(gain); tail = gain;
    }
    if (dlg || night) {
      // Schutz vor Übersteuern
      const limit = keep(ctx.createDynamicsCompressor());
      limit.threshold.value = -3; limit.knee.value = 0; limit.ratio.value = 20; limit.attack.value = 0.001; limit.release.value = 0.06;
      tail.connect(limit); tail = limit;
    }
    tail.connect(ctx.destination);
    // fIPTV: Mithörer (z. B. Untertitel-Synchronisierung) nach dem Neuverschalten wieder anhängen
    for (const tap of c.taps ?? []) { try { c.source.connect(tap); } catch { /* egal */ } }
    if (ctx.state === "suspended") void ctx.resume().catch(() => undefined);
  } catch { /* ignore */ }
}

/** Ton darf nur ausgewertet werden, wenn er nicht von fremden Servern ohne CORS kommt (sonst wäre er stumm). */
function canTapAudio(video: HTMLVideoElement) {
  const src = video.currentSrc;
  if (!src) return false;
  if (src.startsWith("blob:")) return true;
  try { return new URL(src, window.location.href).origin === window.location.origin; } catch { return false; }
}

/**
 * fIPTV: hängt einen Analysator an den Ton eines Videos, ohne den Ton zu verändern.
 * Gibt null zurück, wenn das nicht sicher geht (fremde Quelle, Audio-Kontext nicht startbar).
 */
export async function tapVideoAudio(video: HTMLVideoElement): Promise<{ ctx: AudioContext; analyser: AnalyserNode; release: () => void } | null> {
  if (typeof window === "undefined" || !canTapAudio(video)) return null;
  let chain = nightChains.get(video);
  if (!chain) {
    const Ctor = window.AudioContext ?? (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
    if (!Ctor) return null;
    let ctx: AudioContext;
    try { ctx = new Ctor(); } catch { return null; }
    // Erst wenn der Kontext läuft, darf der Ton umgeleitet werden – sonst wäre das Video stumm.
    if (ctx.state !== "running") {
      await Promise.race([ctx.resume().catch(() => undefined), new Promise((r) => window.setTimeout(r, 1200))]);
    }
    if (ctx.state !== "running" || nightChains.get(video)) { void ctx.close().catch(() => undefined); chain = nightChains.get(video); if (!chain) return null; }
    else {
      try {
        const source = ctx.createMediaElementSource(video);
        source.connect(ctx.destination);
        chain = { ctx, source, nodes: [] };
        nightChains.set(video, chain);
      } catch { void ctx.close().catch(() => undefined); return null; }
    }
  }
  const c = chain;
  try {
    const analyser = c.ctx.createAnalyser();
    analyser.fftSize = 2048;
    analyser.smoothingTimeConstant = 0.2;
    c.source.connect(analyser);
    c.taps = [...(c.taps ?? []), analyser];
    return {
      ctx: c.ctx,
      analyser,
      release: () => {
        try { c.source.disconnect(analyser); } catch { /* egal */ }
        c.taps = (c.taps ?? []).filter((t) => t !== analyser);
      }
    };
  } catch { return null; }
}

// fIPTV: nach der Profilauswahl direkt mit dem letzten Sender starten
const START_LIVE_KEY = "fiptv.startLive";
export function startLiveEnabled(): boolean {
  if (typeof window === "undefined") return false;
  try { return localStorage.getItem(START_LIVE_KEY) === "1"; } catch { return false; }
}
export function setStartLive(on: boolean) {
  try { localStorage.setItem(START_LIVE_KEY, on ? "1" : "0"); } catch { /* ignore */ }
  listeners.forEach((l) => l());
}
let startLivePending = false;
let startLiveUsed = false;
/** Einmal pro App-Start: true, wenn Live TV den letzten Sender gleich abspielen soll. */
export function requestStartLive(): boolean {
  if (startLiveUsed || !startLiveEnabled()) return false;
  startLiveUsed = true; startLivePending = true;
  return true;
}
export function takeStartLive(): boolean {
  const p = startLivePending; startLivePending = false; return p;
}

// fIPTV: Live-Verzögerung – 0 Normal (stabil), 1 Niedrig, 2 Sehr niedrig (Sport)
export const LIVE_LATENCY_LABELS = ["Normal (stabil)", "Niedrig", "Sehr niedrig (Sport)"];
export function liveLatency(): number {
  try { const v = Number(localStorage.getItem("fiptv.liveLatency")); return v === 1 || v === 2 ? v : 0; } catch { return 0; }
}
export function setLiveLatency(v: number) { try { localStorage.setItem("fiptv.liveLatency", String(v)); } catch { /* egal */ } }
// fIPTV: Live-Pause (nur Windows-App)
export function livePauseEnabled(): boolean { try { return localStorage.getItem("fiptv.livePause") !== "0"; } catch { return true; } }
export function setLivePause(on: boolean) { try { localStorage.setItem("fiptv.livePause", on ? "1" : "0"); } catch { /* egal */ } }
