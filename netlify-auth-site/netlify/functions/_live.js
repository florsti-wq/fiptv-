// fIPTV Sofort-Sync: sagt den anderen Geräten eines Kontos, dass gerade etwas gespeichert wurde.
// Jedes Gerät hält eine WebSocket-Verbindung zu /live im Sync-Worker offen (sync-worker/src/account-live.mjs).
// Die Nachricht sagt nur DASS sich etwas geändert hat, nie was – das Gerät liest dann selbst mit seiner Anmeldung.
// Läuft nur auf Cloudflare; ohne Worker-Umgebung ist alles hier wirkungslos. Fehler stören das Speichern nie.
const crypto = require("node:crypto");
const { privacyHash } = require("./_backend");

const TICKET_TTL_SECONDS = 7 * 24 * 60 * 60;
const NOTIFY_TIMEOUT_MS = 1500;

const liveNamespace = () => globalThis.__FIPTV_ENV?.ACCOUNT_LIVE || null;
const accountTag = (identity) => privacyHash("live-sync", identity.supabaseUserId).slice(0, 32);
const signatureOf = (expiry, tag) => privacyHash("live-ticket", `${expiry}.${tag}`);

function issueLiveTicket(event, identity, now = Date.now()) {
  if (!liveNamespace()) return { enabled: false };
  const host = event.headers?.host || new URL(event.rawUrl).host;
  const scheme = String(event.rawUrl || "").startsWith("http://") ? "ws" : "wss";
  const expiry = Math.floor(now / 1000) + TICKET_TTL_SECONDS;
  const tag = accountTag(identity);
  return { enabled: true, url: `${scheme}://${host}/live`, ticket: `${expiry}.${tag}.${signatureOf(expiry, tag)}` };
}

/** Das Konto-Kennzeichen einer gültigen Eintrittskarte, sonst null. */
function verifyLiveTicket(ticket, now = Date.now()) {
  const match = /^(\d{9,12})\.([\w-]{32})\.([\w-]{20,128})$/.exec(String(ticket || ""));
  if (!match || Number(match[1]) * 1000 < now) return null;
  const expected = Buffer.from(signatureOf(match[1], match[2]));
  const actual = Buffer.from(match[3]);
  return expected.length === actual.length && crypto.timingSafeEqual(expected, actual) ? match[2] : null;
}

function same(a, b) {
  if (a === b) return true;
  if (!a || !b || typeof a !== "object" || typeof b !== "object" || Array.isArray(a) !== Array.isArray(b)) return false;
  const keys = Object.keys(a);
  return keys.length === Object.keys(b).length && keys.every((key) => Object.prototype.hasOwnProperty.call(b, key) && same(a[key], b[key]));
}

// Zeitstempel und das Profil, das am jeweiligen Gerät gewählt ist, sind für andere keine Neuigkeit.
const IGNORED = new Set(["updatedAt", "fieldUpdatedAt", "activeProfileId", "userId"]);
const HISTORY = new Set(["localContinueWatchingByProfile", "continueWatchingByProfile", "watchHistoryByProfile",
  "localContinueWatching", "continueWatching", "dismissedContinueWatchingByProfile",
  "localWatchedMoviesByProfile", "localWatchedEpisodesByProfile", "subtitleUsageJson"]);
const HISTORY_SETTINGS = new Set(["fiptvResumeJson", "subtitleUsageJson"]);

function onlyHistorySettings(before, after) {
  const profiles = new Set([...Object.keys(before || {}), ...Object.keys(after || {})]);
  for (const id of profiles) {
    const a = before?.[id];
    const b = after?.[id];
    if (!a || !b || typeof a !== "object" || typeof b !== "object") return false;
    for (const key of new Set([...Object.keys(a), ...Object.keys(b)])) {
      if (!HISTORY_SETTINGS.has(key) && !same(a[key], b[key])) return false;
    }
  }
  return true;
}

/** "account", "progress" (nur Weiterschauen/Gesehen) oder null, wenn inhaltlich alles gleich blieb. */
function changeKind(before, after) {
  let kind = null;
  for (const key of new Set([...Object.keys(before || {}), ...Object.keys(after || {})])) {
    if (IGNORED.has(key) || same(before?.[key], after?.[key])) continue;
    if (HISTORY.has(key) || (key === "profileSettingsById" && onlyHistorySettings(before?.[key], after?.[key]))) kind = "progress";
    else return "account";
  }
  return kind;
}

async function notifyAccountChanged(identity, { origin, kind }) {
  const namespace = liveNamespace();
  if (!namespace || !kind) return;
  try {
    const stub = namespace.get(namespace.idFromName(accountTag(identity)));
    const from = typeof origin === "string" && /^[\w-]{1,64}$/.test(origin) ? origin : null;
    await Promise.race([stub.changed({ origin: from, kind }), new Promise((resolve) => setTimeout(resolve, NOTIFY_TIMEOUT_MS))]);
  } catch (error) {
    console.warn("live sync notify failed", error && error.message);
  }
}

module.exports = { issueLiveTicket, verifyLiveTicket, changeKind, notifyAccountChanged };
