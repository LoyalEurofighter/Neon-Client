const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const { app, BrowserWindow, ipcMain, dialog, shell, safeStorage } = require('electron');

const { ConfigStore } = require('./configStore');
const { AuthManager } = require('./authManager');
const {
  readLocalSkinFile,
  fetchTextureAsDataUri,
  fetchSkinByUsername,
  uploadSkinBufferToMojang,
  setMojangCape,
} = require('./skinManager');
const { detectMinecraftInstalls, detectJava21, compareVersions } = require('./utils');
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
let cachedModReleases = [];
let cachedLauncherUpdate = null;
let downloadedLauncherUpdatePath = null;
let activeGameProcess = null;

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

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 1160,
    height: 730,
    minWidth: 960,
    minHeight: 640,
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
    const config = configStore.get();
    const installs = detectMinecraftInstalls();
    const javaInfo = await detectJava21();
    const installedState = readInstalledState(config.minecraftDir);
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
      installedState,
      companionsMeta: COMPANION_MODS,
      performancePackDefaults: getPerformancePackDefaults(),
      auth: authManager.listPublic(),
      isGameRunning: Boolean(activeGameProcess),
    };
  });

  ipcMain.handle('config:update', (_event, patch) => {
    const next = configStore.update(patch);
    const installedState = readInstalledState(next.minecraftDir);
    return { config: next, installedState };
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
    return { config, installedState: readInstalledState(chosen) };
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
    return { config };
  });

  ipcMain.handle('shell:openFolder', async (_event, kind) => {
    const mcDir = configStore.get().minecraftDir;
    let target = mcDir;
    if (kind === 'mods') target = path.join(mcDir, 'mods');
    if (kind === 'profiles') target = path.join(mcDir, 'config', 'neon-client', 'profiles');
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

  // ---- Authentication (Microsoft OAuth, User Access Token, Offline) ----
  ipcMain.handle('auth:loginMicrosoft', async () => {
    const res = await authManager.loginWithMicrosoft(BrowserWindow, mainWindow, emitLog);
    // Auto-switch to Direct Launch when user signs in directly inside the Neon Launcher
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
    // Save a local copy in userData/skins so it can be uploaded or kept offline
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

    // Save persistent local copy for this account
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

  // ---- Modpack & Mod Releases ----
  ipcMain.handle('mod:checkReleases', async () => {
    emitLog('Checking GitHub for Neon-Client releases...');
    try {
      cachedModReleases = await fetchModReleases();
      const installed = readInstalledState(configStore.get().minecraftDir);
      const latestWithJar = cachedModReleases.find((r) => r.jarAsset) || cachedModReleases[0] || null;
      const updateAvailable =
        Boolean(latestWithJar) &&
        (!installed.installedTag || compareVersions(latestWithJar.tag, installed.installedTag) > 0);

      emitLog(
        latestWithJar
          ? `Latest Neon-Client release: ${latestWithJar.tag} (installed: ${installed.installedTag || 'none'})`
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
        installed: readInstalledState(configStore.get().minecraftDir),
        updateAvailable: false,
        error: err.message,
      };
    }
  });

  ipcMain.handle('mod:install', async (_event, tag) => {
    const config = configStore.get();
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

    const installed = await installModRelease(config.minecraftDir, targetRelease, emitProgress, emitLog);
    emitProgress({ stage: 'idle', label: `Installed Neon-Client ${targetRelease.tag}`, percent: 100 });
    return { installed, release: targetRelease };
  });

  ipcMain.handle('mod:syncPerformancePack', async () => {
    const config = configStore.get();
    emitLog('Syncing Neon Performance Pack (MC 1.21.11 Fabric)...');
    const results = await syncAllCompanions(config.minecraftDir, config.companions, emitProgress, emitLog);
    const installed = readInstalledState(config.minecraftDir);
    emitProgress({ stage: 'idle', label: 'Neon Performance Pack synced!', percent: 100 });
    emitLog(`Neon Performance Pack ready (${Object.keys(installed.companions || {}).length} mods synced).`, 'success');
    return { installed, results };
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

  // ---- Main Play / Launch Pipeline ----
  ipcMain.handle('game:launch', async () => {
    if (activeGameProcess) {
      throw new Error('Minecraft is already running.');
    }

    const config = configStore.get();
    const mcDir = config.minecraftDir;
    emitLog(`Starting launch sequence (${config.launchMode} mode, dir: ${mcDir})...`);

    // Step 1: Ensure Neon-Client mod is installed & updated
    if (cachedModReleases.length === 0) {
      try {
        cachedModReleases = await fetchModReleases();
      } catch (err) {
        emitLog(`Offline or GitHub unreachable: ${err.message}`, 'warn');
      }
    }

    const installed = readInstalledState(mcDir);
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
      await installModRelease(mcDir, desiredRelease, emitProgress, emitLog);
    } else if (!installed.installedTag) {
      throw new Error('Neon-Client JAR is not installed and could not be downloaded. Check internet connection.');
    } else {
      emitLog(`Neon-Client ${installed.installedTag} already synced.`);
    }

    // Step 2: Sync Fabric API + Neon Performance Pack mods
    await syncAllCompanions(mcDir, config.companions, emitProgress, emitLog);

    // Step 3: Ensure Fabric Loader 1.21.11 profile
    const fabricInfo = await ensureFabricProfile(
      mcDir,
      config.ramGb,
      config.jvmArgs,
      getIconDataUri(),
      emitProgress,
      emitLog
    );

    // Step 4: Launch!
    if (config.launchMode === 'direct') {
      const credentials = await authManager.resolveLaunchCredentials(emitLog);
      activeGameProcess = await directLaunchMinecraft({
        mcDir,
        fabricInfo,
        ramGb: config.ramGb,
        jvmArgs: config.jvmArgs,
        javaPath: config.javaPath,
        username: config.username,
        credentials,
        onProgress: emitProgress,
        onLog: (line) => emitLog(line, line.startsWith('[STDERR]') ? 'warn' : 'game'),
        onExit: (code) => {
          activeGameProcess = null;
          sendEvent('game:state', { running: false, exitCode: code });
        },
      });
      sendEvent('game:state', { running: true });
      if (config.closeOnLaunch) {
        mainWindow?.minimize();
      }
      return {
        launched: true,
        mode: 'direct',
        installed: readInstalledState(mcDir),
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
      installed: readInstalledState(mcDir),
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
  registerIpc();
  createWindow();

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
