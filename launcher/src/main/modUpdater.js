const fs = require('node:fs');
const path = require('node:path');
const { fetchJson, downloadFile, compareVersions } = require('./utils');

const GITHUB_RELEASES_API = 'https://api.github.com/repos/LoyalEurofighter/Neon-Client/releases?per_page=30';
const MC_VERSION = '1.21.11';
const STATE_FILE = '.neon-launcher-state.json';

/**
 * Curated "Neon Performance Pack" — verified MC 1.21.11 Fabric optimization & utility mods from Modrinth.
 */
const COMPANION_MODS = {
  fabricApi: {
    slug: 'fabric-api',
    name: 'Fabric API',
    summary: 'Core Fabric hooks required by Neon Client',
    category: 'Core',
    required: true,
    inPerformancePack: true,
    filePrefix: 'fabric-api-',
  },
  sodium: {
    slug: 'sodium',
    name: 'Sodium',
    summary: 'Modern OpenGL chunk renderer (massive FPS boost)',
    category: 'FPS',
    required: false,
    inPerformancePack: true,
    filePrefix: 'sodium-fabric-',
  },
  sodiumExtra: {
    slug: 'sodium-extra',
    name: 'Sodium Extra',
    summary: 'Granular particles, animations & fog FPS controls',
    category: 'FPS',
    required: false,
    inPerformancePack: true,
    filePrefix: 'sodium-extra-',
  },
  reesesSodiumOptions: {
    slug: 'reeses-sodium-options',
    name: "Reese's Sodium Options",
    summary: 'Clean scrollable video settings screen for Sodium',
    category: 'UI',
    required: false,
    inPerformancePack: true,
    filePrefix: 'reeses-sodium-options-',
  },
  lithium: {
    slug: 'lithium',
    name: 'Lithium',
    summary: 'Zero-behavior-change physics, AI & chunk tick optimizer',
    category: 'TPS/FPS',
    required: false,
    inPerformancePack: true,
    filePrefix: 'lithium-fabric-',
  },
  ferriteCore: {
    slug: 'ferrite-core',
    name: 'FerriteCore',
    summary: 'Cuts Minecraft RAM usage by up to 45%',
    category: 'Memory',
    required: false,
    inPerformancePack: true,
    filePrefix: 'ferritecore-',
  },
  immediatelyFast: {
    slug: 'immediatelyfast',
    name: 'ImmediatelyFast',
    summary: 'Batches HUD, text, entities & 2D ESP rendering',
    category: 'HUD/ESP',
    required: false,
    inPerformancePack: true,
    filePrefix: 'ImmediatelyFast-',
  },
  entityCulling: {
    slug: 'entityculling',
    name: 'Entity Culling',
    summary: 'Async path-traced culling for hidden mobs & chests',
    category: 'FPS',
    required: false,
    inPerformancePack: true,
    filePrefix: 'entityculling-',
  },
  moreCulling: {
    slug: 'moreculling',
    name: 'MoreCulling',
    summary: 'Extra face culling for leaves, block states & frames',
    category: 'FPS',
    required: false,
    inPerformancePack: true,
    filePrefix: 'moreculling-',
  },
  badOptimizations: {
    slug: 'badoptimizations',
    name: 'BadOptimizations',
    summary: 'Micro-optimizations for lightmaps, sky & frame pacing',
    category: 'FPS',
    required: false,
    inPerformancePack: true,
    filePrefix: 'BadOptimizations-',
  },
  dynamicFps: {
    slug: 'dynamic-fps',
    name: 'Dynamic FPS',
    summary: 'Reduces GPU/CPU usage automatically when unfocused',
    category: 'Power',
    required: false,
    inPerformancePack: true,
    filePrefix: 'dynamic-fps-',
  },
  krypton: {
    slug: 'krypton',
    name: 'Krypton',
    summary: 'Optimized networking stack for lower latency & CPU use',
    category: 'Network',
    required: false,
    inPerformancePack: true,
    filePrefix: 'krypton-',
  },
  ksyxis: {
    slug: 'ksyxis',
    name: 'Ksyxis',
    summary: 'Much faster world loading (skips spawn chunk prep)',
    category: 'Loading',
    required: false,
    inPerformancePack: true,
    filePrefix: 'Ksyxis-',
  },
  scalableLux: {
    slug: 'scalablelux',
    name: 'ScalableLux (experimental)',
    summary: 'Faster lighting engine (alpha build)',
    category: 'Experimental',
    required: false,
    inPerformancePack: false,
    filePrefix: 'ScalableLux-',
  },
  c2me: {
    slug: 'c2me-fabric',
    name: 'C2ME (experimental)',
    summary: 'Multithreaded chunk loading & generation (alpha build)',
    category: 'Experimental',
    required: false,
    inPerformancePack: false,
    filePrefix: 'c2me-fabric-',
  },
  modmenu: {
    slug: 'modmenu',
    name: 'Mod Menu',
    summary: 'Clean in-game mod list & configuration browser',
    category: 'UI',
    required: false,
    inPerformancePack: true,
    filePrefix: 'modmenu-',
  },
  exploitPreventer: {
    slug: 'exploitpreventer',
    name: 'ExploitPreventer',
    summary: 'Blocks server-side mod probing, sign translation exploits, local HTTP & resource-pack fingerprinting',
    category: 'Security',
    required: false,
    inPerformancePack: true,
    filePrefix: 'exploitpreventer-',
  },
};

