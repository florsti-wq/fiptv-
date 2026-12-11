// fIPTV für Windows: startet die fIPTV-Webapp (Next.js) im Hintergrund auf diesem PC
// und zeigt sie in einem eigenen Fenster. Sender und Streams laufen über den eigenen
// Internetanschluss, genau wie beim Fire TV.
const { app, BrowserWindow, Menu, ipcMain, shell, dialog } = require("electron");
// fIPTV: Startklang darf ohne vorherigen Klick spielen
app.commandLine.appendSwitch("autoplay-policy", "no-user-gesture-required");
const { spawn } = require("node:child_process");
const fs = require("node:fs");
const http = require("node:http");
const path = require("node:path");

// Fester Port: Profile/Anmeldung liegen pro Adresse im Browser-Speicher.
const PORT = 38917;
const APP_URL = `http://localhost:${PORT}/`;
// Sync-Server-Adresse kommt aus dem Build (backend.json), sonst die bisherige Netlify-Adresse
// fIPTV: Google-Anmeldung für YouTube (Zugang vom Typ „TVs and Limited Input devices“)
const YT_OAUTH = (() => {
  try { const b = require("./backend.json"); return { id: b.ytClientId || "", secret: b.ytClientSecret || "" }; } catch { return { id: "", secret: "" }; }
})();
const BACKEND = (() => {
  try { return require("./backend.json").url || "https://fipsite.netlify.app/.netlify/functions"; } catch { return "https://fipsite.netlify.app/.netlify/functions"; }
})();

let server = null;
let mainWindow = null;
let quitting = false;

if (!app.requestSingleInstanceLock()) {
  app.quit();
} else {
  app.on("second-instance", () => {
    if (mainWindow) { if (mainWindow.isMinimized()) mainWindow.restore(); mainWindow.focus(); }
  });
}

const configPath = () => path.join(app.getPath("userData"), "config.json");
const logPath = () => path.join(app.getPath("userData"), "server.log");
function readConfig() {
  try { return JSON.parse(fs.readFileSync(configPath(), "utf8")); } catch { return {}; }
}
function writeConfig(config) {
  fs.mkdirSync(path.dirname(configPath()), { recursive: true });
  fs.writeFileSync(configPath(), JSON.stringify(config, null, 2));
}

// Der Server liegt gepackt in resources/server.tgz (electron-builder übernimmt keine
// node_modules) und wird pro Version einmal nach %APPDATA%\fIPTV\server entpackt.
function serverDir() {
  if (!app.isPackaged) return path.join(__dirname, "server");
  return path.join(app.getPath("userData"), "server", app.getVersion());
}

function ensureServerFiles() {
  if (!app.isPackaged) return Promise.resolve();
  const target = serverDir();
  if (fs.existsSync(path.join(target, "server.js"))) return Promise.resolve();
  const base = path.dirname(target);
  const temp = `${target}.tmp`;
  fs.rmSync(temp, { recursive: true, force: true });
  fs.mkdirSync(temp, { recursive: true });
  const tar = path.join(process.env.SystemRoot || "C:\\Windows", "System32", "tar.exe");
  return new Promise((resolve, reject) => {
    const child = spawn(tar, ["-xzf", path.join(process.resourcesPath, "server.tgz"), "-C", temp], { windowsHide: true });
    child.on("error", reject);
    child.on("exit", (code) => {
      if (code !== 0) { reject(new Error(`tar ${code}`)); return; }
      fs.renameSync(temp, target);
      // Alte Versionen aufräumen
      for (const name of fs.readdirSync(base)) {
        if (name !== app.getVersion()) fs.rmSync(path.join(base, name), { recursive: true, force: true });
      }
      resolve();
    });
  });
}

function startServer(config) {
  stopServer();
  const log = fs.createWriteStream(logPath(), { flags: "w" });
  server = spawn(process.execPath, [path.join(serverDir(), "server.js")], {
    cwd: serverDir(),
    windowsHide: true,
    stdio: ["ignore", "pipe", "pipe"],
    env: {
      ...process.env,
      ELECTRON_RUN_AS_NODE: "1",
      NODE_ENV: "production",
      PORT: String(PORT),
      HOSTNAME: "127.0.0.1",
      TMDB_API_KEY: config.tmdbKey || "",
      FIPTV_HOME_PROXY: "true",
      // Heimserver (Jellyfin/Plex/Emby) im eigenen Netz erlauben – der Server hört nur auf diesem PC bzw. hinter dem Zugangscode
      ALLOW_PRIVATE_PROXY: "true",
      ALLOW_NETLIFY_MEDIA_PROXY: "true",
      NETLIFY_BACKEND_URL: BACKEND,
      FIPTV_YT_CLIENT_ID: YT_OAUTH.id,
      FIPTV_YT_CLIENT_SECRET: YT_OAUTH.secret,
      NEXT_TELEMETRY_DISABLED: "1"
    }
  });
  server.stdout.pipe(log);
  server.stderr.pipe(log);
  server.on("exit", (code) => {
    server = null;
    if (!quitting && code !== 0) {
      dialog.showErrorBox("fIPTV", `Der fIPTV-Dienst wurde beendet (Code ${code}).\nDetails: ${logPath()}`);
    }
  });
}

