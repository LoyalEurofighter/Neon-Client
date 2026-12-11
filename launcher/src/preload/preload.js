const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('neonLauncher', {
  window: {
    minimize: () => ipcRenderer.invoke('window:minimize'),
    maximize: () => ipcRenderer.invoke('window:maximize'),
    close: () => ipcRenderer.invoke('window:close'),
    onMaximized: (cb) => ipcRenderer.on('window:maximized', (_e, val) => cb(val)),
  },
  bootstrap: () => ipcRenderer.invoke('app:bootstrap'),
  updateConfig: (patch) => ipcRenderer.invoke('config:update', patch),
  pickMinecraftDir: () => ipcRenderer.invoke('dialog:pickMinecraftDir'),
  pickJavaPath: () => ipcRenderer.invoke('dialog:pickJavaPath'),
  openFolder: (kind) => ipcRenderer.invoke('shell:openFolder', kind),
  openExternal: (url) => ipcRenderer.invoke('shell:openExternal', url),
  checkModReleases: () => ipcRenderer.invoke('mod:checkReleases'),
  installMod: (tag) => ipcRenderer.invoke('mod:install', tag),
  checkLauncherUpdate: () => ipcRenderer.invoke('launcher:checkUpdate'),
  downloadLauncherUpdate: () => ipcRenderer.invoke('launcher:downloadUpdate'),
  applyLauncherUpdate: () => ipcRenderer.invoke('launcher:applyUpdate'),
  launchGame: () => ipcRenderer.invoke('game:launch'),
  killGame: () => ipcRenderer.invoke('game:kill'),
  onLog: (cb) => ipcRenderer.on('launcher:log', (_e, payload) => cb(payload)),
  onProgress: (cb) => ipcRenderer.on('launcher:progress', (_e, payload) => cb(payload)),
  onGameState: (cb) => ipcRenderer.on('game:state', (_e, payload) => cb(payload)),
});
