const fs = require('node:fs');
const path = require('node:path');
const { fetchJson, downloadFile, compareVersions } = require('./utils');

const GITHUB_RELEASES_API = 'https://api.github.com/repos/LoyalEurofighter/Neon-Client/releases?per_page=30';
const MC_VERSION = '1.21.11';
const STATE_FILE = '.neon-launcher-state.json';

const COMPANION_MODS = {
  fabricApi: {
    slug: 'fabric-api',
    name: 'Fabric API',
    required: true,
    filePrefix: 'fabric-api-',
  },
  sodium: {
    slug: 'sodium',
    name: 'Sodium',
    required: false,
    filePrefix: 'sodium-fabric-',
  },
  lithium: {
    slug: 'lithium',
    name: 'Lithium',
    required: false,
    filePrefix: 'lithium-fabric-',
  },
  modmenu: {
    slug: 'modmenu',
    name: 'Mod Menu',
    required: false,
    filePrefix: 'modmenu-',
  },
};

/**
 * Filters raw GitHub releases to only Neon-Client mod releases (excluding launcher-v* releases)
 * that contain a runnable MC 1.21.11 mod JAR asset.
 */
function parseModReleases(rawReleases) {
  if (!Array.isArray(rawReleases)) return [];
  const results = [];
  for (const rel of rawReleases) {
    if (!rel || rel.draft) continue;
    const tag = String(rel.tag_name || '');
    if (/^launcher-/i.test(tag)) continue;

    const assets = Array.isArray(rel.assets) ? rel.assets : [];
    const jarAsset = assets.find((a) => {
      const n = String(a.name || '').toLowerCase();
      return n.startsWith('neon-client-') && n.endsWith('.jar') && !n.includes('-sources');
    });

    results.push({
      tag,
      name: rel.name || `Neon-Client ${tag}`,
      publishedAt: rel.published_at || '',
      body: rel.body || '',
      htmlUrl: rel.html_url || '',
      prerelease: Boolean(rel.prerelease),
      jarAsset: jarAsset
        ? {
            name: jarAsset.name,
            url: jarAsset.browser_download_url,
            size: jarAsset.size || 0,
          }
        : null,
    });
  }

  results.sort((a, b) => compareVersions(b.tag, a.tag));
  return results;
}

async function fetchModReleases() {
  const raw = await fetchJson(GITHUB_RELEASES_API);
  return parseModReleases(raw);
}

function readInstalledState(mcDir) {
  const modsDir = path.join(mcDir, 'mods');
  const statePath = path.join(modsDir, STATE_FILE);
  let state = { installedTag: null, installedJar: null, companions: {} };

  try {
    if (fs.existsSync(statePath)) {
      state = { ...state, ...JSON.parse(fs.readFileSync(statePath, 'utf8')) };
    }
  } catch {
    // ignore corrupt state file
  }

  // Verify the recorded jar still exists on disk; also detect manually placed neon-client jars
  if (fs.existsSync(modsDir)) {
    const files = fs.readdirSync(modsDir);
    const existingNeonJar = files.find((f) => {
      const low = f.toLowerCase();
      return low.startsWith('neon-client-') && low.endsWith('.jar') && !low.includes('-sources');
    });
    if (!existingNeonJar) {
      state.installedTag = null;
      state.installedJar = null;
    } else if (!state.installedJar || !files.includes(state.installedJar)) {
      state.installedJar = existingNeonJar;
      const m = existingNeonJar.match(/neon-client-(v?\d+\.\d+\.\d+)/i);
      state.installedTag = m ? (m[1].startsWith('v') ? m[1] : `v${m[1]}`) : 'unknown';
    }
  } else {
    state.installedTag = null;
    state.installedJar = null;
  }

  return state;
}

function writeInstalledState(mcDir, state) {
  const modsDir = path.join(mcDir, 'mods');
  fs.mkdirSync(modsDir, { recursive: true });
  fs.writeFileSync(path.join(modsDir, STATE_FILE), JSON.stringify(state, null, 2), 'utf8');
}