function stopServer() {
  if (server) { try { server.kill(); } catch { /* schon beendet */ } server = null; }
}

function waitForServer(timeoutMs = 60000) {
  const started = Date.now();
  return new Promise((resolve, reject) => {
    const attempt = () => {
      const req = http.get(APP_URL, (res) => { res.resume(); resolve(); });
      req.on("error", () => {
        if (Date.now() - started > timeoutMs) reject(new Error("timeout"));
        else setTimeout(attempt, 400);
      });
      req.setTimeout(3000, () => req.destroy());
    };
    attempt();
  });
}

function isAppUrl(url) {
  try { const u = new URL(url); return u.hostname === "localhost" && u.port === String(PORT); } catch { return false; }
}

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 1400,
    height: 860,
    minWidth: 900,
    minHeight: 560,
    backgroundColor: "#000000",
    title: "fIPTV",
    icon: path.join(__dirname, "build", "icon.png"),
    autoHideMenuBar: true,
    show: false,
    webPreferences: { preload: path.join(__dirname, "preload.js"), contextIsolation: true, sandbox: true }
  });
  mainWindow.once("ready-to-show", () => mainWindow.show());
  mainWindow.on("closed", () => { mainWindow = null; });

  const wc = mainWindow.webContents;
  // Warnungen/Fehler der Seite mitschreiben (Alt → fIPTV → Protokoll öffnen zeigt server.log;
  // daneben liegt renderer.log), ohne Zugangsdaten aus Adressen.
  const rendererLog = fs.createWriteStream(path.join(app.getPath("userData"), "renderer.log"), { flags: "w" });
  wc.on("console-message", (event) => {
    const level = event.level ?? event.params?.level;
    if (level === "info" || level === "debug" || level === 0 || level === 1) return;
    const text = String(event.message ?? event.params?.message ?? "").replace(/(username=|password=|\/(?:movie|series|live)\/)[^&/\s"]+(\/[^&/\s"]+)?/gi, "$1***");
    rendererLog.write(`${new Date().toISOString()} ${level} ${text.slice(0, 2000)}\n`);
  });
  // Neue Fenster (Links mit target=_blank) im normalen Browser öffnen.
  wc.setWindowOpenHandler(({ url }) => {
    if (/^https?:/i.test(url) && !isAppUrl(url)) shell.openExternal(url);
    return { action: "deny" };
  });
  // Anmeldung (fipsite) bleibt im Fenster; VLC & Co. (vlc://, Downloads) an Windows übergeben.
  wc.on("will-navigate", (event, url) => {
    if (/^https?:/i.test(url)) return;
    if (url.startsWith("file:")) return;
    event.preventDefault();
    shell.openExternal(url).catch(() => undefined);
  });
  return mainWindow;
}

function showSetup(win, message) {
  win.loadFile(path.join(__dirname, "setup.html"), { query: message ? { msg: message } : {} });
}

async function launch() {
  const win = mainWindow || createWindow();
  const config = readConfig();
  if (!config.tmdbKey) { showSetup(win); return; }
  win.loadURL(`data:text/html;charset=utf-8,${encodeURIComponent(LOADING_HTML)}`);
  try { await ensureServerFiles(); } catch (error) {
    showSetup(win, "fIPTV konnte nicht eingerichtet werden: " + (error?.message || error));
    return;
  }
  startServer(config);
  try {
    await waitForServer();
    win.loadURL(APP_URL);
  } catch {
    showSetup(win, "Der fIPTV-Dienst startet nicht. Details stehen in " + logPath());
  }
}

const LOADING_HTML = `<!doctype html><html><body style="margin:0;height:100vh;display:grid;place-items:center;background:#000;color:#cbd5e1;font-family:Segoe UI,sans-serif">
<div style="text-align:center"><div style="font-size:42px;font-weight:700;background:linear-gradient(90deg,#22D3EE,#A855F7);-webkit-background-clip:text;color:transparent">fIPTV</div>
<div style="margin-top:12px;opacity:.8">wird gestartet …</div></div></body></html>`;

