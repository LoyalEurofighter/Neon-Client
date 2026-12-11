const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const crypto = require('node:crypto');
const { readZipEntry } = require('./zipUtils');

// ============================================================================
// 1. Starter Instance Presets
// ============================================================================
const INSTANCE_PRESETS = [
  {
    id: 'performance-essentials',
    name: 'Performance Essentials',
    summary: 'Sodium, Lithium, FerriteCore, Entity Culling, ImmediatelyFast, MoreCulling, BadOptimizations, Dynamic FPS, Krypton & Ksyxis.',
    usePerformanceBase: true,
    includeNeonClient: true,
    companions: {
      fabricApi: true,
      sodium: true,
      sodiumExtra: true,
      reesesSodiumOptions: true,
      lithium: true,
      ferriteCore: true,
      immediatelyFast: true,
      entityCulling: true,
      moreCulling: true,
      badOptimizations: true,
      dynamicFps: true,
      krypton: true,
      ksyxis: true,
      scalableLux: false,
      c2me: false,
      modmenu: true,
    },
  },
  {
    id: 'max-fps-experimental',
    name: 'Max FPS (Experimental)',
    summary: 'Everything in Performance Essentials + ScalableLux lighting & C2ME multithreaded chunks.',
    usePerformanceBase: true,
    includeNeonClient: true,
    companions: {
      fabricApi: true,
      sodium: true,
      sodiumExtra: true,
      reesesSodiumOptions: true,
      lithium: true,
      ferriteCore: true,
      immediatelyFast: true,
      entityCulling: true,
      moreCulling: true,
      badOptimizations: true,
      dynamicFps: true,
      krypton: true,
      ksyxis: true,
      scalableLux: true,
      c2me: true,
      modmenu: true,
    },
  },
  {
    id: 'ultra-minimal',
    name: 'Ultra Minimal',
    summary: 'Bare-minimum Fabric API + Sodium + Lithium + FerriteCore for maximum compatibility.',
    usePerformanceBase: true,
    includeNeonClient: true,
    companions: {
      fabricApi: true,
      sodium: true,
      sodiumExtra: false,
      reesesSodiumOptions: false,
      lithium: true,
      ferriteCore: true,
      immediatelyFast: false,
      entityCulling: false,
      moreCulling: false,
      badOptimizations: false,
      dynamicFps: false,
      krypton: false,
      ksyxis: false,
      scalableLux: false,
      c2me: false,
      modmenu: true,
    },
  },
  {
    id: 'vanilla-blank',
    name: 'Clean Isolated Pack',
    summary: 'Empty isolated instance with Fabric API only — add your own mods from scratch.',
    usePerformanceBase: false,
    includeNeonClient: false,
    companions: null,
  },
];

// ============================================================================
// 2. Cross-Instance Settings Sync (options.txt, servers.dat, hotbar.nbt)
// ============================================================================
const SYNC_FILE_MAP = [
  { key: 'optionsTxt', filename: 'options.txt' },
  { key: 'serversDat', filename: 'servers.dat' },
  { key: 'hotbarNbt', filename: 'hotbar.nbt' },
];

const NEON_CLIENT_CONFIG_REL = path.join('config', 'neon-client');

function copyDirRecursive(srcDir, dstDir) {
  if (!fs.existsSync(srcDir)) return false;
  fs.mkdirSync(dstDir, { recursive: true });
  for (const entry of fs.readdirSync(srcDir, { withFileTypes: true })) {
    const srcPath = path.join(srcDir, entry.name);
    const dstPath = path.join(dstDir, entry.name);
    if (entry.isDirectory()) {
      copyDirRecursive(srcPath, dstPath);
    } else if (entry.isFile() && !entry.name.endsWith('.tmp')) {
      fs.copyFileSync(srcPath, dstPath);
    }
  }
  return true;
}

function syncSettingsToInstance(sharedDir, gameDir, opts = {}) {
  if (!opts.enabled) return { synced: [] };
  fs.mkdirSync(sharedDir, { recursive: true });
  fs.mkdirSync(gameDir, { recursive: true });
  const synced = [];
  for (const item of SYNC_FILE_MAP) {
    if (opts[item.key] === false) continue;
    const src = path.join(sharedDir, item.filename);
    const dst = path.join(gameDir, item.filename);
    if (fs.existsSync(src)) {
      fs.copyFileSync(src, dst);
      synced.push(item.filename);
    }
  }
  if (opts.neonClientConfig !== false) {
    const srcNeon = path.join(sharedDir, NEON_CLIENT_CONFIG_REL);
    const dstNeon = path.join(gameDir, NEON_CLIENT_CONFIG_REL);
    if (copyDirRecursive(srcNeon, dstNeon)) {
      synced.push('config/neon-client');
    }
  }
  return { synced };
}

