// Prüft den Sofort-Sync gegen einen lokal laufenden Worker (wrangler dev) mit zwei „Geräten“.
// Aufruf: node scripts/live-test.mjs http://127.0.0.1:8787   (Secrets wie in .dev.vars)
import assert from "node:assert/strict";
import crypto from "node:crypto";

const base = process.argv[2] || "http://127.0.0.1:8787";
const secret = process.env.ARVIO_AUTH_SECRET || "test-secret-0123456789abcdef0123456789abcdef";
const sha256 = (value) => crypto.createHash("sha256").update(value).digest("hex");
const b64 = (value) => Buffer.from(JSON.stringify(value)).toString("base64url");

async function account(name) {
  const email = `${name}@example.com`;
  const accountId = `ci-${name}`;
  const res = await fetch(`${base}/fiptv-admin/import`, {
    method: "POST", headers: { authorization: "Bearer ci-migrate", "content-type": "application/json" },
    body: JSON.stringify({ items: [{ store: "arvio-auth", key: `accounts/email/${sha256(email)}.json`, value: JSON.stringify({ accountId, email }) }] }),
  });
  assert.equal(res.status, 200);
  const now = Math.floor(Date.now() / 1000);
  const input = `${b64({ alg: "HS256", typ: "JWT" })}.${b64({ iss: process.env.AUTH_ISSUER || "arvio-netlify", sub: accountId, email, token_type: "access", iat: now, exp: now + 3600 })}`;
  const token = `${input}.${crypto.createHmac("sha256", secret).update(input).digest("base64url")}`;
  return async (path, body) => {
    const r = await fetch(`${base}/.netlify/functions/${path}`, {
      method: body ? "POST" : "GET", headers: { authorization: `Bearer ${token}`, "content-type": "application/json" }, body: body && JSON.stringify(body),
    });
    return { status: r.status, body: await r.json() };
  };
}

async function device({ url, ticket }) {
  const socket = new WebSocket(url, ["fiptv-live", ticket]);
  const inbox = [];
  socket.onmessage = (event) => inbox.push(event.data);
  await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = () => reject(new Error("WebSocket abgelehnt")); });
  return { inbox, socket };
}
const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

const anna = await account("anna");
const bert = await account("bert");
const access = (await anna("account-live")).body;
assert.equal(access.enabled, true);
const tv = await device(access);
const phone = await device((await anna("account-live")).body);
const stranger = await device((await bert("account-live")).body);
await assert.rejects(device({ ...access, ticket: access.ticket.slice(0, -1) + (access.ticket.endsWith("0") ? "1" : "0") }));

const payload = { version: 1, updatedAt: Date.now(), profiles: [{ id: "p1", name: "Anna" }], activeProfileId: "p1",
  profileSettingsById: { p1: { clockFormat: "24h" } }, accentColor: "Grüße".repeat(150_000) };
const push = (extra, clientId) => anna("account-sync-push", { payload: { ...payload, updatedAt: Date.now(), ...extra }, clientId });
let started = Date.now();
assert.equal((await push({}, "tv-1")).body.accepted, true);
await wait(300);
assert.deepEqual(phone.inbox.map(JSON.parse), [{ type: "changed", origin: "tv-1", kind: "account" }]);
console.log("Änderung kam an nach höchstens", Date.now() - started, "ms");

await push({}, "tv-1");
await wait(300);
assert.equal(phone.inbox.length, 1, "gleicher Inhalt meldet nichts");

const progress = await anna("account-sync-progress", { profileId: "p1", op: "upsert", clientId: "phone-1",
  item: { id: 7, mediaType: "MOVIE", title: "Film", progress: 20, resumePositionSeconds: 600, durationSeconds: 6000, updatedAtMs: Date.now() } });
assert.equal(progress.body.applied, true, JSON.stringify(progress.body));
await wait(300);
assert.deepEqual(JSON.parse(tv.inbox.at(-1)), { type: "changed", origin: "phone-1", kind: "progress" });

// Viele gleichzeitige Schreib- und Lesezugriffe: nie ein halbes oder leeres Dokument
const reads = Array.from({ length: 30 }, async (_, i) => {
  await wait(i * 15);
  const r = await anna("account-sync-pull");
  const doc = typeof r.body.payload === "string" ? JSON.parse(r.body.payload) : r.body.payload;
  assert.equal(doc?.profiles?.[0]?.id, "p1", "Lesen während des Speicherns lieferte kein ganzes Dokument");
});
await Promise.all([...reads, push({ clock: 1 }, "a"), push({ clock: 2, accentColor: "kurz" }, "b"), push({ clock: 3 }, "c")]);
tv.socket.send("ping");
await wait(200);
assert.equal(tv.inbox.at(-1), "pong");
assert.equal(stranger.inbox.length, 0, "ein fremdes Konto hört nichts");
console.log("Sofort-Sync: alles in Ordnung");
process.exit(0);