ipcMain.handle("fiptv:save-config", async (_event, input) => {
  const tmdbKey = String(input?.tmdbKey || "").trim().replace(/^TMDB_API_KEY\s*[=:]\s*/i, "").replace(/^["']|["']$/g, "");
  if (tmdbKey.length < 20) return { ok: false, error: "Das sieht nicht nach einem TMDB-Schlüssel aus." };
  writeConfig({ ...readConfig(), tmdbKey });
  launch();
  return { ok: true };
});
ipcMain.handle("fiptv:has-config", () => Boolean(readConfig().tmdbKey));

function buildMenu() {
  const template = [
    {
      label: "fIPTV",
      submenu: [
        { label: "Neu laden", accelerator: "F5", click: () => mainWindow?.webContents.reload() },
        { label: "Vollbild", accelerator: "F11", click: () => mainWindow?.setFullScreen(!mainWindow.isFullScreen()) },
        { type: "separator" },
        { label: "TMDB-Schlüssel ändern …", click: () => { stopServer(); if (mainWindow) showSetup(mainWindow); } },
        { label: "Protokoll öffnen", click: () => shell.openPath(logPath()) },
        { label: "Nach Updates suchen", click: () => checkUpdates(true) },
        { type: "separator" },
        { label: "Entwicklertools", accelerator: "Ctrl+Shift+I", click: () => mainWindow?.webContents.toggleDevTools() },
        { role: "quit", label: "Beenden" }
      ]
    },
    { label: "Bearbeiten", submenu: [{ role: "undo", label: "Rückgängig" }, { role: "redo", label: "Wiederholen" }, { type: "separator" }, { role: "cut", label: "Ausschneiden" }, { role: "copy", label: "Kopieren" }, { role: "paste", label: "Einfügen" }, { role: "selectAll", label: "Alles auswählen" }] }
  ];
  Menu.setApplicationMenu(Menu.buildFromTemplate(template));
}

function checkUpdates(manual = false) {
  if (!app.isPackaged) return;
  let autoUpdater;
  try { ({ autoUpdater } = require("electron-updater")); } catch { return; }
  autoUpdater.autoDownload = true;
  autoUpdater.removeAllListeners();
  autoUpdater.on("update-downloaded", async (info) => {
    const { response } = await dialog.showMessageBox({
      type: "info",
      buttons: ["Jetzt neu starten", "Später"],
      defaultId: 0,
      title: "fIPTV-Update",
      message: `fIPTV ${info.version} ist bereit.`,
      detail: "Neu starten, um das Update zu installieren?"
    });
    if (response === 0) { quitting = true; stopServer(); autoUpdater.quitAndInstall(); }
  });
  if (manual) {
    autoUpdater.once("update-not-available", () => dialog.showMessageBox({ type: "info", title: "fIPTV", message: `fIPTV ${app.getVersion()} ist aktuell.` }));
    autoUpdater.once("error", (error) => dialog.showMessageBox({ type: "warning", title: "fIPTV", message: "Update-Prüfung fehlgeschlagen.", detail: String(error?.message || error) }));
  }
  autoUpdater.checkForUpdates().catch(() => undefined);
}

// Die App-Seite darf Filme direkt beim Anbieter laden (z. B. für MKV-Umwandlung im
// Player). Browser verlangen dafür CORS-Freigaben, die IPTV-Anbieter nicht senden –
// in der eigenen App ergänzen wir sie für Anfragen dieser Seite.
function allowProviderCors() {
  const { session } = require("electron");
  const origin = `http://localhost:${PORT}`;
  session.defaultSession.webRequest.onHeadersReceived((details, callback) => {
    let url;
    try { url = new URL(details.url); } catch { callback({}); return; }
    const fromApp = (details.referrer || "").startsWith(origin) || details.webContentsId === mainWindow?.webContents.id;
    if (!fromApp || isAppUrl(details.url) || !/^https?:$/.test(url.protocol) || url.hostname === "fipsite.netlify.app") { callback({}); return; }
    const headers = { ...details.responseHeaders };
    for (const key of Object.keys(headers)) if (/^access-control-/i.test(key)) delete headers[key];
    headers["Access-Control-Allow-Origin"] = [origin];
    headers["Access-Control-Allow-Headers"] = ["*"];
    headers["Access-Control-Allow-Methods"] = ["GET, HEAD, OPTIONS"];
    headers["Access-Control-Expose-Headers"] = ["Content-Length, Content-Range, Content-Type, Accept-Ranges"];
    const preflight = details.method === "OPTIONS";
    callback(preflight ? { responseHeaders: headers, statusLine: "HTTP/1.1 204 No Content" } : { responseHeaders: headers });
  });
}


// ---------------------------------------------------------------------------
// fIPTV: Aufnahmen unter Windows – Live-Streams (TS oder HLS) in „Videos\fIPTV“ speichern
// ---------------------------------------------------------------------------
const crypto = require("node:crypto");
const recordings = new Map(); // id -> { id, title, path, endsAt, bytes, running, error, stop }

function recordingsDir() {
  const dir = path.join(app.getPath("videos"), "fIPTV");
  fs.mkdirSync(dir, { recursive: true });
  return dir;
}

function safeName(name) {
  return String(name || "fIPTV").replace(/[\\/:*?"<>|]/g, " ").replace(/\s+/g, " ").trim().slice(0, 80) || "fIPTV";
}

async function recFetch(url, headers, signal) {
  const h = { "User-Agent": "fIPTV", ...(headers || {}) };
  const res = await fetch(url, { headers: h, signal, redirect: "follow" });
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  return res;
}

function attr(line, name) {
  const m = new RegExp(`${name}=("([^"]*)"|[^,]*)`).exec(line);
  return m ? (m[2] !== undefined ? m[2] : m[1]) : null;
}

async function recordHls(rec, url, headers, out, signal) {
  let playlistUrl = url;
  let body = await (await recFetch(playlistUrl, headers, signal)).text();
  if (body.includes("#EXT-X-STREAM-INF")) {
    const lines = body.split(/\r?\n/);
    let best = null;
    lines.forEach((l, i) => {
      if (!l.startsWith("#EXT-X-STREAM-INF")) return;
      const bw = Number(attr(l, "BANDWIDTH") || 0);
      const uri = lines.slice(i + 1).find((x) => x.trim() && !x.startsWith("#"));
      if (uri && (!best || bw > best.bw)) best = { bw, uri: uri.trim() };
    });
    if (!best) throw new Error("keine Variante");
    playlistUrl = new URL(best.uri, playlistUrl).toString();
    body = await (await recFetch(playlistUrl, headers, signal)).text();
  }
  let lastSeq = -1, initDone = false, keyUrl = null, keyBytes = null;
  while (rec.running && Date.now() < rec.endsAt) {
    const lines = body.split(/\r?\n/);
    let seq = Number((lines.find((l) => l.startsWith("#EXT-X-MEDIA-SEQUENCE")) || ":0").split(":")[1]) || 0;
    const target = Number((lines.find((l) => l.startsWith("#EXT-X-TARGETDURATION")) || ":6").split(":")[1]) || 6;
    let method = null, kUri = null, iv = null, pending = false;
    for (const raw of lines) {
      const line = raw.trim();
      if (line.startsWith("#EXT-X-MAP") && !initDone) {
        const u = attr(line, "URI");
        if (u) { const b = Buffer.from(await (await recFetch(new URL(u, playlistUrl).toString(), headers, signal)).arrayBuffer()); out.write(b); rec.bytes += b.length; initDone = true; }
      } else if (line.startsWith("#EXT-X-KEY")) {
        method = attr(line, "METHOD"); const u = attr(line, "URI"); kUri = u ? new URL(u, playlistUrl).toString() : null; iv = attr(line, "IV");
      } else if (line.startsWith("#EXTINF")) {
        pending = true;
      } else if (line && !line.startsWith("#") && pending) {
        pending = false;
        const thisSeq = seq++;
        if (thisSeq <= lastSeq) continue;
        if (!rec.running || Date.now() >= rec.endsAt) break;
        let data;
        try { data = Buffer.from(await (await recFetch(new URL(line, playlistUrl).toString(), headers, signal)).arrayBuffer()); } catch { continue; }
        if (method && method.toUpperCase() === "AES-128" && kUri) {
          if (kUri !== keyUrl) { keyBytes = Buffer.from(await (await recFetch(kUri, headers, signal)).arrayBuffer()); keyUrl = kUri; }
          let ivBuf;
          if (iv) ivBuf = Buffer.from(iv.replace(/^0x/i, "").padStart(32, "0"), "hex");
          else { ivBuf = Buffer.alloc(16); ivBuf.writeBigUInt64BE(BigInt(thisSeq), 8); }
          const d = crypto.createDecipheriv("aes-128-cbc", keyBytes, ivBuf);
          data = Buffer.concat([d.update(data), d.final()]);
        } else if (method && method.toUpperCase() !== "NONE") {
          throw new Error("verschlüsselter Stream wird nicht unterstützt");
        }
        out.write(data); rec.bytes += data.length; lastSeq = thisSeq;
      }
    }
    if (body.includes("#EXT-X-ENDLIST")) break;
    await new Promise((r) => setTimeout(r, Math.min(6000, Math.max(1000, target * 500))));
    try { body = await (await recFetch(playlistUrl, headers, signal)).text(); } catch { await new Promise((r) => setTimeout(r, 2000)); }
  }
}

async function recordProgressive(rec, url, headers, out, signal) {
  const res = await recFetch(url, headers, signal);
  const reader = res.body.getReader();
  while (rec.running && Date.now() < rec.endsAt) {
    const { done, value } = await reader.read();
    if (done) break;
    out.write(Buffer.from(value)); rec.bytes += value.length;
  }
  try { await reader.cancel(); } catch { /* egal */ }
}

ipcMain.handle("fiptv:record-start", async (_e, input) => {
  const { url, isHls, headers, title, endsAt } = input || {};
  if (!url || !/^https?:/i.test(url)) throw new Error("Für diesen Sender ist keine Aufnahme möglich");
  const id = "rec_" + Date.now().toString(36);
  const stamp = new Date().toISOString().slice(0, 16).replace("T", " ").replace(":", "-");
  const file = path.join(recordingsDir(), `${safeName(`${title} ${stamp}`)}.ts`);
  const controller = new AbortController();
  const rec = { id, title, path: file, endsAt: Number(endsAt) || Date.now() + 3600_000, bytes: 0, running: true, error: null,
    stop: () => { rec.running = false; controller.abort(); } };
  recordings.set(id, rec);
  const out = fs.createWriteStream(file);
  const hls = isHls || /\.m3u8(\?|$)/i.test(url);
  (async () => {
    try {
      if (hls) await recordHls(rec, url, headers, out, controller.signal);
      else await recordProgressive(rec, url, headers, out, controller.signal);
    } catch (err) {
      if (rec.running) rec.error = String((err && err.message) || err);
    } finally {
      rec.running = false;
      out.end();
    }
  })();
  // Ende zur geplanten Zeit sicherstellen
  setTimeout(() => rec.stop(), Math.max(0, rec.endsAt - Date.now()) + 1000);
  return { id, path: file };
});

ipcMain.handle("fiptv:record-stop", (_e, id) => { recordings.get(id)?.stop(); return true; });
ipcMain.handle("fiptv:record-list", () => [...recordings.values()].map(({ stop, ...r }) => r));
ipcMain.handle("fiptv:record-open-folder", () => shell.openPath(recordingsDir()));

// ---------- fIPTV: Live-Pause (Zeitversetzt) ----------
// Beim Pausieren wird der Sender in eine temporäre Datei geschrieben; der Player spielt
// diese Datei über einen kleinen lokalen Server ab der Pausenstelle. Beim Zurück zu Live,
// beim Senderwechsel oder beim Beenden wird die Datei gelöscht.
const TS_PORT = 38918;
let timeshift = null; // { id, file, rec, timer }
let tsServer = null;

function timeshiftDir() {
  const dir = path.join(app.getPath("temp"), "fiptv-timeshift");
  fs.mkdirSync(dir, { recursive: true });
  return dir;
}
function timeshiftCleanupAll() {
  try { for (const f of fs.readdirSync(timeshiftDir())) fs.rmSync(path.join(timeshiftDir(), f), { force: true }); } catch { /* egal */ }
}
function timeshiftLimitBytes() {
  try {
    const st = fs.statfsSync(timeshiftDir());
    const free = Number(st.bavail) * Number(st.bsize);
    if (free < 200 * 1024 * 1024) return 0;
    return Math.min(free * 0.6, 8 * 1024 * 1024 * 1024);
  } catch { return 4 * 1024 * 1024 * 1024; }
}
function timeshiftStop() {
  const ts = timeshift;
  timeshift = null;
  if (!ts) return;
  try { ts.rec.stop(); } catch { /* egal */ }
  clearInterval(ts.timer);
  // Kurz warten, bis der Schreibvorgang zu ist, dann löschen
  setTimeout(() => { try { fs.rmSync(ts.file, { force: true }); } catch { /* egal */ } }, 1500);
}
function serveTail(req, res, ts) {
  res.writeHead(200, { "Content-Type": "video/mp2t", "Access-Control-Allow-Origin": "*", "Cache-Control": "no-store" });
  let fd = null, pos = 0, closed = false;
  const buf = Buffer.alloc(1024 * 1024);
  req.on("close", () => { closed = true; if (fd !== null) { try { fs.closeSync(fd); } catch { /* egal */ } fd = null; } });
  const pump = () => {
    if (closed) return;
    try {
      if (fd === null) fd = fs.openSync(ts.file, "r");
      const n = fs.readSync(fd, buf, 0, buf.length, pos);
      if (n > 0) {
        pos += n;
        if (res.write(Buffer.from(buf.subarray(0, n)))) setImmediate(pump); else res.once("drain", pump);
        return;
      }
    } catch { /* Datei noch nicht da */ }
    if (timeshift !== ts || !ts.rec.running) { res.end(); return; }
    setTimeout(pump, 300);
  };
  pump();
}
function ensureTimeshiftServer() {
  if (tsServer) return;
  tsServer = http.createServer((req, res) => {
    if (req.method === "OPTIONS") {
      res.writeHead(204, { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "*", "Access-Control-Allow-Methods": "GET, OPTIONS" });
      res.end(); return;
    }
    const m = /^\/timeshift\/([\w-]+)\.ts/.exec(req.url || "");
    const ts = timeshift;
    if (!m || !ts || ts.id !== m[1]) { res.writeHead(404, { "Access-Control-Allow-Origin": "*" }); res.end(); return; }
    serveTail(req, res, ts);
  });
  tsServer.on("error", () => { tsServer = null; });
  tsServer.listen(TS_PORT, "127.0.0.1");
}

ipcMain.handle("fiptv:timeshift-start", async (_e, input) => {
  const { url, headers } = input || {};
  if (!url || !/^https?:/i.test(url)) throw new Error("Für diesen Sender ist Live-Pause nicht möglich");
  timeshiftStop();
  const limit = timeshiftLimitBytes();
  if (!limit) throw new Error("Zu wenig freier Speicher für Live-Pause");
  ensureTimeshiftServer();
  const id = "ts" + Date.now().toString(36);
  const file = path.join(timeshiftDir(), `${id}.ts`);
  const controller = new AbortController();
  const rec = { id, title: "Live-Pause", path: file, endsAt: Date.now() + 6 * 3600_000, bytes: 0, running: true, error: null,
    stop: () => { rec.running = false; controller.abort(); } };
  const out = fs.createWriteStream(file);
  const hls = /\.m3u8(\?|$)/i.test(url);
  const ts = { id, file, rec, timer: setInterval(() => { if (rec.bytes > limit) rec.stop(); }, 2000) };
  timeshift = ts;
  (async () => {
    try {
      if (hls) await recordHls(rec, url, headers, out, controller.signal);
      else await recordProgressive(rec, url, headers, out, controller.signal);
    } catch (err) {
      if (rec.running) rec.error = String((err && err.message) || err);
    } finally {
      rec.running = false;
      out.end();
    }
  })();
  return { id, url: `http://127.0.0.1:${TS_PORT}/timeshift/${id}.ts` };
});
ipcMain.handle("fiptv:timeshift-stop", () => { timeshiftStop(); return true; });
ipcMain.handle("fiptv:timeshift-status", () => timeshift
  ? { id: timeshift.id, bytes: timeshift.rec.bytes, running: timeshift.rec.running, error: timeshift.rec.error } : null);


// ---------------------------------------------------------------------------
// fIPTV: im Heimnetz freigeben – Samsung-TV, iPhone usw. öffnen fIPTV im Browser über diesen PC.
// Eigener kleiner Zugang auf Port 38920: nur aus dem Heimnetz, nur mit Zugangscode (einmal je Gerät).
// ---------------------------------------------------------------------------
const LAN_PORT = 38920;
let lanServer = null;
const lanFails = new Map(); // ip -> { count, since }

function lanConfig() {
  const config = readConfig();
  const lan = config.lan || {};
  if (!lan.code || !lan.token) {
    lan.code = String(crypto.randomInt(100000, 1000000));
    lan.token = crypto.randomBytes(24).toString("hex");
    writeConfig({ ...config, lan });
  }
  return lan;
}

function lanAddresses() {
  const os = require("node:os");
  const out = [];
  for (const list of Object.values(os.networkInterfaces())) {
    for (const a of list || []) {
      if (a.family === "IPv4" && !a.internal && isPrivateIp(a.address)) out.push(`http://${a.address}:${LAN_PORT}`);
    }
  }
  return out;
}

function isPrivateIp(ip) {
  const v = String(ip || "").replace(/^::ffff:/, "");
  return /^(10\.|192\.168\.|127\.|169\.254\.|172\.(1[6-9]|2\d|3[01])\.)/.test(v) || v === "::1" || /^f[cd]|^fe80/i.test(v);
}

function lanCookie(req) {
  const m = /(?:^|;\s*)fiptv_lan=([a-f0-9]{48})/.exec(req.headers.cookie || "");
  return m ? m[1] : "";
}

function lanLoginPage(res, message) {
  const html = `<!doctype html><html lang="de"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>fIPTV</title><style>body{margin:0;min-height:100vh;display:grid;place-items:center;background:#111218;color:#f1f5f9;font:18px system-ui,sans-serif}
form{display:flex;flex-direction:column;gap:14px;width:min(420px,90vw);text-align:center}h1{margin:0;color:#7ef2ff}
input{font-size:32px;letter-spacing:8px;text-align:center;padding:12px;border-radius:12px;border:2px solid #334;background:#1b1d26;color:#fff}
input:focus,button:focus{outline:3px solid #7ef2ff}button{font-size:20px;padding:14px;border-radius:12px;border:0;background:#22d3ee;color:#001018;font-weight:700}
p{color:#9aa3b2;margin:0}.err{color:#fca5a5}</style></head><body><form method="post" action="/fiptv-lan/login">
<h1>fIPTV</h1><p>Zugangscode eingeben. Du findest ihn am PC in der fIPTV-App unter Einstellungen → Dieser Browser → „Im Heimnetz freigeben“.</p>
${message ? `<p class="err">${message}</p>` : ""}<input name="code" inputmode="numeric" autocomplete="off" maxlength="6" autofocus required>
<button type="submit">Weiter</button></form></body></html>`;
  res.writeHead(200, { "content-type": "text/html; charset=utf-8", "cache-control": "no-store" });
  res.end(html);
}

function lanHandle(req, res) {
  const ip = req.socket.remoteAddress || "";
  if (!isPrivateIp(ip)) { res.writeHead(403); res.end("Nur im Heimnetz"); return; }
  const lan = lanConfig();
  if (req.url === "/fiptv-lan/login" && req.method === "POST") {
    const fail = lanFails.get(ip);
    if (fail && fail.count >= 8 && Date.now() - fail.since < 10 * 60_000) { lanLoginPage(res, "Zu viele Versuche. Bitte in 10 Minuten noch einmal."); return; }
    let body = "";
    req.on("data", (c) => { body += c; if (body.length > 1000) req.destroy(); });
    req.on("end", () => {
      const code = (new URLSearchParams(body).get("code") || "").trim();
      if (code && code === lan.code) {
        lanFails.delete(ip);
        res.writeHead(303, { location: "/", "set-cookie": `fiptv_lan=${lan.token}; Max-Age=31536000; Path=/; HttpOnly; SameSite=Lax` });
        res.end();
      } else {
        const f = lanFails.get(ip);
        lanFails.set(ip, f && Date.now() - f.since < 10 * 60_000 ? { count: f.count + 1, since: f.since } : { count: 1, since: Date.now() });
        lanLoginPage(res, "Der Code stimmt nicht.");
      }
    });
    return;
  }
  if (lanCookie(req) !== lan.token) { lanLoginPage(res, ""); return; }
  const upstream = http.request({ host: "127.0.0.1", port: PORT, method: req.method, path: req.url, headers: req.headers }, (up) => {
    res.writeHead(up.statusCode || 502, up.headers);
    up.pipe(res);
  });
  upstream.on("error", () => { if (!res.headersSent) { res.writeHead(502, { "content-type": "text/plain; charset=utf-8" }); res.end("fIPTV startet noch – bitte gleich neu laden."); } else res.destroy(); });
  res.on("close", () => upstream.destroy());
  req.pipe(upstream);
}

function lanStart() {
  if (lanServer) return;
  lanServer = http.createServer(lanHandle);
  lanServer.on("error", (e) => { console.error("Heimnetz-Freigabe:", e.message); lanServer = null; });
  lanServer.listen(LAN_PORT, "0.0.0.0");
}
function lanStop() { if (lanServer) { try { lanServer.close(); } catch {} lanServer = null; } }

ipcMain.handle("fiptv:lan-get", () => {
  const lan = lanConfig();
  return { enabled: Boolean(lan.enabled), running: Boolean(lanServer), code: lan.code, addresses: lanAddresses() };
});
ipcMain.handle("fiptv:lan-set", (_e, enabled) => {
  const config = readConfig();
  const lan = { ...lanConfig(), enabled: Boolean(enabled) };
  writeConfig({ ...config, lan });
  if (lan.enabled) lanStart(); else lanStop();
  return true;
});
ipcMain.handle("fiptv:lan-renew", () => {
  // Neuer Code und neuer Schlüssel: alle bisher verbundenen Geräte müssen den Code neu eingeben.
  const config = readConfig();
  const lan = { ...(config.lan || {}), code: String(crypto.randomInt(100000, 1000000)), token: crypto.randomBytes(24).toString("hex") };
  writeConfig({ ...config, lan });
  return true;
});

app.whenReady().then(() => {
  if (readConfig().lan?.enabled) lanStart();
  timeshiftCleanupAll();
  allowProviderCors();
  buildMenu();
  createWindow();
  launch();
  setTimeout(() => checkUpdates(false), 15000);
  // fIPTV: läuft die App lange, alle 6 Stunden erneut nachsehen
  setInterval(() => checkUpdates(false), 6 * 60 * 60 * 1000);
});

app.on("window-all-closed", () => { quitting = true; timeshiftStop(); lanStop(); stopServer(); app.quit(); });
app.on("before-quit", () => {
  quitting = true; stopServer();
  if (timeshift) { try { timeshift.rec.stop(); fs.rmSync(timeshift.file, { force: true }); } catch { /* egal */ } timeshift = null; }
});


// ---------- fIPTV (wie mtivi): an Smart-TVs im Heimnetz senden (DLNA/UPnP) ----------
const dgram = require("node:dgram");
function dlnaFetch(url, opts = {}) {
  return new Promise((resolve, reject) => {
    const u = new URL(url);
    const req = http.request({ hostname: u.hostname, port: u.port || 80, path: u.pathname + u.search, method: opts.method || "GET",
      headers: opts.headers || {}, timeout: 5000 }, (res) => {
      let body = ""; res.setEncoding("utf8"); res.on("data", (c) => { body += c; });
      res.on("end", () => resolve({ status: res.statusCode || 0, body }));
    });
    req.on("timeout", () => req.destroy(new Error("Zeitüberschreitung")));
    req.on("error", reject);
    if (opts.body) req.write(opts.body);
    req.end();
  });
}
ipcMain.handle("fiptv:dlna-discover", async () => {
  const locations = new Set();
  await new Promise((resolve) => {
    const sock = dgram.createSocket({ type: "udp4", reuseAddr: true });
    const msg = Buffer.from("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n");
    sock.on("message", (m) => { const hit = /^location:\s*(\S+)/im.exec(m.toString()); if (hit) locations.add(hit[1].trim()); });
    sock.on("error", () => { try { sock.close(); } catch {} resolve(); });
    sock.bind(() => {
      try { sock.send(msg, 1900, "239.255.255.250"); sock.send(msg, 1900, "239.255.255.250"); } catch {}
      setTimeout(() => { try { sock.close(); } catch {} resolve(); }, 3000);
    });
  });
  const out = [];
  for (const loc of locations) {
    try {
      const { body } = await dlnaFetch(loc);
      const name = (/<friendlyName>([^<]*)<\/friendlyName>/.exec(body) || [])[1] || "Fernseher";
      const service = [...body.matchAll(/<service>([\s\S]*?)<\/service>/g)].map((m) => m[1]).find((x) => x.includes("AVTransport"));
      const control = service && (/<controlURL>([^<]*)<\/controlURL>/.exec(service) || [])[1];
      if (!control) continue;
      const base = (/<URLBase>([^<]*)<\/URLBase>/.exec(body) || [])[1] || loc;
      const controlUrl = new URL(control.trim(), base.trim()).toString();
      if (!out.some((o) => o.controlUrl === controlUrl)) out.push({ name: name.trim(), controlUrl });
    } catch {}
  }
  return out;
});
const xmlEsc = (s) => String(s).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
async function dlnaSoap(controlUrl, action, inner) {
  const body = `<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:${action} xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID>${inner}</u:${action}></s:Body></s:Envelope>`;
  const r = await dlnaFetch(controlUrl, { method: "POST", body, headers: { "Content-Type": 'text/xml; charset="utf-8"', SOAPAction: `"urn:schemas-upnp-org:service:AVTransport:1#${action}"`, "Content-Length": Buffer.byteLength(body) } });
  if (r.status < 200 || r.status > 299) throw new Error(`Fernseher antwortet mit ${r.status}`);
}
ipcMain.handle("fiptv:dlna-play", async (_e, input) => {
  const { controlUrl, url, title, mime } = input || {};
  if (!/^https?:\/\//.test(String(controlUrl)) || !/^https?:\/\//.test(String(url))) throw new Error("Ungültige Adresse");
  const type = mime || "video/mp2t";
  const meta = `<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"><item id="0" parentID="-1" restricted="1"><dc:title>${xmlEsc(title || "fIPTV")}</dc:title><upnp:class>object.item.videoItem</upnp:class><res protocolInfo="http-get:*:${type}:*">${xmlEsc(url)}</res></item></DIDL-Lite>`;
  try { await dlnaSoap(controlUrl, "Stop", ""); } catch {}
  await dlnaSoap(controlUrl, "SetAVTransportURI", `<CurrentURI>${xmlEsc(url)}</CurrentURI><CurrentURIMetaData>${xmlEsc(meta)}</CurrentURIMetaData>`);
  await dlnaSoap(controlUrl, "Play", "<Speed>1</Speed>");
  return true;
});
ipcMain.handle("fiptv:dlna-stop", async (_e, controlUrl) => { try { await dlnaSoap(String(controlUrl), "Stop", ""); } catch {} return true; });