function captureSettingsFromInstance(sharedDir, gameDir, opts = {}) {
  if (!opts.enabled) return { captured: [] };
  fs.mkdirSync(sharedDir, { recursive: true });
  const captured = [];
  for (const item of SYNC_FILE_MAP) {
    if (opts[item.key] === false) continue;
    const src = path.join(gameDir, item.filename);
    const dst = path.join(sharedDir, item.filename);
    if (fs.existsSync(src)) {
      fs.copyFileSync(src, dst);
      captured.push(item.filename);
    }
  }
  if (opts.neonClientConfig !== false) {
    const srcNeon = path.join(gameDir, NEON_CLIENT_CONFIG_REL);
    const dstNeon = path.join(sharedDir, NEON_CLIENT_CONFIG_REL);
    if (copyDirRecursive(srcNeon, dstNeon)) {
      captured.push('config/neon-client');
    }
  }
  return { captured };
}

// ============================================================================
// 3. Mod Conflict & Duplicate Library Checker
// ============================================================================
function normalizeModStem(filename) {
  return String(filename || '')
    .replace(/\.jar(\.disabled)?$/i, '')
    .replace(/[-_+](?:mc)?\d+\.\d+(?:\.\d+)?.*$/i, '')
    .replace(/[-_+]v?\d+\.\d+.*$/i, '')
    .toLowerCase()
    .replace(/[^a-z0-9]/g, '');
}

function readFabricModMeta(jarPath) {
  try {
    const buf = fs.readFileSync(jarPath);
    const raw = readZipEntry(buf, 'fabric.mod.json');
    if (!raw) return null;
    const parsed = JSON.parse(raw.toString('utf8'));
    return {
      id: parsed.id || null,
      name: parsed.name || parsed.id || null,
      version: parsed.version || null,
      breaks: parsed.breaks || {},
      conflicts: parsed.conflicts || {},
    };
  } catch {
    return null;
  }
}

/**
 * Scans an instance's mods/ folder and flags duplicate mod IDs, duplicate library stems,
 * and declared Fabric `breaks` / `conflicts` between installed mods.
 */
function analyzeModConflicts(gameDir) {
  const modsDir = path.join(gameDir, 'mods');
  if (!fs.existsSync(modsDir)) {
    return { scanned: 0, issues: [] };
  }

  const files = fs.readdirSync(modsDir).filter((f) => /\.jar$/i.test(f));
  const byModId = new Map();
  const byStem = new Map();
  const metas = [];

  for (const file of files) {
    const full = path.join(modsDir, file);
    const meta = readFabricModMeta(full);
    const entry = { file, meta };
    metas.push(entry);

    if (meta?.id) {
      if (!byModId.has(meta.id)) byModId.set(meta.id, []);
      byModId.get(meta.id).push(entry);
    } else {
      const stem = normalizeModStem(file);
      if (stem.length >= 3) {
        if (!byStem.has(stem)) byStem.set(stem, []);
        byStem.get(stem).push(entry);
      }
    }
  }

  const issues = [];
  for (const [modId, list] of byModId.entries()) {
    if (list.length > 1) {
      issues.push({
        severity: 'error',
        type: 'duplicate-mod-id',
        modId,
        files: list.map((x) => x.file),
        message: `Duplicate Fabric mod "${modId}" found in ${list.length} JARs: ${list.map((x) => x.file).join(', ')}`,
      });
    }
  }

  for (const [stem, list] of byStem.entries()) {
    if (list.length > 1) {
      issues.push({
        severity: 'warn',
        type: 'duplicate-library',
        modId: stem,
        files: list.map((x) => x.file),
        message: `Possible duplicate library "${stem}": ${list.map((x) => x.file).join(', ')}`,
      });
    }
  }

  for (const entry of metas) {
    const bad = { ...(entry.meta?.breaks || {}), ...(entry.meta?.conflicts || {}) };
    for (const targetId of Object.keys(bad)) {
      if (byModId.has(targetId)) {
        issues.push({
          severity: 'warn',
          type: 'declared-conflict',
          modId: entry.meta.id,
          files: [entry.file, ...byModId.get(targetId).map((x) => x.file)],
          message: `"${entry.meta.name || entry.meta.id}" declares a conflict with "${targetId}".`,
        });
      }
    }
  }

  return { scanned: files.length, issues };
}