function getPerformancePackDefaults() {
  const map = {};
  for (const [key, spec] of Object.entries(COMPANION_MODS)) {
    map[key] = Boolean(spec.inPerformancePack || spec.required);
  }
  return map;
}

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
  if (!state.companions || typeof state.companions !== 'object') {
    state.companions = {};
  }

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

    // Verify tracked companion jars still exist on disk
    for (const [key, info] of Object.entries(state.companions)) {
      if (info?.filename && !files.includes(info.filename)) {
        delete state.companions[key];
      }
    }
  } else {
    state.installedTag = null;
    state.installedJar = null;
    state.companions = {};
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

  const state = readInstalledState(mcDir);
  const trackedFile = state.companions[key]?.filename || null;
  const files = await fs.promises.readdir(modsDir);
  const matchingFiles = files.filter(
    (f) =>
      f.endsWith('.jar') &&
      (f === trackedFile || f.toLowerCase().startsWith(spec.filePrefix.toLowerCase()))
  );

  if (!enabled && !spec.required) {
    for (const file of matchingFiles) {
      await fs.promises.unlink(path.join(modsDir, file)).catch(() => {});
      if (log) log(`Removed disabled pack mod: ${file}`);
    }
    delete state.companions[key];
    writeInstalledState(mcDir, state);
    return { key, installed: false };
  }

  const apiUrl = `https://api.modrinth.com/v2/project/${spec.slug}/version?loaders=%5B%22fabric%22%5D&game_versions=%5B%22${MC_VERSION}%22%5D`;
  const versions = await fetchJson(apiUrl);
  if (!Array.isArray(versions) || versions.length === 0) {
    if (log) log(`No Modrinth ${MC_VERSION} Fabric build found for ${spec.name}, skipping.`);
    return { key, installed: matchingFiles.length > 0 };
  }

  // Prefer release builds, fall back to beta/alpha if needed
  const latest = versions.find((v) => v.version_type === 'release') || versions[0];
  const primaryFile = latest.files.find((f) => f.primary) || latest.files[0];
  if (!primaryFile) return null;

  const targetPath = path.join(modsDir, primaryFile.filename);
  if (fs.existsSync(targetPath)) {
    state.companions[key] = { filename: primaryFile.filename, version: latest.version_number };
    writeInstalledState(mcDir, state);
    if (log) log(`${spec.name} is up to date (${primaryFile.filename})`);
    return { key, installed: true, filename: primaryFile.filename, version: latest.version_number };
  }

  if (log) log(`Downloading ${spec.name} ${latest.version_number} for MC ${MC_VERSION}...`);
  await downloadFile(primaryFile.url, targetPath, (prog) => {
    if (onProgress) {
      onProgress({
        stage: 'companion',
        label: `Performance Pack: ${spec.name} ${latest.version_number}`,
        ...prog,
      });
    }
  });

  for (const oldFile of matchingFiles) {
    if (oldFile !== primaryFile.filename) {
      await fs.promises.unlink(path.join(modsDir, oldFile)).catch(() => {});
    }
  }

  state.companions[key] = { filename: primaryFile.filename, version: latest.version_number };
  writeInstalledState(mcDir, state);
  if (log) log(`Installed ${spec.name} -> ${primaryFile.filename}`);
  return { key, installed: true, filename: primaryFile.filename, version: latest.version_number };
}

async function syncAllCompanions(mcDir, companionsConfig, onProgress, log) {
  const keys = Object.keys(COMPANION_MODS);
  const results = [];
  for (let i = 0; i < keys.length; i++) {
    const key = keys[i];
    const spec = COMPANION_MODS[key];
    const enabled = spec.required || Boolean(companionsConfig?.[key]);
    try {
      const res = await syncCompanionMod(
        mcDir,
        key,
        enabled,
        (prog) => {
          if (onProgress) {
            const overall = Math.round(((i + (prog.percent || 0) / 100) / keys.length) * 100);
            onProgress({ ...prog, percent: overall });
          }
        },
        log
      );
      if (res) results.push(res);
    } catch (err) {
      if (log) log(`Performance Pack warning (${spec.name}): ${err.message}`, 'warn');
    }
  }
  return results;
}

module.exports = {
  MC_VERSION,
  COMPANION_MODS,
  getPerformancePackDefaults,
  parseModReleases,
  fetchModReleases,
  readInstalledState,
  writeInstalledState,
  installModRelease,
  syncCompanionMod,
  syncAllCompanions,
};
