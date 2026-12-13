const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const { app, BrowserWindow, ipcMain, dialog, shell, safeStorage, nativeImage, clipboard } = require('electron');

const { ConfigStore } = require('./configStore');
const extras = require('./extras');
const importers = require('./importers');
const powerTools = require('./powerTools');
const { AuthManager } = require('./authManager');
const { PackManager } = require('./packManager');
const {
  JavaManager,
  JVM_PRESETS,
  recommendedJavaMajorForMc,
  resolveBestJavaForMcVersion,
  getRamAwareJvmPreset,
} = require('./javaManager');
const {
  searchModrinth,
  searchUnified,
  searchCurseForge,
  installContentItem,
} = require('./contentStore');
const {
  readLocalSkinFile,
  fetchTextureAsDataUri,
  fetchSkinByUsername,
  uploadSkinBufferToMojang,
  setMojangCape,
} = require('./skinManager');
const { detectMinecraftInstalls, detectJava21, detectAllSystemJavas, compareVersions } = require('./utils');
const {
  MC_VERSION,
  COMPANION_MODS,
  getPerformancePackDefaults,
  fetchModReleases,
  readInstalledState,
  installModRelease,
  syncAllCompanions,
} = require('./modUpdater');
const {
  checkLauncherUpdate,
  downloadLauncherUpdate,
  applyLauncherUpdate,
} = require('./selfUpdater');
const {
  ensureFabricProfile,
  openOfficialMinecraftLauncher,
  directLaunchMinecraft,
} = require('./minecraft');

let mainWindow = null;
let configStore = null;
let authManager = null;
let packManager = null;
let javaManager = null;
let cachedModReleases = [];
let cachedLauncherUpdate = null;
let downloadedLauncherUpdatePath = null;
let activeGameProcess = null;
let recentGameLogs = [];
function parseCliLaunchArgs(argv = process.argv) {
  let packId = '';
  let quickPlay = '';
  for (const arg of argv) {
    if (arg.startsWith('--launch-pack=')) packId = arg.slice('--launch-pack='.length);
    if (arg.startsWith('--quick-play=')) quickPlay = arg.slice('--quick-play='.length);
  }
  return packId ? { packId, quickPlay } : null;
}
let pendingCliLaunch = parseCliLaunchArgs();

function sendEvent(channel, payload) {
  if (mainWindow && !mainWindow.isDestroyed()) {
    mainWindow.webContents.send(channel, payload);
  }
}

function emitLog(message, level = 'info') {
  const ts = new Date().toLocaleTimeString('en-GB', { hour12: false });
  sendEvent('launcher:log', { ts, level, message });
}

function emitProgress(progress) {
  sendEvent('launcher:progress', progress);
}

function getIconDataUri() {
  try {
    const iconPath = path.join(__dirname, '..', '..', 'assets', 'icon.png');
    const b64 = fs.readFileSync(iconPath).toString('base64');
    return `data:image/png;base64,${b64}`;
  } catch {
    return 'Redstone_Block';
  }
}

function getActivePackContext() {
  const config = configStore.get();
  const activePack = packManager.getActivePack(config.minecraftDir);
  return { config, activePack, gameDir: activePack.resolvedGameDir };
}

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 1180,
    height: 750,
    minWidth: 980,
    minHeight: 650,
    frame: false,
    show: false,
    backgroundColor: '#0b0c10',
    icon: path.join(__dirname, '..', '..', 'assets', 'icon.png'),
    webPreferences: {
      preload: path.join(__dirname, '..', 'preload', 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      spellcheck: false,
    },
  });

  mainWindow.loadFile(path.join(__dirname, '..', 'renderer', 'index.html'));

  mainWindow.once('ready-to-show', () => {
    mainWindow.show();
  });

  mainWindow.on('maximize', () => sendEvent('window:maximized', true));
  mainWindow.on('unmaximize', () => sendEvent('window:maximized', false));
}