// ============================================================================
// 4. Pre-Change Snapshots & One-Click Rollback
// ============================================================================
function linkOrCopyFile(src, dst) {
  fs.mkdirSync(path.dirname(dst), { recursive: true });
  try {
    fs.linkSync(src, dst);
  } catch {
    fs.copyFileSync(src, dst);
  }
}

function snapshotDirCopy(srcDir, dstDir) {
  if (!fs.existsSync(srcDir)) return 0;
  let count = 0;
  fs.mkdirSync(dstDir, { recursive: true });
  for (const ent of fs.readdirSync(srcDir, { withFileTypes: true })) {
    const s = path.join(srcDir, ent.name);
    const d = path.join(dstDir, ent.name);
    if (ent.isDirectory()) {
      count += snapshotDirCopy(s, d);
    } else if (ent.isFile()) {
      linkOrCopyFile(s, d);
      count++;
    }
  }
  return count;
}

function createSnapshot(snapshotsRoot, packId, gameDir, label = 'manual') {
  const safePack = String(packId || 'default').replace(/[^a-z0-9_-]/gi, '_');
  const safeLabel = String(label || 'manual').replace(/[^a-z0-9_-]/gi, '_').slice(0, 32);
  const id = `${Date.now()}-${safeLabel}`;
  const snapDir = path.join(snapshotsRoot, safePack, id);
  fs.mkdirSync(snapDir, { recursive: true });

  const modsCount = snapshotDirCopy(path.join(gameDir, 'mods'), path.join(snapDir, 'mods'));
  const configCount = snapshotDirCopy(path.join(gameDir, 'config'), path.join(snapDir, 'config'));

  const meta = {
    id,
    packId: safePack,
    label,
    createdAt: new Date().toISOString(),
    modsCount,
    configCount,
  };
  fs.writeFileSync(path.join(snapDir, 'snapshot.json'), JSON.stringify(meta, null, 2), 'utf8');

  // Keep only the latest 15 snapshots per pack
  const all = listSnapshots(snapshotsRoot, safePack);
  for (const old of all.slice(15)) {
    fs.rmSync(path.join(snapshotsRoot, safePack, old.id), { recursive: true, force: true });
  }

  return meta;
}

function listSnapshots(snapshotsRoot, packId) {
  const safePack = String(packId || 'default').replace(/[^a-z0-9_-]/gi, '_');
  const packDir = path.join(snapshotsRoot, safePack);
  if (!fs.existsSync(packDir)) return [];

  const out = [];
  for (const ent of fs.readdirSync(packDir, { withFileTypes: true })) {
    if (!ent.isDirectory()) continue;
    const metaPath = path.join(packDir, ent.name, 'snapshot.json');
    try {
      const meta = JSON.parse(fs.readFileSync(metaPath, 'utf8'));
      out.push(meta);
    } catch { /* skip */ }
  }
  out.sort((a, b) => new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime());
  return out;
}

function restoreSnapshot(snapshotsRoot, packId, snapshotId, gameDir) {
  const safePack = String(packId || 'default').replace(/[^a-z0-9_-]/gi, '_');
  const snapDir = path.resolve(snapshotsRoot, safePack, String(snapshotId || ''));
  const expectedParent = path.resolve(snapshotsRoot, safePack);
  if (!snapDir.startsWith(`${expectedParent}${path.sep}`) || !fs.existsSync(snapDir)) {
    throw new Error('Snapshot not found.');
  }

  for (const sub of ['mods', 'config']) {
    const src = path.join(snapDir, sub);
    const dst = path.join(gameDir, sub);
    if (fs.existsSync(dst)) {
      fs.rmSync(dst, { recursive: true, force: true });
    }
    if (fs.existsSync(src)) {
      snapshotDirCopy(src, dst);
    } else {
      fs.mkdirSync(dst, { recursive: true });
    }
  }
  return { restored: snapshotId };
}

