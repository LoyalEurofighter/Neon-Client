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
  // Modpacks
  listPacks: () => ipcRenderer.invoke('packs:list'),
  setActivePack: (packId) => ipcRenderer.invoke('packs:setActive', packId),
  createPack: (payload) => ipcRenderer.invoke('packs:create', payload),
  updatePack: (packId, patch) => ipcRenderer.invoke('packs:update', { packId, patch }),
  deletePack: (packId) => ipcRenderer.invoke('packs:delete', packId),
  togglePackFile: (subDir, filename) => ipcRenderer.invoke('packs:toggleFile', { subDir, filename }),
  removePackFile: (subDir, filename) => ipcRenderer.invoke('packs:removeFile', { subDir, filename }),
  importLocalModpack: (opts) => ipcRenderer.invoke('packs:importLocalArchive', opts),
  // Modrinth & CurseForge Discover / Install
  searchContent: (payload) => ipcRenderer.invoke('content:search', payload),
  installContent: (payload) => ipcRenderer.invoke('content:install', payload),
  // Auth
  loginMicrosoft: () => ipcRenderer.invoke('auth:loginMicrosoft'),
  loginToken: (payload) => ipcRenderer.invoke('auth:loginToken', payload),
  addOfflineAccount: (username) => ipcRenderer.invoke('auth:addOffline', username),
  setActiveAccount: (accountId) => ipcRenderer.invoke('auth:setActive', accountId),
  removeAccount: (accountId) => ipcRenderer.invoke('auth:remove', accountId),
  // Skins & Capes
  getActiveSkinTexture: () => ipcRenderer.invoke('skin:getActiveTexture'),
  pickSkinFile: () => ipcRenderer.invoke('skin:pickFile'),
  importSkinByUsername: (username) => ipcRenderer.invoke('skin:importUsername', username),
  applySkin: (payload) => ipcRenderer.invoke('skin:apply', payload),
  setCape: (capeId) => ipcRenderer.invoke('skin:setCape', capeId),
  // Custom Java Runtimes
  installJavaRuntime: (payload) => ipcRenderer.invoke('java:install', payload),
  useJavaRuntime: (payload) => ipcRenderer.invoke('java:use', payload),
  removeJavaRuntime: (runtimeId) => ipcRenderer.invoke('java:remove', runtimeId),
  // Mods & Performance Pack
  checkModReleases: () => ipcRenderer.invoke('mod:checkReleases'),
  installMod: (tag) => ipcRenderer.invoke('mod:install', tag),
  syncPerformancePack: () => ipcRenderer.invoke('mod:syncPerformancePack'),
  // Launcher Self-Updater
  checkLauncherUpdate: () => ipcRenderer.invoke('launcher:checkUpdate'),
  downloadLauncherUpdate: () => ipcRenderer.invoke('launcher:downloadUpdate'),
  applyLauncherUpdate: () => ipcRenderer.invoke('launcher:applyUpdate'),
  // Launch
  launchGame: (opts) => ipcRenderer.invoke('game:launch', opts),
  listServers: () => ipcRenderer.invoke('servers:list'),
  addServer: (payload) => ipcRenderer.invoke('servers:add', payload),
  removeServer: (id) => ipcRenderer.invoke('servers:remove', id),
  listScreenshots: () => ipcRenderer.invoke('shots:list'),
  screenshotThumb: (file) => ipcRenderer.invoke('shots:thumb', file),
  screenshotFull: (file) => ipcRenderer.invoke('shots:full', file),
  copyScreenshot: (file) => ipcRenderer.invoke('shots:copy', file),
  revealScreenshot: (file) => ipcRenderer.invoke('shots:reveal', file),
  deleteScreenshot: (file) => ipcRenderer.invoke('shots:delete', file),
  killGame: () => ipcRenderer.invoke('game:kill'),
  onLog: (cb) => ipcRenderer.on('launcher:log', (_e, payload) => cb(payload)),
  onProgress: (cb) => ipcRenderer.on('launcher:progress', (_e, payload) => cb(payload)),
  onGameState: (cb) => ipcRenderer.on('game:state', (_e, payload) => cb(payload)),
});
