const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const { getDefaultMinecraftDir } = require('./utils');
const { getPerformancePackDefaults } = require('./modUpdater');

function getDefaultConfig() {
  const totalGb = Math.max(4, Math.floor(os.totalmem() / (1024 ** 3)));
  const recommendedRam = Math.min(8, Math.max(4, Math.floor(totalGb / 2)));
  return {
    minecraftDir: getDefaultMinecraftDir(),
    launchMode: 'official', // 'official' | 'direct'
    username: 'NeonPlayer',
    ramGb: recommendedRam,
    jvmArgs: '-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions',
    javaPath: '',
    selectedVersion: 'latest',
    autoUpdateMod: true,
    autoCheckLauncherUpdates: true,
    closeOnLaunch: false,
    curseforgeApiKey: '',
    servers: [],
    theme: 'neon-crimson',
    uiScale: 100,
    handheldMode: false,
    autoJava: true,
    autoUpdatePackMods: true,
    fastLaunchLocalhost: true,
    offlineMode: false,
    screenshotTags: {},
    syncSettings: {
      enabled: false,
      optionsTxt: true,
      serversDat: true,
      hotbarNbt: true,
      neonClientConfig: true,
    },
    performancePackEnabled: true,
    companions: getPerformancePackDefaults(),
  };
}

class ConfigStore {
  constructor(userDataDir) {
    this.filePath = path.join(userDataDir, 'neon-launcher-config.json');
    this.data = getDefaultConfig();
    this.load();
  }

  load() {
    try {
      if (fs.existsSync(this.filePath)) {
        const raw = fs.readFileSync(this.filePath, 'utf8');
        const parsed = JSON.parse(raw);
        this.data = {
          ...getDefaultConfig(),
          ...parsed,
          screenshotTags: {
            ...getDefaultConfig().screenshotTags,
            ...(parsed.screenshotTags || {}),
          },
          companions: {
            ...getDefaultConfig().companions,
            ...(parsed.companions || {}),
          },
          syncSettings: {
            ...getDefaultConfig().syncSettings,
            ...(parsed.syncSettings || {}),
          },
        };
      }
    } catch {
      this.data = getDefaultConfig();
    }
    return this.data;
  }

  get() {
    return this.data;
  }

  update(patch) {
    this.data = {
      ...this.data,
      ...patch,
      screenshotTags: patch.screenshotTags !== undefined
        ? patch.screenshotTags
        : { ...(this.data.screenshotTags || {}) },
      companions: {
        ...this.data.companions,
        ...(patch.companions || {}),
      },
      syncSettings: {
        ...this.data.syncSettings,
        ...(patch.syncSettings || {}),
      },
    };
    this.save();
    return this.data;
  }

  save() {
    fs.mkdirSync(path.dirname(this.filePath), { recursive: true });
    const tmp = `${this.filePath}.tmp`;
    fs.writeFileSync(tmp, JSON.stringify(this.data, null, 2), 'utf8');
    fs.renameSync(tmp, this.filePath);
  }
}

module.exports = { ConfigStore, getDefaultConfig };
