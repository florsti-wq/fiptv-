const { contextBridge, ipcRenderer } = require("electron");
contextBridge.exposeInMainWorld("fiptvDesktop", {
  saveConfig: (config) => ipcRenderer.invoke("fiptv:save-config", config),
  hasConfig: () => ipcRenderer.invoke("fiptv:has-config"),
  // fIPTV: Aufnahmen
  recordStart: (input) => ipcRenderer.invoke("fiptv:record-start", input),
  recordStop: (id) => ipcRenderer.invoke("fiptv:record-stop", id),
  recordList: () => ipcRenderer.invoke("fiptv:record-list"),
  openRecordingsFolder: () => ipcRenderer.invoke("fiptv:record-open-folder"),
  // fIPTV: Live-Pause
  timeshiftStart: (input) => ipcRenderer.invoke("fiptv:timeshift-start", input),
  timeshiftStop: () => ipcRenderer.invoke("fiptv:timeshift-stop"),
  timeshiftStatus: () => ipcRenderer.invoke("fiptv:timeshift-status"),
  // fIPTV: an Smart-TV senden (DLNA)
  dlnaDiscover: () => ipcRenderer.invoke("fiptv:dlna-discover"),
  dlnaPlay: (input) => ipcRenderer.invoke("fiptv:dlna-play", input),
  dlnaStop: (controlUrl) => ipcRenderer.invoke("fiptv:dlna-stop", controlUrl),
  // fIPTV: im Heimnetz freigeben (Samsung-TV, iPhone)
  lanGet: () => ipcRenderer.invoke("fiptv:lan-get"),
  lanSet: (enabled) => ipcRenderer.invoke("fiptv:lan-set", enabled),
  lanRenew: () => ipcRenderer.invoke("fiptv:lan-renew")
});