// ============================================================================
// 5. Readable Crash Log Analyzer
// ============================================================================
function analyzeCrashLog(rawText = '') {
  const text = String(rawText || '');
  const culprits = new Set();
  let category = 'Unknown';
  let title = 'Minecraft exited unexpectedly';
  let recommendation = 'Check the Live Console or crash report for the full stack trace.';

  // Extract Fabric incompatible mod / missing dependency culprits
  for (const m of text.matchAll(/Mod\s+'([^']+)'\s+\(([^)]+)\)\s+requires/gi)) {
    culprits.add(`${m[1]} (${m[2]})`);
  }
  for (const m of text.matchAll(/Mixin\s+(?:apply\s+for\s+mod|config)\s+([a-z0-9_.-]+)/gi)) {
    culprits.add(m[1]);
  }
  for (const m of text.matchAll(/from mod\s+([a-z0-9_.-]+)/gi)) {
    culprits.add(m[1]);
  }
  for (const m of text.matchAll(/Caused by:.*?\b([a-z0-9_-]+\.jar)\b/gi)) {
    culprits.add(m[1]);
  }

  if (/java\.lang\.OutOfMemoryError/i.test(text)) {
    category = 'OutOfMemoryError';
    title = 'Out of Memory (RAM exhausted)';
    recommendation = 'Increase Memory Allocation (RAM) in Settings (e.g. 6–8 GB) or disable heavy resource packs.';
  } else if (/UnsupportedClassVersionError/i.test(text)) {
    category = 'JavaVersionMismatch';
    title = 'Java Version Mismatch';
    recommendation = 'This Minecraft version requires a newer Java runtime. Open the Java tab and install GraalVM 21 or Temurin 21 (or enable Auto-Java).';
  } else if (/Incompatible mods found|ModResolutionException|requires any version of/i.test(text)) {
    category = 'MissingDependency';
    title = 'Missing or Incompatible Mod Dependency';
    recommendation = 'Install the missing dependency from Discover or remove/disable the conflicting mod in Library.';
  } else if (/MixinApplyError|MixinTransformerError|InvalidInjectionException/i.test(text)) {
    category = 'MixinConflict';
    title = 'Mod Mixin Conflict';
    recommendation = 'Two mods are patching the same Minecraft class. Try disabling the highlighted mod or rolling back to a pre-change snapshot.';
  } else if (/GLFW error|OpenGL|Pixel format not accelerated|WGL:/i.test(text)) {
    category = 'OpenGLDriverError';
    title = 'Graphics / OpenGL Driver Error';
    recommendation = 'Update your GPU drivers or try disabling experimental rendering mods/shaders.';
  } else if (culprits.size > 0) {
    category = 'ModException';
    title = 'Mod Runtime Crash';
    recommendation = 'Try updating or temporarily disabling the highlighted mod(s), or roll back to a previous snapshot.';
  }

  return {
    category,
    title,
    culprits: [...culprits],
    recommendation,
    excerpt: text.split('\n').filter((l) => /Error|Exception|Caused by:|Mod '|Mixin/i.test(l)).slice(0, 12).join('\n'),
  };
}

function getLatestCrashAnalysis(gameDir, fallbackLogText = '') {
  const crashDir = path.join(gameDir, 'crash-reports');
  let latestFile = null;
  let latestMtime = 0;

  if (fs.existsSync(crashDir)) {
    for (const f of fs.readdirSync(crashDir)) {
      if (!f.endsWith('.txt')) continue;
      const full = path.join(crashDir, f);
      try {
        const st = fs.statSync(full);
        if (st.mtimeMs > latestMtime) {
          latestMtime = st.mtimeMs;
          latestFile = full;
        }
      } catch { /* skip */ }
    }
  }

  if (latestFile) {
    const content = fs.readFileSync(latestFile, 'utf8');
    return {
      source: path.basename(latestFile),
      filePath: latestFile,
      mtime: latestMtime,
      ...analyzeCrashLog(content),
    };
  }

  if (fallbackLogText && fallbackLogText.trim()) {
    return {
      source: 'Live Console',
      filePath: null,
      mtime: Date.now(),
      ...analyzeCrashLog(fallbackLogText),
    };
  }

  return null;
}

// ============================================================================
// 6. Storage Deduplication (Hardlink Shared JAR Cache)
// ============================================================================
function sha256File(filePath) {
  const hash = crypto.createHash('sha256');
  hash.update(fs.readFileSync(filePath));
  return hash.digest('hex');
}

