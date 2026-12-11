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
          companions: {
            ...getDefaultConfig().companions,
            ...(parsed.companions || {}),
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
      companions: {
        ...this.data.companions,
        ...(patch.companions || {}),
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