function registerIpc() {
  // Window controls
  ipcMain.handle('window:minimize', () => mainWindow?.minimize());
  ipcMain.handle('window:maximize', () => {
    if (!mainWindow) return false;
    if (mainWindow.isMaximized()) mainWindow.unmaximize();
    else mainWindow.maximize();
    return mainWindow.isMaximized();
  });
  ipcMain.handle('window:close', () => mainWindow?.close());

  // System & config
  ipcMain.handle('app:bootstrap', async () => {
    const { config, activePack, gameDir } = getActivePackContext();
    const installs = detectMinecraftInstalls();
    const systemJavas = await detectAllSystemJavas();
    const javaInfo = systemJavas.find((j) => j.major >= 21) || null;
    const installedState = readInstalledState(gameDir);
    const totalRamGb = Math.max(4, Math.floor(os.totalmem() / (1024 ** 3)));

    return {
      launcherVersion: app.getVersion(),
      platform: process.platform,
      arch: process.arch,
      mcVersion: MC_VERSION,
      totalRamGb,
      config,
      installs,
      javaInfo,
      systemJavas,
      installedState,
      companionsMeta: COMPANION_MODS,
      performancePackDefaults: getPerformancePackDefaults(),
      auth: authManager.listPublic(),
      packs: packManager.listWithCounts(config.minecraftDir),
      activePackContents: packManager.scanPackContents(activePack.resolvedGameDir),
      javaRuntimes: javaManager.getCatalogWithState(config.javaPath),
      jvmPresets: JVM_PRESETS,
      instancePresets: powerTools.INSTANCE_PRESETS,
      neonProfiles: powerTools.listNeonProfiles(gameDir),
      pendingCliLaunch,
      isGameRunning: Boolean(activeGameProcess),
    };
  });

  // ---- Custom Java Runtimes (GraalVM 21/25, Zulu, Temurin, Corretto, Liberica) ----
  ipcMain.handle('java:install', async (_event, { runtimeId, activate = true, applyFlags = true }) => {
    const installed = await javaManager.installRuntime(runtimeId, emitProgress, emitLog);
    let config = configStore.get();
    if (activate) {
      const catalogItem = javaManager.getCatalogWithState(installed.javaPath).find((r) => r.id === runtimeId);
      const patch = { javaPath: installed.javaPath };
      if (applyFlags && catalogItem?.recommendedArgs) {
        patch.jvmArgs = catalogItem.recommendedArgs;
      }
      config = configStore.update(patch);
    }
    return {
      installed,
      config,
      javaRuntimes: javaManager.getCatalogWithState(config.javaPath),
    };
  });

  ipcMain.handle('java:use', (_event, { runtimeId, applyFlags = false }) => {
    const list = javaManager.getCatalogWithState(configStore.get().javaPath);
    const target = list.find((r) => r.id === runtimeId);
    if (!target || !target.installed || !target.javaPath) {
      throw new Error('Runtime is not installed yet.');
    }
    const patch = { javaPath: target.javaPath };
    if (applyFlags && target.recommendedArgs) {
      patch.jvmArgs = target.recommendedArgs;
    }
    const config = configStore.update(patch);
    emitLog(`Active Java runtime switched to ${target.name} (${target.javaPath})`, 'success');
    return {
      config,
      javaRuntimes: javaManager.getCatalogWithState(config.javaPath),
    };
  });

  ipcMain.handle('java:remove', (_event, runtimeId) => {
    const before = javaManager.getCatalogWithState(configStore.get().javaPath).find((r) => r.id === runtimeId);
    javaManager.removeRuntime(runtimeId);
    let config = configStore.get();
    if (before?.active) {
      config = configStore.update({ javaPath: '' });
    }
    emitLog(`Removed Java runtime ${runtimeId}.`);
    return {
      config,
      javaRuntimes: javaManager.getCatalogWithState(config.javaPath),
    };
  });

  ipcMain.handle('java:detectSystem', async () => {
    return detectAllSystemJavas();
  });

  ipcMain.handle('java:autoTuneJvm', async (_event, { ramGb, apply = true } = {}) => {
    const config = configStore.get();
    const totalRamGb = Math.max(4, Math.floor(os.totalmem() / (1024 ** 3)));
    const { activePack } = getActivePackContext();
    const systemJavas = await detectAllSystemJavas();
    const managed = javaManager.getCatalogWithState(config.javaPath);
    const resolvedJava = resolveBestJavaForMcVersion(
      activePack.mcVersion || MC_VERSION,
      managed,
      systemJavas
    );
    const javaMajor = resolvedJava?.major || recommendedJavaMajorForMc(activePack.mcVersion || MC_VERSION);
    const tuned = getRamAwareJvmPreset(totalRamGb, ramGb || config.ramGb, javaMajor);
    let updatedConfig = config;
    if (apply) {
      updatedConfig = configStore.update({
        ramGb: tuned.recommendedRamGb,
        jvmArgs: tuned.jvmArgs,
      });
      emitLog(
        `Auto-tuned RAM to ${tuned.recommendedRamGb} GB & ${tuned.presetName} (${tuned.gcLabel}) for Java ${javaMajor}.`,
        'success'
      );
    }
    return { tuned, config: updatedConfig };
  });

  ipcMain.handle('config:update', (_event, patch) => {
    const next = configStore.update(patch);
    const activePack = packManager.getActivePack(next.minecraftDir);
    const installedState = readInstalledState(activePack.resolvedGameDir);
    return {
      config: next,
      installedState,
      packs: packManager.listWithCounts(next.minecraftDir),
      activePackContents: packManager.scanPackContents(activePack.resolvedGameDir),
      javaRuntimes: javaManager.getCatalogWithState(next.javaPath),
    };
  });

  ipcMain.handle('dialog:pickMinecraftDir', async () => {
    const res = await dialog.showOpenDialog(mainWindow, {
      title: 'Select Minecraft Directory',
      properties: ['openDirectory'],
      defaultPath: configStore.get().minecraftDir,
    });
    if (res.canceled || !res.filePaths.length) return null;
    const chosen = res.filePaths[0];
    const config = configStore.update({ minecraftDir: chosen });
    const activePack = packManager.getActivePack(chosen);
    return {
      config,
      installedState: readInstalledState(activePack.resolvedGameDir),
      packs: packManager.listWithCounts(chosen),
      activePackContents: packManager.scanPackContents(activePack.resolvedGameDir),
    };
  });

  ipcMain.handle('dialog:pickJavaPath', async () => {
    const isWin = process.platform === 'win32';
    const res = await dialog.showOpenDialog(mainWindow, {
      title: 'Select Java 21+ Executable',
      properties: ['openFile'],
      filters: isWin ? [{ name: 'Java Executable', extensions: ['exe'] }] : undefined,
    });
    if (res.canceled || !res.filePaths.length) return null;
    const config = configStore.update({ javaPath: res.filePaths[0] });
    return {
      config,
      javaRuntimes: javaManager.getCatalogWithState(config.javaPath),
    };
  });

  ipcMain.handle('shell:openFolder', async (_event, kind) => {
    const { gameDir } = getActivePackContext();
    let target = gameDir;
    if (kind === 'mods') target = path.join(gameDir, 'mods');
    if (kind === 'shaderpacks') target = path.join(gameDir, 'shaderpacks');
    if (kind === 'resourcepacks') target = path.join(gameDir, 'resourcepacks');
    if (kind === 'profiles') target = path.join(gameDir, 'config', 'neon-client', 'profiles');
    await fs.promises.mkdir(target, { recursive: true });
    await shell.openPath(target);
    return true;
  });

  ipcMain.handle('shell:openExternal', async (_event, url) => {
    if (typeof url === 'string' && /^https?:\/\//i.test(url)) {
      await shell.openExternal(url);
    }
    return true;
  });

  // ---- Modpack Management (Create, Select, Delete, Import, Inspect Files) ----
  ipcMain.handle('packs:list', () => {
    const { config, gameDir } = getActivePackContext();
    return {
      packs: packManager.listWithCounts(config.minecraftDir),
      activePackContents: packManager.scanPackContents(gameDir),
      installedState: readInstalledState(gameDir),
    };
  });

  ipcMain.handle('packs:setActive', (_event, packId) => {
    const config = configStore.get();
    const packs = packManager.setActivePack(packId, config.minecraftDir);
    const activePack = packManager.getActivePack(config.minecraftDir);
    return {
      packs,
      activePackContents: packManager.scanPackContents(activePack.resolvedGameDir),
      installedState: readInstalledState(activePack.resolvedGameDir),
    };
  });

  ipcMain.handle('packs:create', (_event, payload) => {
    const config = configStore.get();
    const res = packManager.createCustomPack(payload || {}, config.minecraftDir);
    emitLog(`Created custom modpack "${res.pack.name}" (${res.pack.gameDir})`, 'success');
    return {
      ...res,
      activePackContents: packManager.scanPackContents(res.pack.gameDir),
      installedState: readInstalledState(res.pack.gameDir),
    };
  });

  ipcMain.handle('packs:update', (_event, { packId, patch }) => {
    const config = configStore.get();
    const packs = packManager.updatePack(packId, patch || {}, config.minecraftDir);
    return { packs };
  });

  ipcMain.handle('packs:delete', (_event, packId) => {
    const config = configStore.get();
    const packs = packManager.deletePack(packId, config.minecraftDir);
    const activePack = packManager.getActivePack(config.minecraftDir);
    emitLog(`Deleted modpack ${packId}.`);
    return {
      packs,
      activePackContents: packManager.scanPackContents(activePack.resolvedGameDir),
      installedState: readInstalledState(activePack.resolvedGameDir),
    };
  });

  ipcMain.handle('packs:toggleFile', (_event, { subDir, filename }) => {
    const { config, gameDir } = getActivePackContext();
    const activePackContents = packManager.togglePackFile(gameDir, subDir, filename);
    return {
      activePackContents,
      packs: packManager.listWithCounts(config.minecraftDir),
    };
  });

  ipcMain.handle('packs:removeFile', (_event, { subDir, filename }) => {
    const { config, gameDir } = getActivePackContext();
    const activePackContents = packManager.removePackFile(gameDir, subDir, filename);
    return {
      activePackContents,
      packs: packManager.listWithCounts(config.minecraftDir),
      installedState: readInstalledState(gameDir),
    };
  });

  ipcMain.handle('packs:importLocalArchive', async (_event, { includeNeonClient = true } = {}) => {
    const picked = await dialog.showOpenDialog(mainWindow, {
      title: 'Import Modrinth (.mrpack) or CurseForge (.zip) Modpack',
      properties: ['openFile'],
      filters: [{ name: 'Modpack Archives', extensions: ['mrpack', 'zip'] }],
    });
    if (picked.canceled || !picked.filePaths.length) return null;

    const filePath = picked.filePaths[0];
    const buf = await fs.promises.readFile(filePath);
    const config = configStore.get();
    const isMrpack = filePath.toLowerCase().endsWith('.mrpack');

    let res;
    if (isMrpack) {
      res = await packManager.importModrinthModpack({
        mrpackBuffer: buf,
        includeNeonClient,
        defaultMcDir: config.minecraftDir,
        onProgress: emitProgress,
        log: emitLog,
      });
    } else {
      res = await packManager.importCurseForgeModpack({
        apiKey: config.curseforgeApiKey,
        zipBuffer: buf,
        includeNeonClient,
        defaultMcDir: config.minecraftDir,
        onProgress: emitProgress,
        log: emitLog,
      });
    }

    emitProgress({ stage: 'idle', label: `Imported "${res.pack.name}"!`, percent: 100 });
    return {
      pack: res.pack,
      packs: res.state,
      activePackContents: packManager.scanPackContents(res.pack.gameDir),
      installedState: readInstalledState(res.pack.gameDir),
    };
  });

  ipcMain.handle('packs:setAllEnabled', (_event, { subDir, enabled }) => {
    const { config, gameDir } = getActivePackContext();
    const activePackContents = packManager.setAllPackFilesEnabled(gameDir, subDir, Boolean(enabled));
    emitLog(`${enabled ? 'Enabled' : 'Disabled'} all files in ${subDir}/`);
    return {
      activePackContents,
      packs: packManager.listWithCounts(config.minecraftDir),
      installedState: readInstalledState(gameDir),
    };
  });

  ipcMain.handle('packs:addLocalFile', async (_event, { subDir = 'mods' } = {}) => {
    const { config, gameDir } = getActivePackContext();
    const exts = subDir === 'mods' ? ['jar'] : ['zip'];
    const picked = await dialog.showOpenDialog(mainWindow, {
      title: `Import Local File into ${subDir}/`,
      properties: ['openFile', 'multiSelections'],
      filters: [{ name: `${subDir} Files`, extensions: exts }],
    });
    if (picked.canceled || !picked.filePaths.length) return { canceled: true };
    let activePackContents;
    for (const filePath of picked.filePaths) {
      activePackContents = packManager.importLocalPackFile(gameDir, subDir, filePath);
    }
    emitLog(`Added ${picked.filePaths.length} local file(s) to ${subDir}/.`, 'success');
    return {
      canceled: false,
      added: picked.filePaths.length,
      activePackContents,
      packs: packManager.listWithCounts(config.minecraftDir),
      installedState: readInstalledState(gameDir),
    };
  });

  ipcMain.handle('packs:exportMrpack', async (_event, { packId, includeDisabled = false, includeConfigs = true } = {}) => {
    const { config, activePack } = getActivePackContext();
    const targetPack = packId ? (packManager.getPack(packId) || activePack) : activePack;
    const safeSlug = String(targetPack.name || 'neon-modpack')
      .toLowerCase()
      .replace(/[^a-z0-9_-]+/g, '-')
      .replace(/^-+|-+$/g, '') || 'neon-modpack';
    const picked = await dialog.showSaveDialog(mainWindow, {
      title: `Export "${targetPack.name}" as Modrinth Modpack (.mrpack)`,
      defaultPath: `${safeSlug}.mrpack`,
      filters: [{ name: 'Modrinth Modpack', extensions: ['mrpack'] }],
    });
    if (picked.canceled || !picked.filePath) return { canceled: true };
    emitProgress({ stage: 'modpack', label: `Exporting ${targetPack.name}.mrpack...`, percent: 45 });
    const res = await packManager.exportModrinthModpack(targetPack.id, picked.filePath, {
      defaultMcDir: config.minecraftDir,
      includeDisabled: Boolean(includeDisabled),
      includeConfigs: includeConfigs !== false,
      lookupModrinth: true,
    });
    emitProgress({ stage: 'idle', label: `Exported ${path.basename(res.outPath)}`, percent: 100 });
    emitLog(`Exported Modrinth modpack "${res.packName}" (${res.indexedMods} Modrinth refs, ${res.overrideFiles} override files) to ${res.outPath}`, 'success');
    return { canceled: false, ...res };
  });

  // ---- Modrinth & CurseForge Content Browser (Mods, Shaders, Resource Packs, Modpacks) ----
  ipcMain.handle('content:search', async (_event, { source = 'modrinth', query = '', type = 'mod' }) => {
    const { config, activePack } = getActivePackContext();
    const mcVer = activePack.mcVersion || MC_VERSION;
    if (source === 'all') {
      const items = await searchUnified({
        apiKey: config.curseforgeApiKey,
        query,
        type,
        mcVersion: mcVer,
      });
      return { source, type, items };
    }
    if (source === 'curseforge') {
      const items = await searchCurseForge({
        apiKey: config.curseforgeApiKey,
        query,
        type,
        mcVersion: mcVer,
      });
      return { source, type, items };
    }
    const items = await searchModrinth({ query, type, mcVersion: mcVer });
    return { source, type, items };
  });

  ipcMain.handle('content:install', async (_event, { source, item, type, includeNeonClient = true }) => {
    const { config, activePack, gameDir } = getActivePackContext();

    if (type === 'modpack') {
      const res =
        source === 'curseforge'
          ? await packManager.importCurseForgeModpack({
              apiKey: config.curseforgeApiKey,
              item,
              includeNeonClient,
              defaultMcDir: config.minecraftDir,
              onProgress: emitProgress,
              log: emitLog,
            })
          : await packManager.importModrinthModpack({
              item,
              includeNeonClient,
              defaultMcDir: config.minecraftDir,
              onProgress: emitProgress,
              log: emitLog,
            });
      emitProgress({ stage: 'idle', label: `Pulled modpack "${res.pack.name}"!`, percent: 100 });
      return {
        isModpack: true,
        pack: res.pack,
        packs: res.state,
        activePackContents: packManager.scanPackContents(res.pack.gameDir),
        installedState: readInstalledState(res.pack.gameDir),
      };
    }

    const installedItem = await installContentItem({
      source,
      apiKey: config.curseforgeApiKey,
      gameDir,
      item,
      type,
      mcVersion: activePack.mcVersion || MC_VERSION,
      onProgress: emitProgress,
      log: emitLog,
    });
    emitProgress({ stage: 'idle', label: `Added ${item.title}!`, percent: 100 });
    return {
      isModpack: false,
      installedItem,
      packs: packManager.listWithCounts(config.minecraftDir),
      activePackContents: packManager.scanPackContents(gameDir),
    };
  });

  // ---- Authentication (Microsoft OAuth, User Access Token, Offline) ----
  ipcMain.handle('auth:loginMicrosoft', async () => {
    const res = await authManager.loginWithMicrosoft(BrowserWindow, mainWindow, emitLog);
    const config = configStore.update({ launchMode: 'direct', username: res.account.username });
    return { ...res, config };
  });

  ipcMain.handle('auth:loginToken', async (_event, payload) => {
    const res = await authManager.loginWithToken(payload || {}, emitLog);
    const config = configStore.update({ launchMode: 'direct', username: res.account.username });
    return { ...res, config };
  });

  ipcMain.handle('auth:addOffline', async (_event, username) => {
    const res = authManager.addOfflineAccount(username, emitLog);
    const config = configStore.update({ username: res.account.username });
    return { ...res, config };
  });

  ipcMain.handle('auth:setActive', (_event, accountId) => {
    const state = authManager.setActiveAccount(accountId);
    const active = authManager.getActivePublic();
    const config = active ? configStore.update({ username: active.username }) : configStore.get();
    return { state, config };
  });

  ipcMain.handle('auth:remove', (_event, accountId) => {
    const state = authManager.removeAccount(accountId);
    return { state };
  });

  // ---- Skin Studio & Capes ----
  ipcMain.handle('skin:getActiveTexture', async () => {
    const active = authManager.getActivePublic();
    if (!active) return { dataUri: null, variant: 'classic' };

    if (active.localSkinPath && fs.existsSync(active.localSkinPath)) {
      try {
        const local = await readLocalSkinFile(active.localSkinPath);
        return { dataUri: local.dataUri, variant: active.skinVariant || 'classic', source: 'local' };
      } catch {
        // fall through to remote skinUrl
      }
    }
    if (active.skinUrl) {
      try {
        const dataUri = await fetchTextureAsDataUri(active.skinUrl);
        return { dataUri, variant: active.skinVariant || 'classic', source: 'mojang' };
      } catch (err) {
        emitLog(`Could not load Mojang skin texture: ${err.message}`, 'warn');
      }
    }
    return { dataUri: null, variant: active.skinVariant || 'classic', source: 'default' };
  });

  ipcMain.handle('skin:pickFile', async () => {
    const res = await dialog.showOpenDialog(mainWindow, {
      title: 'Select Minecraft Skin (.png, 64x64 or 64x32)',
      properties: ['openFile'],
      filters: [{ name: 'Minecraft Skin PNG', extensions: ['png'] }],
    });
    if (res.canceled || !res.filePaths.length) return null;
    const loaded = await readLocalSkinFile(res.filePaths[0]);
    return {
      filePath: loaded.filePath,
      width: loaded.width,
      height: loaded.height,
      dataUri: loaded.dataUri,
    };
  });

  ipcMain.handle('skin:importUsername', async (_event, username) => {
    emitLog(`Importing skin from Mojang player "${username}"...`);
    const fetched = await fetchSkinByUsername(username);
    const skinsDir = path.join(app.getPath('userData'), 'skins');
    await fs.promises.mkdir(skinsDir, { recursive: true });
    const savedPath = path.join(skinsDir, `import-${fetched.username.toLowerCase()}.png`);
    await fs.promises.writeFile(savedPath, fetched.buffer);
    return {
      filePath: savedPath,
      username: fetched.username,
      variant: fetched.variant,
      dataUri: fetched.dataUri,
    };
  });

  ipcMain.handle('skin:apply', async (_event, { filePath, variant }) => {
    if (!filePath || !fs.existsSync(filePath)) {
      throw new Error('Choose a PNG skin file or import a player skin first.');
    }
    const loaded = await readLocalSkinFile(filePath);
    const normalizedVariant = variant === 'slim' ? 'slim' : 'classic';
    const active = authManager.getActivePublic();

    const skinsDir = path.join(app.getPath('userData'), 'skins');
    await fs.promises.mkdir(skinsDir, { recursive: true });
    const persistedPath = path.join(skinsDir, `${(active?.username || 'default').toLowerCase()}.png`);
    await fs.promises.writeFile(persistedPath, loaded.buffer);

    if (active && active.canEditMojangSkin) {
      const creds = await authManager.resolveLaunchCredentials(emitLog);
      emitLog(`Uploading ${normalizedVariant} skin to Mojang for ${active.username}...`);
      const updated = await uploadSkinBufferToMojang(creds.accessToken, loaded.buffer, normalizedVariant);
      authManager.updateActiveProfileMeta({
        skinUrl: updated.skinUrl,
        skinVariant: updated.skinVariant,
        localSkinPath: persistedPath,
      });
      emitLog(`Skin updated on Mojang for ${active.username}!`, 'success');
      return {
        uploadedToMojang: true,
        auth: authManager.listPublic(),
        dataUri: loaded.dataUri,
        variant: updated.skinVariant,
      };
    }

    if (active) {
      authManager.updateActiveProfileMeta({
        skinVariant: normalizedVariant,
        localSkinPath: persistedPath,
      });
    }
    emitLog(`Saved local skin preview (${normalizedVariant}). Sign in with Microsoft or a Mojang User Token to sync to Mojang servers.`);
    return {
      uploadedToMojang: false,
      auth: authManager.listPublic(),
      dataUri: loaded.dataUri,
      variant: normalizedVariant,
    };
  });

  ipcMain.handle('skin:setCape', async (_event, capeId) => {
    const active = authManager.getActivePublic();
    if (!active || !active.canEditMojangSkin) {
      throw new Error('Sign in with Microsoft or a verified Mojang token to equip capes.');
    }
    const creds = await authManager.resolveLaunchCredentials(emitLog);
    const res = await setMojangCape(creds.accessToken, capeId || null);
    const updatedCapes = (active.capes || []).map((c) => ({
      ...c,
      active: Boolean(res.activeCapeId && c.id === res.activeCapeId),
    }));
    authManager.updateActiveProfileMeta({
      capes: updatedCapes,
      activeCapeId: res.activeCapeId,
    });
    emitLog(res.activeCapeId ? 'Equipped Mojang cape!' : 'Hidden Mojang cape.', 'success');
    return { auth: authManager.listPublic() };
  });

  // ---- Mod Releases & Performance Pack Sync ----
  ipcMain.handle('mod:checkReleases', async () => {
    emitLog('Checking GitHub for Neon-Client releases...');
    const { gameDir } = getActivePackContext();
    try {
      cachedModReleases = await fetchModReleases();
      const installed = readInstalledState(gameDir);
      const latestWithJar = cachedModReleases.find((r) => r.jarAsset) || cachedModReleases[0] || null;
      const updateAvailable =
        Boolean(latestWithJar) &&
        (!installed.installedTag || compareVersions(latestWithJar.tag, installed.installedTag) > 0);

      emitLog(
        latestWithJar
          ? `Latest Neon-Client release: ${latestWithJar.tag} (installed in pack: ${installed.installedTag || 'none'})`
          : 'No Neon-Client releases found.'
      );
      return {
        releases: cachedModReleases,
        latest: latestWithJar,
        installed,
        updateAvailable,
      };
    } catch (err) {
      emitLog(`Failed to check mod releases: ${err.message}`, 'error');
      return {
        releases: cachedModReleases,
        latest: cachedModReleases[0] || null,
        installed: readInstalledState(gameDir),
        updateAvailable: false,
        error: err.message,
      };
    }
  });

  ipcMain.handle('mod:install', async (_event, tag) => {
    const { config, gameDir } = getActivePackContext();
    if (cachedModReleases.length === 0) {
      cachedModReleases = await fetchModReleases();
    }
    const targetRelease =
      !tag || tag === 'latest'
        ? cachedModReleases.find((r) => r.jarAsset) || cachedModReleases[0]
        : cachedModReleases.find((r) => r.tag === tag);

    if (!targetRelease) {
      throw new Error(`Release "${tag}" not found.`);
    }

    const installed = await installModRelease(gameDir, targetRelease, emitProgress, emitLog);
    emitProgress({ stage: 'idle', label: `Installed Neon-Client ${targetRelease.tag}`, percent: 100 });
    return {
      installed,
      release: targetRelease,
      packs: packManager.listWithCounts(config.minecraftDir),
      activePackContents: packManager.scanPackContents(gameDir),
    };
  });

  ipcMain.handle('mod:syncPerformancePack', async () => {
    const { config, activePack, gameDir } = getActivePackContext();
    try {
      const snapRoot = path.join(app.getPath('userData'), 'snapshots');
      powerTools.createSnapshot(snapRoot, activePack.id, gameDir, 'pre-sync');
      emitLog(`Created automatic pre-sync snapshot for "${activePack.name}".`);
    } catch (err) {
      emitLog(`Pre-sync snapshot skipped: ${err.message}`, 'warn');
    }
    emitLog(`Syncing Neon Performance Pack into ${gameDir}...`);
    const results = await syncAllCompanions(gameDir, config.companions, emitProgress, emitLog);
    const installed = readInstalledState(gameDir);
    emitProgress({ stage: 'idle', label: 'Neon Performance Pack synced!', percent: 100 });
    emitLog(`Neon Performance Pack ready (${Object.keys(installed.companions || {}).length} mods synced).`, 'success');
    return {
      installed,
      results,
      packs: packManager.listWithCounts(config.minecraftDir),
      activePackContents: packManager.scanPackContents(gameDir),
    };
  });

  // ---- Launcher Self-Updater ----
  ipcMain.handle('launcher:checkUpdate', async () => {
    emitLog(`Checking for Neon Client Launcher updates (current v${app.getVersion()})...`);
    try {
      cachedLauncherUpdate = await checkLauncherUpdate(app.getVersion());
      if (cachedLauncherUpdate?.updateAvailable) {
        emitLog(`Launcher update available: v${cachedLauncherUpdate.latestVersion}!`, 'success');
      } else {
        emitLog(`Launcher is up to date (v${app.getVersion()}).`);
      }
      return cachedLauncherUpdate || { updateAvailable: false, currentVersion: app.getVersion() };
    } catch (err) {
      emitLog(`Launcher update check failed: ${err.message}`, 'warn');
      return { updateAvailable: false, currentVersion: app.getVersion(), error: err.message };
    }
  });

  ipcMain.handle('launcher:downloadUpdate', async () => {
    if (!cachedLauncherUpdate || !cachedLauncherUpdate.updateAvailable) {
      cachedLauncherUpdate = await checkLauncherUpdate(app.getVersion());
    }
    downloadedLauncherUpdatePath = await downloadLauncherUpdate(
      cachedLauncherUpdate,
      emitProgress,
      emitLog
    );
    return { ready: true, path: downloadedLauncherUpdatePath, info: cachedLauncherUpdate };
  });

  ipcMain.handle('launcher:applyUpdate', async () => {
    if (!downloadedLauncherUpdatePath) {
      throw new Error('No downloaded launcher update ready to apply.');
    }
    return applyLauncherUpdate(downloadedLauncherUpdatePath, app, shell, emitLog);
  });

  // ---- Phase 2: External Launcher Importers (Prism, Modrinth App, ATLauncher, CurseForge) ----
  ipcMain.handle('importers:discover', () => importers.discoverExternalInstances());
  ipcMain.handle('importers:import', async (_e, payload = {}) => {
    let sourceDir = payload.sourceDir;
    if (!sourceDir || sourceDir === '__pick__') {
      const res = await dialog.showOpenDialog(mainWindow, {
        title: 'Select External Instance Folder (Prism / Modrinth / ATLauncher / CurseForge)',
        properties: ['openDirectory'],
      });
      if (res.canceled || !res.filePaths[0]) return { canceled: true };
      sourceDir = res.filePaths[0];
    }
    const config = configStore.get();
    const result = importers.importExternalInstance(sourceDir, packManager, {
      name: payload.name,
      launcher: payload.launcher || 'External Launcher',
      mcVersion: payload.mcVersion,
      includeNeonClient: payload.includeNeonClient !== false,
      usePerformanceBase: Boolean(payload.usePerformanceBase),
    });
    emitLog(`Imported "${result.pack.name}" (${result.copiedDirs} folders, ${result.copiedFiles} files copied read-only).`, 'success');
    const activePack = packManager.getActivePack(config.minecraftDir);
    return {
      ...result,
      packs: packManager.listWithCounts(config.minecraftDir),
      activePackContents: packManager.scanPackContents(activePack.resolvedGameDir),
    };
  });

  // ---- Phase 3: Power Tools (Presets, Conflicts, Snapshots, Crash Analyzer, Sync, Dedupe, Shortcuts) ----
  const getSnapshotsDir = () => path.join(app.getPath('userData'), 'snapshots');
  const getSharedSettingsDir = () => path.join(app.getPath('userData'), 'shared-settings');
  const getSharedCacheDir = () => path.join(app.getPath('userData'), 'shared-cache');

  ipcMain.handle('tools:applyPreset', (_e, { presetId, createNewPack = false, packName = '' }) => {
    const preset = powerTools.INSTANCE_PRESETS.find((p) => p.id === presetId);
    if (!preset) throw new Error('Unknown starter preset.');
    let config = configStore.get();
    if (preset.companions) {
      config = configStore.update({ companions: preset.companions });
    }
    if (createNewPack) {
      packManager.createCustomPack(
        {
          name: packName || preset.name,
          description: preset.summary,
          includeNeonClient: preset.includeNeonClient,
          usePerformanceBase: preset.usePerformanceBase,
        },
        config.minecraftDir
      );
    }
    const activePack = packManager.getActivePack(config.minecraftDir);
    emitLog(`Applied starter preset "${preset.name}".`, 'success');
    return {
      config,
      packs: packManager.listWithCounts(config.minecraftDir),
      activePackContents: packManager.scanPackContents(activePack.resolvedGameDir),
    };
  });

  ipcMain.handle('tools:conflicts', () => {
    const { gameDir } = getActivePackContext();
    return powerTools.analyzeModConflicts(gameDir);
  });

  ipcMain.handle('tools:snapshots:list', () => {
    const { activePack } = getActivePackContext();
    return powerTools.listSnapshots(getSnapshotsDir(), activePack.id);
  });

  ipcMain.handle('tools:snapshots:create', (_e, label = 'manual') => {
    const { activePack, gameDir } = getActivePackContext();
    const snap = powerTools.createSnapshot(getSnapshotsDir(), activePack.id, gameDir, label);
    emitLog(`Created snapshot "${snap.id}" (${snap.modsCount} mods, ${snap.configCount} configs).`, 'success');
    return {
      snapshot: snap,
      snapshots: powerTools.listSnapshots(getSnapshotsDir(), activePack.id),
    };
  });

  ipcMain.handle('tools:snapshots:restore', (_e, snapshotId) => {
    const { config, activePack, gameDir } = getActivePackContext();
    powerTools.restoreSnapshot(getSnapshotsDir(), activePack.id, snapshotId, gameDir);
    emitLog(`Rolled back "${activePack.name}" to snapshot ${snapshotId}.`, 'success');
    return {
      restored: snapshotId,
      packs: packManager.listWithCounts(config.minecraftDir),
      activePackContents: packManager.scanPackContents(gameDir),
    };
  });

  ipcMain.handle('tools:crash:analyze', () => {
    const { gameDir } = getActivePackContext();
    return powerTools.getLatestCrashAnalysis(gameDir, recentGameLogs.join('\n'));
  });

  ipcMain.handle('tools:sync:now', (_e, direction = 'capture') => {
    const { config, activePack, gameDir } = getActivePackContext();
    const opts = { ...config.syncSettings, enabled: true };
    if (direction === 'push') {
      const packs = packManager.listWithCounts(config.minecraftDir).packs;
      let total = 0;
      for (const pk of packs) {
        total += powerTools.syncSettingsToInstance(getSharedSettingsDir(), pk.resolvedGameDir, opts).synced.length;
      }
      emitLog(`Pushed shared settings to ${packs.length} instance(s) (${total} file updates).`, 'success');
      return { direction, count: total };
    }
    const res = powerTools.captureSettingsFromInstance(getSharedSettingsDir(), gameDir, opts);
    emitLog(`Captured ${res.captured.length} settings file(s) from "${activePack.name}" to shared sync store.`, 'success');
    return { direction, captured: res.captured };
  });

  ipcMain.handle('tools:dedupe', () => {
    const config = configStore.get();
    const dirs = packManager.listWithCounts(config.minecraftDir).packs.map((p) => p.resolvedGameDir);
    const res = powerTools.deduplicateInstances(getSharedCacheDir(), dirs);
    emitLog(`Storage deduplication scanned ${res.filesScanned} JARs, deduplicated ${res.filesDeduplicated} (${(res.bytesSaved / (1024 * 1024)).toFixed(2)} MB saved).`, 'success');
    return res;
  });

  ipcMain.handle('tools:shortcut', (_e, { serverAddress = '' } = {}) => {
    const { activePack } = getActivePackContext();
    const res = powerTools.createDesktopShortcut({
      packId: activePack.id,
      packName: activePack.name,
      serverAddress,
    });
    emitLog(`Created desktop shortcut: ${res.filePath}`, 'success');
    return res;
  });

  ipcMain.handle('tools:clearCliLaunch', () => {
    pendingCliLaunch = null;
    return true;
  });

  // ---- Batch 1 Power Tools: Modrinth Updater, Exports Viewer, Duplicate Fixer, Worlds & Profiles ----
  ipcMain.handle('tools:mods:checkUpdates', async () => {
    const { activePack, gameDir } = getActivePackContext();
    const mcVer = activePack.mcVersion || MC_VERSION;
    emitLog(`Checking Modrinth for updates across mods in "${activePack.name}" (${mcVer})...`);
    const res = await powerTools.checkModrinthModUpdates(gameDir, mcVer);
    emitLog(`Modrinth updater found ${res.updates.length} update(s) out of ${res.scanned} JAR(s).`, res.updates.length ? 'success' : undefined);
    return res;
  });

  ipcMain.handle('tools:mods:applyUpdates', async (_event, { updates = [], createBackup = true } = {}) => {
    const { config, activePack, gameDir } = getActivePackContext();
    emitProgress({ stage: 'mods', label: `Updating ${updates.length} mod(s)...`, percent: 35 });
    const res = await powerTools.applyModrinthModUpdates(gameDir, updates, {
      createBackup,
      snapshotsRoot: getSnapshotsDir(),
      packId: activePack.id,
    });
    emitProgress({ stage: 'idle', label: `Updated ${res.updated.length} mod(s)`, percent: 100 });
    emitLog(`Applied ${res.updated.length} mod update(s) in "${activePack.name}" (${res.failed.length} failed).`, res.failed.length ? 'warn' : 'success');
    return {
      ...res,
      packs: packManager.listWithCounts(config.minecraftDir),
      activePackContents: packManager.scanPackContents(gameDir),
      installedState: readInstalledState(gameDir),
    };
  });

  ipcMain.handle('tools:mods:disableDuplicates', () => {
    const { config, activePack, gameDir } = getActivePackContext();
    const res = powerTools.disableDuplicateMods(gameDir);
    const analysis = powerTools.analyzeModConflicts(gameDir);
    emitLog(`Disabled ${res.disabled.length} duplicate mod JAR(s) in "${activePack.name}".`, res.disabled.length ? 'success' : undefined);
    return {
      ...res,
      analysis,
      packs: packManager.listWithCounts(config.minecraftDir),
      activePackContents: packManager.scanPackContents(gameDir),
    };
  });

  ipcMain.handle('tools:exports:list', () => {
    const { gameDir } = getActivePackContext();
    return powerTools.listNeonExports(gameDir);
  });

  ipcMain.handle('tools:exports:read', (_event, filePath) => {
    const { gameDir } = getActivePackContext();
    return powerTools.readNeonExport(filePath, gameDir);
  });

  ipcMain.handle('tools:worlds:list', (_event, { packId } = {}) => {
    const { config, activePack, gameDir } = getActivePackContext();
    const targetPack = packId ? (packManager.getPack(packId) || activePack) : activePack;
    const targetGameDir = targetPack.resolvedGameDir || (targetPack.id === 'neon-performance' && !targetPack.gameDir ? config.minecraftDir : targetPack.gameDir) || gameDir;
    return {
      packId: targetPack.id,
      worlds: powerTools.listWorlds(targetGameDir),
      backups: powerTools.listWorldBackups(targetGameDir),
    };
  });

  ipcMain.handle('tools:worlds:backup', (_event, { worldName, packId } = {}) => {
    const { config, activePack, gameDir } = getActivePackContext();
    const targetPack = packId ? (packManager.getPack(packId) || activePack) : activePack;
    const targetGameDir = targetPack.resolvedGameDir || (targetPack.id === 'neon-performance' && !targetPack.gameDir ? config.minecraftDir : targetPack.gameDir) || gameDir;
    const res = powerTools.backupWorld(targetGameDir, worldName);
    emitLog(`Backed up world "${res.worldName}" -> ${res.archiveName} (${(res.size / 1024).toFixed(1)} KB).`, 'success');
    return {
      backup: res,
      backups: powerTools.listWorldBackups(targetGameDir),
    };
  });

  ipcMain.handle('tools:worlds:migrate', (_event, { sourcePackId, targetPackId, worldName, targetName = '', overwrite = false } = {}) => {
    const { config } = getActivePackContext();
    const resolvePackDir = (id) => {
      if (!id || id === 'neon-performance') {
        const p = packManager.getPack('neon-performance');
        return (p && p.gameDir) ? p.gameDir : config.minecraftDir;
      }
      const p = packManager.getPack(id);
      if (!p) throw new Error(`Modpack "${id}" not found.`);
      return p.gameDir;
    };
    const srcDir = resolvePackDir(sourcePackId);
    const dstDir = resolvePackDir(targetPackId);
    const res = powerTools.migrateWorldBetweenInstances(srcDir, dstDir, worldName, {
      targetName,
      overwrite: Boolean(overwrite),
      backupFirst: true,
    });
    emitLog(`Migrated world "${worldName}" -> "${res.worldName}" into destination instance.`, 'success');
    return res;
  });

  ipcMain.handle('tools:profiles:list', () => {
    const { gameDir } = getActivePackContext();
    return powerTools.listNeonProfiles(gameDir);
  });

  // ---- Quick-join servers ----
  ipcMain.handle('servers:list', () => configStore.get().servers || []);
  ipcMain.handle('servers:add', (_e, payload) => {
    const servers = extras.addServer(configStore.get().servers, payload);
    configStore.update({ servers });
    return servers;
  });
  ipcMain.handle('servers:remove', (_e, id) => {
    const servers = extras.removeServer(configStore.get().servers, String(id));
    configStore.update({ servers });
    return servers;
  });

  // ---- Screenshot library ----
  const shotSources = () => {
    const cfg = configStore.get();
    return packManager.listWithCounts(cfg.minecraftDir).packs.map((p) => ({
      packId: p.id,
      packName: p.name,
      gameDir: p.resolvedGameDir,
    }));
  };
  ipcMain.handle('shots:list', () => {
    const tagMap = configStore.get().screenshotTags || {};
    return extras.filterScreenshots(extras.listScreenshots(shotSources()), tagMap);
  });
  ipcMain.handle('shots:setTags', (_e, { file, tags }) => {
    if (!extras.isAllowedScreenshotPath(file, shotSources())) {
      throw new Error('Invalid screenshot path.');
    }
    const nextTags = extras.setScreenshotTags(configStore.get().screenshotTags || {}, file, tags);
    const config = configStore.update({ screenshotTags: nextTags });
    return {
      screenshotTags: config.screenshotTags,
      shots: extras.filterScreenshots(extras.listScreenshots(shotSources()), config.screenshotTags || {}),
    };
  });
  ipcMain.handle('shots:thumb', (_e, file) => {
    if (!extras.isAllowedScreenshotPath(file, shotSources())) return '';
    const img = nativeImage.createFromPath(file);
    if (img.isEmpty()) return '';
    return img.resize({ width: 360, quality: 'good' }).toDataURL();
  });
  ipcMain.handle('shots:full', (_e, file) => {
    if (!extras.isAllowedScreenshotPath(file, shotSources())) return '';
    return nativeImage.createFromPath(file).toDataURL();
  });
  ipcMain.handle('shots:copy', (_e, file) => {
    if (!extras.isAllowedScreenshotPath(file, shotSources())) return false;
    clipboard.writeImage(nativeImage.createFromPath(file));
    return true;
  });
  ipcMain.handle('shots:reveal', (_e, file) => {
    if (!extras.isAllowedScreenshotPath(file, shotSources())) return false;
    shell.showItemInFolder(file);
    return true;
  });
  ipcMain.handle('shots:delete', async (_e, file) => {
    if (!extras.isAllowedScreenshotPath(file, shotSources())) return false;
    await shell.trashItem(file);
    return true;
  });

  // ---- Main Play / Launch Pipeline (Active Modpack Aware!) ----
  ipcMain.handle('game:launch', async (_event, launchOpts = {}) => {
    if (activeGameProcess) {
      throw new Error('Minecraft is already running.');
    }

    const { config, activePack, gameDir } = getActivePackContext();
    const mcDir = config.minecraftDir;
    const targetMcVersion = activePack.mcVersion || MC_VERSION;
    const targetServer = launchOpts?.serverId
      ? (config.servers || []).find((x) => x.id === launchOpts.serverId)
      : null;
    const quickPlayAddr = launchOpts?.quickPlayAddress
      ? String(launchOpts.quickPlayAddress)
      : (targetServer?.address || '');
    const isLocalhost = extras.isLocalhostAddress(quickPlayAddr);
    const fastOfflineMode = Boolean(
      launchOpts?.offline || config.offlineMode || (config.fastLaunchLocalhost !== false && isLocalhost)
    );
    emitLog(
      `Starting launch sequence for pack "${activePack.name}" (MC ${targetMcVersion}, ${config.launchMode} mode${fastOfflineMode ? ', Fast/Offline' : ''})...`
    );

    // Step 0.5: Pre-launch Mod Dependency & Conflict Check
    if (!launchOpts?.skipDependencyCheck && !launchOpts?.forceLaunch) {
      const depReport = powerTools.checkModDependencies(gameDir);
      if (depReport.missing.length > 0) {
        emitLog(`Pre-launch check found ${depReport.missing.length} missing mod dependency/dependencies.`, 'warn');
        return {
          blockedByMissingDeps: true,
          missing: depReport.missing,
          issues: depReport.issues,
        };
      }
    }

    // Step 0.6: Apply Quick-Join Neon Profile Override if specified
    const requestedProfile = launchOpts?.neonProfile ?? targetServer?.neonProfile ?? '';
    if (requestedProfile) {
      powerTools.applyNeonProfileSelection(gameDir, requestedProfile);
      emitLog(`Queued Neon Client profile "${requestedProfile}" for this launch.`);
    }

    // Step 1: Ensure Neon-Client mod is installed & updated if enabled for this pack
    if (activePack.includeNeonClient !== false) {
      const installed = readInstalledState(gameDir);
      if (fastOfflineMode && installed.installedTag) {
        emitLog(`Fast/Offline launch: keeping installed Neon-Client ${installed.installedTag}.`);
      } else {
        if (cachedModReleases.length === 0) {
          try {
            cachedModReleases = await fetchModReleases();
          } catch (err) {
            emitLog(`Offline or GitHub unreachable: ${err.message}`, 'warn');
          }
        }

        const desiredRelease =
          config.selectedVersion === 'latest'
            ? cachedModReleases.find((r) => r.jarAsset)
            : cachedModReleases.find((r) => r.tag === config.selectedVersion && r.jarAsset);

        const needsInstall =
          desiredRelease &&
          (!installed.installedTag ||
            (config.autoUpdateMod && compareVersions(desiredRelease.tag, installed.installedTag) > 0) ||
            (config.selectedVersion !== 'latest' && installed.installedTag !== desiredRelease.tag));

        if (needsInstall) {
          await installModRelease(gameDir, desiredRelease, emitProgress, emitLog);
        } else if (!installed.installedTag) {
          throw new Error('Neon-Client JAR is not installed and could not be downloaded. Check internet connection.');
        } else {
          emitLog(`Neon-Client ${installed.installedTag} already synced in "${activePack.name}".`);
        }
      }
    }

    // Step 1.5: Auto-update Modrinth mods inside the active modpack on every launch (Feature #66)
    if (!fastOfflineMode && config.autoUpdatePackMods !== false && activePack.autoUpdateMods !== false) {
      emitProgress({ stage: 'mods', label: 'Checking modpack mods for updates...', percent: 12 });
      await powerTools.autoUpdatePackModsOnLaunch(gameDir, targetMcVersion, {
        enabled: config.autoUpdatePackMods !== false,
        packEnabled: activePack.autoUpdateMods !== false,
        offline: fastOfflineMode,
        snapshotsRoot: getSnapshotsDir(),
        packId: activePack.id,
        log: emitLog,
      });
    }

    // Step 2: Sync Fabric API + Neon Performance Pack if this pack uses the performance base
    if (activePack.usePerformanceBase) {
      if (fastOfflineMode) {
        emitLog('Fast/Offline launch: skipped remote companion update check.');
      } else {
        await syncAllCompanions(gameDir, config.companions, emitProgress, emitLog);
      }
    }

    // Step 3: Ensure Fabric Loader profile pointing to this pack's gameDir
    const fabricInfo = await ensureFabricProfile(
      mcDir,
      config.ramGb,
      config.jvmArgs,
      getIconDataUri(),
      emitProgress,
      emitLog,
      {
        mcVersion: targetMcVersion,
        gameDir,
        profileName: activePack.name,
        offline: fastOfflineMode,
      }
    );

    // Step 3.5: Cross-instance settings sync (push shared options.txt / servers.dat / hotbar.nbt)
    if (config.syncSettings?.enabled) {
      const syncRes = powerTools.syncSettingsToInstance(getSharedSettingsDir(), gameDir, config.syncSettings);
      if (syncRes.synced.length) {
        emitLog(`Synced shared settings (${syncRes.synced.join(', ')}) into "${activePack.name}".`);
      }
    }

    // Step 3.6: Per-instance & Auto-Java resolution (managed + system Javas)
    let effectiveJavaPath = config.javaPath;
    if (activePack.javaRuntimeId) {
      const matched = javaManager.getCatalogWithState(config.javaPath).find((r) => r.id === activePack.javaRuntimeId && r.installed);
      if (matched?.javaPath) {
        effectiveJavaPath = matched.javaPath;
        emitLog(`Using pack-assigned Java runtime: ${matched.name}`);
      }
    } else if (config.autoJava) {
      const sysJavas = await detectAllSystemJavas();
      const managedJavas = javaManager.getCatalogWithState(config.javaPath);
      const best = resolveBestJavaForMcVersion(targetMcVersion, managedJavas, sysJavas);
      if (best?.javaPath) {
        effectiveJavaPath = best.javaPath;
        emitLog(`Auto-Java selected ${best.name} (Java ${best.major}) for MC ${targetMcVersion} (needs Java ${recommendedJavaMajorForMc(targetMcVersion)}).`);
      }
    }

    // Step 4: Launch!
    if (config.launchMode === 'direct') {
      recentGameLogs = [];
      const credentials = await authManager.resolveLaunchCredentials(emitLog);
      activeGameProcess = await directLaunchMinecraft({
        mcDir,
        gameDir,
        fabricInfo,
        ramGb: config.ramGb,
        jvmArgs: config.jvmArgs,
        javaPath: effectiveJavaPath,
        username: config.username,
        credentials,
        quickPlayServer: quickPlayAddr,
        onProgress: emitProgress,
        onLog: (line) => {
          recentGameLogs.push(line);
          if (recentGameLogs.length > 400) recentGameLogs.shift();
          emitLog(line, line.startsWith('[STDERR]') ? 'warn' : 'game');
        },
        onExit: (code) => {
          activeGameProcess = null;
          if (config.syncSettings?.enabled) {
            powerTools.captureSettingsFromInstance(getSharedSettingsDir(), gameDir, config.syncSettings);
          }
          let crashAnalysis = null;
          if (code && code !== 0) {
            crashAnalysis = powerTools.getLatestCrashAnalysis(gameDir, recentGameLogs.join('\n'));
            if (crashAnalysis) {
              emitLog(`Crash Analyzer: ${crashAnalysis.title}${crashAnalysis.culprits.length ? ' — Culprit(s): ' + crashAnalysis.culprits.join(', ') : ''}`, 'error');
              sendEvent('game:crash', crashAnalysis);
            }
          }
          sendEvent('game:state', { running: false, exitCode: code, crashAnalysis });
        },
      });
      sendEvent('game:state', { running: true });
      if (config.closeOnLaunch) {
        mainWindow?.minimize();
      }
      return {
        launched: true,
        mode: 'direct',
        installed: readInstalledState(gameDir),
        packs: packManager.listWithCounts(mcDir),
        activePackContents: packManager.scanPackContents(gameDir),
        auth: authManager.listPublic(),
      };
    }

    emitProgress({ stage: 'launching', label: 'Opening Minecraft Launcher...', percent: 100 });
    const res = await openOfficialMinecraftLauncher(mcDir, emitLog);
    if (config.closeOnLaunch) {
      setTimeout(() => app.quit(), 1200);
    }
    return {
      launched: true,
      mode: 'official',
      launcher: res.launcher,
      installed: readInstalledState(gameDir),
      packs: packManager.listWithCounts(mcDir),
      activePackContents: packManager.scanPackContents(gameDir),
    };
  });

  ipcMain.handle('game:kill', () => {
    if (activeGameProcess) {
      activeGameProcess.kill();
      activeGameProcess = null;
      emitLog('Terminated Minecraft process.', 'warn');
      sendEvent('game:state', { running: false });
      return true;
    }
    return false;
  });
}

app.whenReady().then(() => {
  const userData = app.getPath('userData');
  configStore = new ConfigStore(userData);
  authManager = new AuthManager(userData, safeStorage);
  packManager = new PackManager(userData);
  javaManager = new JavaManager(userData);
  registerIpc();
  createWindow();

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