function deduplicateInstances(cacheDir, instanceDirs) {
  const shaDir = path.join(cacheDir, 'sha256');
  fs.mkdirSync(shaDir, { recursive: true });

  let filesScanned = 0;
  let filesDeduplicated = 0;
  let bytesSaved = 0;

  for (const gameDir of instanceDirs) {
    const modsDir = path.join(gameDir, 'mods');
    if (!fs.existsSync(modsDir)) continue;
    for (const name of fs.readdirSync(modsDir)) {
      if (!/\.jar$/i.test(name)) continue;
      const full = path.join(modsDir, name);
      let st;
      try {
        st = fs.statSync(full);
        if (!st.isFile()) continue;
      } catch {
        continue;
      }
      filesScanned++;
      const digest = sha256File(full);
      const cached = path.join(shaDir, `${digest}.jar`);

      if (!fs.existsSync(cached)) {
        try {
          fs.linkSync(full, cached);
        } catch {
          fs.copyFileSync(full, cached);
        }
        continue;
      }

      const cachedStat = fs.statSync(cached);
      if (cachedStat.ino === st.ino && cachedStat.dev === st.dev) {
        continue; // Already hardlinked to cache
      }

      try {
        const tmp = `${full}.dedup.tmp`;
        fs.linkSync(cached, tmp);
        fs.renameSync(tmp, full);
        filesDeduplicated++;
        bytesSaved += st.size;
      } catch {
        // Cross-device link not supported; skip safely
      }
    }
  }

  return { filesScanned, filesDeduplicated, bytesSaved };
}

// ============================================================================
// 7. One-Click Desktop Shortcuts (Linux .desktop / Windows .cmd)
// ============================================================================
function createDesktopShortcut({
  packId,
  packName,
  serverAddress = '',
  execPath = process.execPath,
  desktopDir = path.join(os.homedir(), 'Desktop'),
  platform = process.platform,
}) {
  fs.mkdirSync(desktopDir, { recursive: true });
  const label = serverAddress ? `${packName} (${serverAddress})` : packName;
  const safeBase = label.replace(/[^a-z0-9._ -]/gi, '_').trim() || 'Neon-Client';
  const args = [`--launch-pack=${packId}`];
  if (serverAddress) args.push(`--quick-play=${serverAddress}`);

  if (platform === 'win32') {
    const filePath = path.join(desktopDir, `${safeBase}.cmd`);
    const content = `@echo off\r\nstart "" "${execPath}" ${args.map((a) => `"${a}"`).join(' ')}\r\n`;
    fs.writeFileSync(filePath, content, 'utf8');
    return { filePath, label };
  }

  const filePath = path.join(desktopDir, `${safeBase}.desktop`);
  const execLine = `"${execPath}" ${args.map((a) => `"${a}"`).join(' ')}`;
  const content = [
    '[Desktop Entry]',
    'Type=Application',
    `Name=${label}`,
    `Comment=Launch ${packName} with Neon Client Launcher`,
    `Exec=${execLine}`,
    'Terminal=false',
    'Categories=Game;',
    '',
  ].join('\n');
  fs.writeFileSync(filePath, content, { encoding: 'utf8', mode: 0o755 });
  return { filePath, label };
}

function listNeonExports(gameDir) {
  const exports = [];
  if (!gameDir || !fs.existsSync(gameDir)) return exports;

  const worldsDir = path.join(gameDir, NEON_CLIENT_CONFIG_REL, 'worlds');
  if (fs.existsSync(worldsDir)) {
    for (const worldEntry of fs.readdirSync(worldsDir, { withFileTypes: true })) {
      if (!worldEntry.isDirectory()) continue;
      for (const file of ['stashes.json', 'waypoints.json']) {
        const full = path.join(worldsDir, worldEntry.name, file);
        if (fs.existsSync(full)) {
          const stat = fs.statSync(full);
          exports.push({
            kind: file === 'stashes.json' ? 'stashes' : 'waypoints',
            world: worldEntry.name,
            name: `${worldEntry.name}/${file}`,
            path: full,
            size: stat.size,
            mtimeMs: stat.mtimeMs,
          });
        }
      }
    }
  }

  const logsDir = path.join(gameDir, 'logs');
  if (fs.existsSync(logsDir)) {
    for (const entry of fs.readdirSync(logsDir, { withFileTypes: true })) {
      if (!entry.isFile()) continue;
      const lower = entry.name.toLowerCase();
      if (lower.includes('packet') || lower.includes('coord') || lower.includes('neon')) {
        const full = path.join(logsDir, entry.name);
        const stat = fs.statSync(full);
        exports.push({
          kind: 'log',
          world: null,
          name: entry.name,
          path: full,
          size: stat.size,
          mtimeMs: stat.mtimeMs,
        });
      }
    }
  }

  exports.sort((a, b) => b.mtimeMs - a.mtimeMs);
  return exports;
}

module.exports = {
  INSTANCE_PRESETS,
  syncSettingsToInstance,
  captureSettingsFromInstance,
  listNeonExports,
  analyzeModConflicts,
  createSnapshot,
  listSnapshots,
  restoreSnapshot,
  analyzeCrashLog,
  getLatestCrashAnalysis,
  deduplicateInstances,
  createDesktopShortcut,
};
