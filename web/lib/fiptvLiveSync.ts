/*
 * fIPTV Sofort-Sync (nach ARVIO 2.7, eigener Server): Eine WebSocket-Verbindung meldet binnen einer
 * Sekunde, dass ein anderes Gerät etwas gespeichert hat – nie was. Die Seite liest das Konto dann
 * wie immer selbst (lib/store/refresh.ts). Android-Gegenstück: LiveSyncChannel.kt.
 */

/** Kennung dieser Seite, damit sie ihre eigenen Meldungen überspringt. */
export const syncClientId: string =
  globalThis.crypto?.randomUUID?.() ?? `web-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 10)}`;

export interface LiveChannelAccess { enabled?: boolean; url?: string; ticket?: string }

const PROTOCOL = "fiptv-live";
const SWITCHED_OFF_RETRY_MS = 30 * 60_000;
const PING_MS = 45_000;
const PONG_TIMEOUT_MS = 20_000;
const TICKET_MAX_AGE_MS = 6 * 24 * 60 * 60_000;

/** 1, 2, 4 … 60 Sekunden, etwas gestreut. */
export const liveRetryDelayMs = (failures: number, spread = Math.random()) =>
  Math.round(Math.min(60_000, 1_000 * 2 ** Math.min(Math.max(failures, 0), 6)) * (0.75 + spread * 0.5));

/** Hält eine Verbindung offen und kommt nach jedem Abbruch wieder, bis sie geschlossen wird. */
export function openLiveChannel(options: {
  access: () => Promise<LiveChannelAccess>;
  /** Verbunden (danach nachsehen, was verpasst wurde) oder ein anderes Gerät hat gespeichert. */
  onNews: (kind: "connected" | "account" | "progress") => void;
  connect?: (url: string, protocols: string[]) => WebSocket;
}) {
  const connect = options.connect ?? ((url: string, protocols: string[]) => new WebSocket(url, protocols));
  let closed = false;
  let socket: WebSocket | null = null;
  let retryTimer: ReturnType<typeof setTimeout> | undefined;
  let pingTimer: ReturnType<typeof setInterval> | undefined;
  let pongTimer: ReturnType<typeof setTimeout> | undefined;
  let failures = 0;
  let ticket: { value: LiveChannelAccess; at: number } | null = null;

  const retry = (delay: number) => {
    if (closed) return;
    clearTimeout(retryTimer);
    retryTimer = setTimeout(() => { void open(); }, delay);
  };
  const drop = () => {
    const ended = socket;
    socket = null;
    clearInterval(pingTimer);
    clearTimeout(pongTimer);
    if (!ended) return;
    ended.onopen = ended.onmessage = ended.onclose = ended.onerror = null;
    try { ended.close(); } catch { /* schon zu */ }
  };
  const lost = () => { drop(); retry(liveRetryDelayMs(failures++)); };

  async function open() {
    try {
      if (!ticket || Date.now() - ticket.at > TICKET_MAX_AGE_MS) ticket = { value: await options.access(), at: Date.now() };
    } catch {
      retry(liveRetryDelayMs(failures++));
      return;
    }
    if (closed) return;
    const { enabled, url, ticket: pass } = ticket.value;
    if (!enabled || !url || !pass) { ticket = null; retry(SWITCHED_OFF_RETRY_MS); return; }
    let next: WebSocket;
    try { next = connect(url, [PROTOCOL, pass]); } catch { lost(); return; }
    socket = next;
    let opened = false;
    next.onopen = () => {
      opened = true;
      failures = 0;
      pingTimer = setInterval(() => {
        try { next.send("ping"); } catch { lost(); return; }
        clearTimeout(pongTimer);
        pongTimer = setTimeout(lost, PONG_TIMEOUT_MS);
      }, PING_MS);
      options.onNews("connected");
    };
    next.onmessage = (event) => {
      clearTimeout(pongTimer);
      let message: { type?: unknown; origin?: unknown; kind?: unknown };
      try { message = JSON.parse(String(event.data)); } catch { return; }
      if (message?.type === "changed" && message.origin !== syncClientId) options.onNews(message.kind === "progress" ? "progress" : "account");
    };
    // Der Browser sagt nicht, warum es nicht klappte – vielleicht war die Eintrittskarte abgelaufen.
    next.onclose = () => { if (!opened) ticket = null; lost(); };
  }

  void open();
  return {
    close() {
      closed = true;
      clearTimeout(retryTimer);
      drop();
    }
  };
}

const SETTLE_MS = 300;
const GAP_MS = 2_500;
const PROGRESS_GAP_MS = 10_000;
// Ein Gerät, das versehentlich ständig speichert, darf die anderen nicht ständig laden lassen.
const BUSY_WINDOW_MS = 10 * 60_000;
const BUSY_READS = 40;
const BUSY_GAP_MS = 60_000;

/** Nach Ruhe sofort lesen, bei vielen Änderungen mit Abstand; die letzte Änderung wird immer gelesen. Wie LiveSyncSchedule.kt. */
export function createLiveSyncSchedule(clock: () => number = Date.now) {
  let requestedAt: number | null = null;
  let onlyProgress = true;
  let lastReadAt = -Infinity;
  let recent: number[] = [];
  return {
    request(isProgress: boolean) {
      if (requestedAt === null) { requestedAt = clock(); onlyProgress = isProgress; }
      else if (!isProgress) onlyProgress = false;
    },
    delayMs(): number | null {
      if (requestedAt === null) return null;
      const now = clock();
      recent = recent.filter((at) => now - at <= BUSY_WINDOW_MS);
      const gap = recent.length >= BUSY_READS ? BUSY_GAP_MS : onlyProgress ? PROGRESS_GAP_MS : GAP_MS;
      return Math.max(0, Math.max(requestedAt + SETTLE_MS, lastReadAt + gap) - now);
    },
    readStarted() { requestedAt = null; recent.push(clock()); },
    readEnded() { lastReadAt = clock(); }
  };
}