async function installModRelease(mcDir, release, onProgress, log) {
  if (!release || !release.jarAsset) {
    throw new Error(
      `Release ${release ? release.tag : 'unknown'} does not have a built JAR attached yet. GitHub Actions may still be finishing the build.`
    );
  }
  const modsDir = path.join(mcDir, 'mods');
  await fs.promises.mkdir(modsDir, { recursive: true });

  const destPath = path.join(modsDir, release.jarAsset.name);
  if (log) log(`Downloading ${release.jarAsset.name} (${release.tag})...`);

  await downloadFile(release.jarAsset.url, destPath, (prog) => {
    if (onProgress) {
      onProgress({
        stage: 'mod',
        label: `Downloading Neon-Client ${release.tag}`,
        ...prog,
      });
    }
  });

  // Remove older neon-client-*.jar copies to prevent duplicate mod crashes
  const files = await fs.promises.readdir(modsDir);
  for (const file of files) {
    const low = file.toLowerCase();
    if (
      file !== release.jarAsset.name &&
      low.startsWith('neon-client-') &&
      low.endsWith('.jar')
    ) {
      await fs.promises.unlink(path.join(modsDir, file)).catch(() => {});
      if (log) log(`Removed previous version: ${file}`);
    }
  }

  const state = readInstalledState(mcDir);
  state.installedTag = release.tag;
  state.installedJar = release.jarAsset.name;
  state.updatedAt = new Date().toISOString();
  writeInstalledState(mcDir, state);

  if (log) log(`Installed Neon-Client ${release.tag} -> ${destPath}`);
  return state;
}

async function syncCompanionMod(mcDir, key, enabled, onProgress, log) {
  const spec = COMPANION_MODS[key];
  if (!spec) return null;

  const modsDir = path.join(mcDir, 'mods');
  await fs.promises.mkdir(modsDir, { recursive: true });

  const files = await fs.promises.readdir(modsDir);
  const existing = files.filter((f) => f.toLowerCase().startsWith(spec.filePrefix) && f.endsWith('.jar'));

  if (!enabled && !spec.required) {
    for (const file of existing) {
      await fs.promises.unlink(path.join(modsDir, file)).catch(() => {});
      if (log) log(`Disabled companion mod: removed ${file}`);
    }
    return { key, installed: false };
  }

  // Fetch latest MC 1.21.11 Fabric version from Modrinth
  const apiUrl = `https://api.modrinth.com/v2/project/${spec.slug}/version?loaders=%5B%22fabric%22%5D&game_versions=%5B%22${MC_VERSION}%22%5D`;
  const versions = await fetchJson(apiUrl);
  if (!Array.isArray(versions) || versions.length === 0) {
    if (log) log(`No Modrinth ${MC_VERSION} Fabric build found for ${spec.name}, skipping.`);
    return { key, installed: existing.length > 0 };
  }

  const latest = versions[0];
  const primaryFile = latest.files.find((f) => f.primary) || latest.files[0];
  if (!primaryFile) return null;

  const targetPath = path.join(modsDir, primaryFile.filename);
  if (fs.existsSync(targetPath)) {
    if (log) log(`${spec.name} is up to date (${primaryFile.filename})`);
    return { key, installed: true, filename: primaryFile.filename, version: latest.version_number };
  }

  if (log) log(`Downloading ${spec.name} ${latest.version_number} for MC ${MC_VERSION}...`);
  await downloadFile(primaryFile.url, targetPath, (prog) => {
    if (onProgress) {
      onProgress({
        stage: 'companion',
        label: `Installing ${spec.name} ${latest.version_number}`,
        ...prog,
      });
    }
  });

  // Remove older versions of the same companion mod
  for (const oldFile of existing) {
    if (oldFile !== primaryFile.filename) {
      await fs.promises.unlink(path.join(modsDir, oldFile)).catch(() => {});
    }
  }

  if (log) log(`Installed ${spec.name} -> ${primaryFile.filename}`);
  return { key, installed: true, filename: primaryFile.filename, version: latest.version_number };
}

module.exports = {
  MC_VERSION,
  COMPANION_MODS,
  parseModReleases,
  fetchModReleases,
  readInstalledState,
  writeInstalledState,
  installModRelease,
  syncCompanionMod,
};
