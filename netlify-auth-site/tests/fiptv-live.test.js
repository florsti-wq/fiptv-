const test = require("node:test");
const assert = require("node:assert/strict");
process.env.ARVIO_AUTH_SECRET = "test-secret-0123456789abcdef0123456789abcdef";
const live = require("../netlify/functions/_live");

test("nur inhaltliche Änderungen zählen, Weiterschauen getrennt vom Rest", () => {
  const base = { updatedAt: 1, activeProfileId: "a", fieldUpdatedAt: { x: 1 }, accentColor: "red",
    localContinueWatchingByProfile: { a: [{ id: 1 }] }, profileSettingsById: { a: { clock: "24h", fiptvResumeJson: "[]" } } };
  assert.equal(live.changeKind(base, { ...base, updatedAt: 2, activeProfileId: "b", fieldUpdatedAt: {} }), null);
  assert.equal(live.changeKind(base, { ...base, localContinueWatchingByProfile: { a: [{ id: 2 }] } }), "progress");
  assert.equal(live.changeKind(base, { ...base, profileSettingsById: { a: { clock: "24h", fiptvResumeJson: "[1]" } } }), "progress");
  assert.equal(live.changeKind(base, { ...base, profileSettingsById: { a: { clock: "12h", fiptvResumeJson: "[1]" } } }), "account");
  assert.equal(live.changeKind(base, { ...base, accentColor: "blue" }), "account");
  assert.equal(live.changeKind(null, base), "account");
});

test("Eintrittskarte: gültig, abgelaufen, gefälscht; ohne Worker aus", () => {
  const event = { headers: { host: "sync.example" }, rawUrl: "https://sync.example/x" };
  assert.deepEqual(live.issueLiveTicket(event, { supabaseUserId: "u" }), { enabled: false });
  globalThis.__FIPTV_ENV = { ACCOUNT_LIVE: {} };
  try {
    const { url, ticket } = live.issueLiveTicket(event, { supabaseUserId: "u" });
    assert.equal(url, "wss://sync.example/live");
    assert.equal(live.verifyLiveTicket(ticket), ticket.split(".")[1]);
    assert.equal(live.verifyLiveTicket(ticket, Date.now() + 8 * 86400_000), null);
    assert.equal(live.verifyLiveTicket(ticket.replace(/^\d+/, (n) => String(Number(n) + 1))), null);
    assert.equal(live.verifyLiveTicket("x"), null);
  } finally { delete globalThis.__FIPTV_ENV; }
});
