const test = require('node:test');
const assert = require('node:assert/strict');
const { load } = require('./load.cjs');

const live = load('lib/fiptvLiveSync.ts');
const tick = () => new Promise((resolve) => setTimeout(resolve, 5));

test('eigene Meldungen zählen nicht, fremde schon; nach dem Schließen kommt nichts mehr', async () => {
  const news = [];
  let socket;
  const channel = live.openLiveChannel({
    access: async () => ({ enabled: true, url: 'wss://x/live', ticket: 't' }),
    onNews: (kind) => news.push(kind),
    connect: (url, protocols) => { assert.deepEqual([url, ...protocols], ['wss://x/live', 'fiptv-live', 't']); socket = { send() {}, close() {} }; return socket; }
  });
  await tick();
  socket.onopen();
  const say = (message) => socket.onmessage({ data: JSON.stringify(message) });
  say({ type: 'changed', origin: live.syncClientId, kind: 'account' });
  say({ type: 'changed', origin: 'tv', kind: 'account' });
  say({ type: 'changed', origin: 'tv', kind: 'progress' });
  socket.onmessage({ data: 'pong' });
  assert.deepEqual(news, ['connected', 'account', 'progress']);
  channel.close();
  assert.equal(socket.onmessage, null);
});

test('Server ohne Sofort-Sync: keine Verbindung', async () => {
  const channel = live.openLiveChannel({ access: async () => ({ enabled: false }), onNews: () => assert.fail(), connect: () => assert.fail() });
  await tick();
  channel.close();
});

test('erst sofort, dann mit Abstand, und die letzte Änderung geht nie verloren', () => {
  let now = 1_000_000;
  const schedule = live.createLiveSyncSchedule(() => now);
  assert.equal(schedule.delayMs(), null);
  schedule.request(false);
  assert.equal(schedule.delayMs(), 300);
  now += 300;
  schedule.readStarted();
  schedule.request(true);
  schedule.readEnded();
  assert.equal(schedule.delayMs(), 10_000);
  schedule.request(false);
  assert.equal(schedule.delayMs(), 2_500);
});
