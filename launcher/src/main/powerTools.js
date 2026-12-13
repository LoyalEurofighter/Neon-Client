const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const crypto = require('node:crypto');
const { readZipEntry, listZipEntries, zipDirectoryToFile } = require('./zipUtils');
const { fetchJson, downloadFile, USER_AGENT } = require('./utils');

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
      exploitPreventer: true,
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
      exploitPreventer: true,
    },
  },
  {
    id: 'ultra-minimal',
    name: 'Ultra Minimal',
    summary: 'Bare-minimum Fabric API + Sodium + Lithium + FerriteCore + ExploitPreventer for maximum compatibility.',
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
      exploitPreventer: true,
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
    const nestedIds = [];
    const entries = listZipEntries(buf);
    for (const entry of entries.keys()) {
      if (/^META-INF\/jars\/[^/]+\.jar$/i.test(entry)) {
        try {
          const nestedBuf = readZipEntry(buf, entry, entries);
          if (!nestedBuf) continue;
          const nestedJsonRaw = readZipEntry(nestedBuf, 'fabric.mod.json');
          if (!nestedJsonRaw) continue;
          const nestedMeta = JSON.parse(nestedJsonRaw.toString('utf8'));
          if (nestedMeta?.id) nestedIds.push(nestedMeta.id);
          if (Array.isArray(nestedMeta?.provides)) {
            for (const p of nestedMeta.provides) {
              if (p) nestedIds.push(p);
            }
          }
        } catch {
          // Ignore malformed nested jars
        }
      }
    }
    return {
      id: parsed.id || null,
      name: parsed.name || parsed.id || null,
      version: parsed.version || null,
      depends: parsed.depends || {},
      provides: Array.isArray(parsed.provides) ? parsed.provides : [],
      nestedIds: [...new Set(nestedIds)],
      breaks: parsed.breaks || {},
      conflicts: parsed.conflicts || {},
    };
  } catch {
    return null;
  }
}

/**
 * Scans an instance's mods/ folder and flags duplicate mod IDs, duplicate library stems,
 * declared Fabric `breaks` / `conflicts`, and missing required dependencies.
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
  const installedIds = new Set(['minecraft', 'java', 'fabricloader', 'fabric-loader']);

  for (const file of files) {
    const full = path.join(modsDir, file);
    let mtimeMs = 0;
    try {
      mtimeMs = fs.statSync(full).mtimeMs;
    } catch { /* ignore */ }
    const meta = readFabricModMeta(full);
    const entry = { file, meta, mtimeMs };
    metas.push(entry);

    if (meta?.id) {
      installedIds.add(meta.id);
      if (!byModId.has(meta.id)) byModId.set(meta.id, []);
      byModId.get(meta.id).push(entry);
    } else {
      const stem = normalizeModStem(file);
      if (stem.length >= 3) {
        if (!byStem.has(stem)) byStem.set(stem, []);
        byStem.get(stem).push(entry);
      }
    }

    for (const p of meta?.provides || []) {
      if (p) installedIds.add(p);
    }
    for (const nid of meta?.nestedIds || []) {
      if (nid) installedIds.add(nid);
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
      if (byModId.has(targetId) || installedIds.has(targetId)) {
        issues.push({
          severity: 'warn',
          type: 'declared-conflict',
          modId: entry.meta.id,
          files: [entry.file, ...(byModId.get(targetId) || []).map((x) => x.file)],
          message: `"${entry.meta.name || entry.meta.id}" declares a conflict with "${targetId}".`,
        });
      }
    }

    const deps = entry.meta?.depends || {};
    for (const depId of Object.keys(deps)) {
      if (!depId) continue;
      if (installedIds.has(depId)) continue;
      if (depId.startsWith('fabric-') && installedIds.has('fabric-api')) continue;
      issues.push({
        severity: 'error',
        type: 'missing-dependency',
        modId: entry.meta.id,
        missingId: depId,
        files: [entry.file],
        message: `"${entry.meta.name || entry.meta.id}" requires "${depId}" (${deps[depId]}), which is missing.`,
      });
    }
  }

  return { scanned: files.length, issues };
}

function checkModDependencies(gameDir) {
  const analysis = analyzeModConflicts(gameDir);
  return {
    scanned: analysis.scanned,
    missing: analysis.issues.filter((i) => i.type === 'missing-dependency'),
    issues: analysis.issues,
  };
}

function compareSemverish(a = '', b = '') {
  const pa = String(a).replace(/^[^0-9]*/, '').split(/[^0-9]+/).map((n) => parseInt(n, 10) || 0);
  const pb = String(b).replace(/^[^0-9]*/, '').split(/[^0-9]+/).map((n) => parseInt(n, 10) || 0);
  const len = Math.max(pa.length, pb.length);
  for (let i = 0; i < len; i++) {
    const da = pa[i] || 0;
    const db = pb[i] || 0;
    if (da !== db) return da - db;
  }
  return String(a).localeCompare(String(b));
}

function disableDuplicateMods(gameDir) {
  const modsDir = path.join(gameDir, 'mods');
  if (!fs.existsSync(modsDir)) return { kept: [], disabled: [] };

  const files = fs.readdirSync(modsDir).filter((f) => /\.jar$/i.test(f));
  const groups = new Map();

  for (const file of files) {
    const full = path.join(modsDir, file);
    const meta = readFabricModMeta(full);
    const key = meta?.id ? `id:${meta.id}` : `stem:${normalizeModStem(file)}`;
    if (key === 'stem:' || key.length < 8) continue;
    let mtimeMs = 0;
    try { mtimeMs = fs.statSync(full).mtimeMs; } catch { /* ignore */ }
    if (!groups.has(key)) groups.set(key, []);
    groups.get(key).push({ file, full, version: meta?.version || '', mtimeMs });
  }

  const kept = [];
  const disabled = [];
  for (const [, list] of groups.entries()) {
    if (list.length <= 1) continue;
    list.sort((a, b) => compareSemverish(b.version, a.version) || (b.mtimeMs - a.mtimeMs));
    kept.push(list[0].file);
    for (const dup of list.slice(1)) {
      const dst = `${dup.full}.disabled`;
      if (!fs.existsSync(dst)) {
        fs.renameSync(dup.full, dst);
        disabled.push(dup.file);
      }
    }
  }
  return { kept, disabled };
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

  let fixes = [];
  if (/java\.lang\.OutOfMemoryError/i.test(text)) {
    category = 'OutOfMemoryError';
    title = 'Out of Memory (RAM exhausted)';
    recommendation = 'Increase Memory Allocation (RAM) in Settings (e.g. 6–8 GB) or disable heavy resource packs.';
    fixes = [{ action: 'auto-tune-ram', label: 'Auto-Tune RAM & JVM Flags' }];
  } else if (/UnsupportedClassVersionError/i.test(text)) {
    category = 'JavaVersionMismatch';
    title = 'Java Version Mismatch';
    recommendation = 'This Minecraft version requires a newer Java runtime. Open the Java tab and install GraalVM 21 or Temurin 21 (or enable Auto-Java).';
    fixes = [
      { action: 'auto-select-java', label: 'Auto-Select Compatible Java' },
      { action: 'open-java', label: 'Open Java Manager' },
    ];
  } else if (/Incompatible mods found|ModResolutionException|requires any version of/i.test(text)) {
    category = 'MissingDependency';
    title = 'Missing or Incompatible Mod Dependency';
    recommendation = 'Install the missing dependency from Discover or remove/disable the conflicting mod in Library.';
    fixes = [{ action: 'scan-mods', label: 'Scan Mod Dependencies' }];
  } else if (/MixinApplyError|MixinTransformerError|InvalidInjectionException/i.test(text)) {
    category = 'MixinConflict';
    title = 'Mod Mixin Conflict';
    recommendation = 'Two mods are patching the same Minecraft class. Try disabling the highlighted mod or rolling back to a pre-change snapshot.';
    fixes = [
      { action: 'update-mods', label: 'Check Modrinth Mod Updates' },
      { action: 'scan-mods', label: 'Scan Mod Conflicts' },
    ];
  } else if (/NoSuchMethodError|NoClassDefFoundError|IncompatibleClassChangeError/i.test(text)) {
    category = 'ApiMismatch';
    title = 'Mod / API Version Mismatch';
    recommendation = 'A mod was compiled against a different Fabric API or dependency version. Check Modrinth for mod updates.';
    fixes = [
      { action: 'update-mods', label: 'Check Modrinth Mod Updates' },
      { action: 'scan-mods', label: 'Scan Mod Dependencies' },
    ];
  } else if (/VerifyError|LinkageError|ClassCastException/i.test(text)) {
    category = 'LinkageError';
    title = 'JVM Bytecode / Linkage Error';
    recommendation = 'A mod loaded incompatible bytecode or conflicted with another mod. Check for duplicate JARs and update your mods.';
    fixes = [
      { action: 'disable-duplicates', label: 'Disable Duplicate Mods' },
      { action: 'update-mods', label: 'Check Modrinth Mod Updates' },
    ];
  } else if (/\b(?:Iris|Oculus)\b.*?(?:Shader|Pipeline|Program)|glCompileShader|GL_INVALID_OPERATION/i.test(text)) {
    category = 'ShaderConflict';
    title = 'Shader Pack / Rendering Conflict';
    recommendation = 'A shader pack or rendering mod failed to compile/bind GL state. Try disabling active shader packs.';
    fixes = [{ action: 'open-shaders', label: 'Manage Shaderpacks' }];
  } else if (/GLFW error|OpenGL|Pixel format not accelerated|WGL:/i.test(text)) {
    category = 'OpenGLDriverError';
    title = 'Graphics / OpenGL Driver Error';
    recommendation = 'Update your GPU drivers or try disabling experimental rendering mods/shaders.';
  } else if (culprits.size > 0) {
    category = 'ModException';
    title = 'Mod Runtime Crash';
    recommendation = 'Try updating or temporarily disabling the highlighted mod(s), or roll back to a previous snapshot.';
    fixes = [{ action: 'update-mods', label: 'Check Modrinth Mod Updates' }];
  }

  return {
    category,
    title,
    culprits: [...culprits],
    recommendation,
    fixes,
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

function readNeonExport(filePath, gameDir) {
  if (!filePath || !gameDir) throw new Error('File path and gameDir are required.');
  const baseDir = path.resolve(gameDir);
  const resolved = path.resolve(filePath);
  const rel = path.relative(baseDir, resolved);
  if (!rel || rel.startsWith('..') || path.isAbsolute(rel)) {
    throw new Error('Access denied outside instance directory.');
  }
  const allowedPrefixes = [path.join('config', 'neon-client', 'worlds') + path.sep, `logs${path.sep}`];
  if (!allowedPrefixes.some((p) => rel.startsWith(p))) {
    throw new Error('Only Neon Client exports or logs can be opened here.');
  }
  if (!fs.existsSync(resolved)) {
    throw new Error('Export file not found.');
  }
  const stat = fs.statSync(resolved);
  const maxBytes = 256 * 1024;
  let truncated = false;
  let text = '';
  if (stat.size > maxBytes) {
    truncated = true;
    const fd = fs.openSync(resolved, 'r');
    try {
      const buf = Buffer.alloc(maxBytes);
      fs.readSync(fd, buf, 0, maxBytes, stat.size - maxBytes);
      text = buf.toString('utf8');
    } finally {
      fs.closeSync(fd);
    }
  } else {
    text = fs.readFileSync(resolved, 'utf8');
  }

  let parsed = null;
  if (/\.json$/i.test(resolved)) {
    try {
      parsed = JSON.parse(text);
    } catch {
      parsed = null;
    }
  }

  return {
    name: path.basename(resolved),
    relPath: rel,
    size: stat.size,
    mtimeMs: stat.mtimeMs,
    truncated,
    text,
    parsed,
  };
}

// ============================================================================
// 8. One-Click Modrinth Mod Updater (by JAR SHA-1)
// ============================================================================
function sha1File(filePath) {
  const buf = fs.readFileSync(filePath);
  return crypto.createHash('sha1').update(buf).digest('hex');
}

async function checkModrinthModUpdates(gameDir, mcVersion, { loader = 'fabric', fetchFn = globalThis.fetch } = {}) {
  const modsDir = path.join(gameDir, 'mods');
  if (!fs.existsSync(modsDir)) {
    return { scanned: 0, checked: 0, updates: [] };
  }
  if (typeof fetchFn !== 'function') {
    throw new Error('No fetch implementation available for Modrinth updates.');
  }

  const files = fs.readdirSync(modsDir).filter((f) => /\.jar$/i.test(f));
  const byHash = new Map();
  const hashes = [];

  for (const file of files) {
    const full = path.join(modsDir, file);
    try {
      const hash = sha1File(full);
      const meta = readFabricModMeta(full);
      byHash.set(hash, { file, full, meta });
      hashes.push(hash);
    } catch {
      // Skip unreadable file
    }
  }

  if (hashes.length === 0) {
    return { scanned: files.length, checked: 0, updates: [] };
  }

  const updates = [];
  const targetVersion = String(mcVersion || '1.21.11');
  for (let i = 0; i < hashes.length; i += 100) {
    const batch = hashes.slice(i, i + 100);
    const res = await fetchFn('https://api.modrinth.com/v2/version_files/update', {
      method: 'POST',
      headers: {
        'User-Agent': USER_AGENT,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        hashes: batch,
        algorithm: 'sha1',
        loaders: [loader],
        game_versions: [targetVersion],
      }),
    });
    if (!res || !res.ok) {
      throw new Error(`Modrinth update check failed (${res ? res.status : 'no response'})`);
    }
    const payload = await res.json();
    for (const [oldHash, latestVersion] of Object.entries(payload || {})) {
      const local = byHash.get(oldHash);
      if (!local || !latestVersion || !Array.isArray(latestVersion.files) || latestVersion.files.length === 0) {
        continue;
      }
      const latestFile = latestVersion.files.find((f) => f.primary) || latestVersion.files[0];
      const newSha1 = latestFile?.hashes?.sha1 || '';
      if (!latestFile?.url || !latestFile?.filename) continue;
      if (newSha1 && newSha1 === oldHash) continue;

      updates.push({
        currentFile: local.file,
        currentSha1: oldHash,
        modId: local.meta?.id || latestVersion.project_id || local.file,
        modName: local.meta?.name || local.file,
        currentVersion: local.meta?.version || 'unknown',
        projectId: latestVersion.project_id || null,
        latestVersionId: latestVersion.id || null,
        latestVersionNumber: latestVersion.version_number || 'latest',
        latestFileName: path.basename(latestFile.filename),
        downloadUrl: latestFile.url,
        size: latestFile.size || 0,
        sha1: newSha1,
      });
    }
  }

  updates.sort((a, b) => String(a.modName).localeCompare(String(b.modName)));
  return { scanned: files.length, checked: hashes.length, updates };
}

async function applyModrinthModUpdates(
  gameDir,
  updates = [],
  { createBackup = true, downloadFn = downloadFile, snapshotsRoot = '', packId = 'instance' } = {}
) {
  const modsDir = path.join(gameDir, 'mods');
  fs.mkdirSync(modsDir, { recursive: true });
  const list = Array.isArray(updates) ? updates : [];
  if (list.length === 0) {
    return { updated: [], failed: [] };
  }

  if (createBackup) {
    try {
      const snapRoot = snapshotsRoot || path.join(path.dirname(gameDir), '.neon-snapshots');
      createSnapshot(snapRoot, packId, gameDir, `pre-update-${new Date().toISOString().slice(0, 16).replace(/[:T]/g, '-')}`);
    } catch {
      // Snapshot is best-effort
    }
  }

  const updated = [];
  const failed = [];
  for (const upd of list) {
    const currentName = path.basename(String(upd.currentFile || ''));
    const nextName = path.basename(String(upd.latestFileName || ''));
    if (!upd.downloadUrl || !nextName) {
      failed.push({ modId: upd.modId || currentName, error: 'Missing download metadata' });
      continue;
    }
    const dst = path.join(modsDir, nextName);
    const tmp = path.join(modsDir, `.${nextName}.upd.tmp`);
    try {
      await downloadFn(upd.downloadUrl, tmp);
      if (upd.sha1) {
        const actualSha1 = sha1File(tmp);
        if (actualSha1.toLowerCase() !== String(upd.sha1).toLowerCase()) {
          throw new Error(`SHA-1 mismatch (expected ${upd.sha1}, got ${actualSha1})`);
        }
      }
      if (currentName && currentName !== nextName) {
        const oldPath = path.join(modsDir, currentName);
        if (fs.existsSync(oldPath)) fs.unlinkSync(oldPath);
      }
      fs.renameSync(tmp, dst);
      updated.push({
        modId: upd.modId || nextName,
        modName: upd.modName || nextName,
        from: currentName,
        to: nextName,
        version: upd.latestVersionNumber || '',
      });
    } catch (err) {
      try {
        if (fs.existsSync(tmp)) fs.unlinkSync(tmp);
      } catch { /* ignore */ }
      failed.push({ modId: upd.modId || currentName, error: err.message });
    }
  }

  return { updated, failed };
}

async function autoUpdatePackModsOnLaunch(
  gameDir,
  mcVersion,
  {
    enabled = true,
    packEnabled = true,
    offline = false,
    snapshotsRoot = '',
    packId = 'instance',
    fetchFn = globalThis.fetch,
    downloadFn = downloadFile,
    log = null,
  } = {}
) {
  if (!enabled || !packEnabled || offline) {
    return { skipped: true, reason: offline ? 'offline' : 'disabled', checked: 0, updated: [], failed: [] };
  }
  try {
    const check = await checkModrinthModUpdates(gameDir, mcVersion, { fetchFn });
    if (!check.updates.length) {
      if (log) log(`Auto-update mods: all ${check.checked} Modrinth mod(s) are up to date.`);
      return { skipped: false, checked: check.checked, updated: [], failed: [] };
    }
    if (log) log(`Auto-updating ${check.updates.length} Modrinth mod(s) in modpack before launch...`);
    const applied = await applyModrinthModUpdates(gameDir, check.updates, {
      createBackup: true,
      snapshotsRoot,
      packId,
      downloadFn,
    });
    if (log) {
      log(
        `Auto-updated ${applied.updated.length} mod(s)${applied.failed.length ? ` (${applied.failed.length} failed)` : ''}.`,
        applied.failed.length ? 'warn' : 'success'
      );
    }
    return { skipped: false, checked: check.checked, updated: applied.updated, failed: applied.failed };
  } catch (err) {
    if (log) log(`Auto-update modpack mods skipped (${err.message}).`, 'warn');
    return { skipped: true, reason: 'error', error: err.message, checked: 0, updated: [], failed: [] };
  }
}

// ============================================================================
// 9. World / Save Quick-Backup & Instance Save Migrator
// ============================================================================
function validateWorldName(worldName) {
  const name = String(worldName || '').trim();
  if (!name || name === '.' || name === '..' || /[\\/\0]/.test(name)) {
    throw new Error('Invalid world name.');
  }
  return name;
}

function measureDirSize(dirPath) {
  let total = 0;
  try {
    for (const entry of fs.readdirSync(dirPath, { withFileTypes: true })) {
      const full = path.join(dirPath, entry.name);
      if (entry.isDirectory()) total += measureDirSize(full);
      else if (entry.isFile()) total += fs.statSync(full).size;
    }
  } catch { /* ignore */ }
  return total;
}

function listWorlds(gameDir) {
  const savesDir = path.join(gameDir, 'saves');
  if (!fs.existsSync(savesDir)) return [];
  const worlds = [];
  for (const entry of fs.readdirSync(savesDir, { withFileTypes: true })) {
    if (!entry.isDirectory()) continue;
    const full = path.join(savesDir, entry.name);
    const levelDat = path.join(full, 'level.dat');
    let mtimeMs = 0;
    try {
      mtimeMs = fs.statSync(fs.existsSync(levelDat) ? levelDat : full).mtimeMs;
    } catch { /* ignore */ }
    worlds.push({
      name: entry.name,
      path: full,
      hasLevelDat: fs.existsSync(levelDat),
      size: measureDirSize(full),
      mtimeMs,
    });
  }
  worlds.sort((a, b) => b.mtimeMs - a.mtimeMs);
  return worlds;
}

function resolveBackupDir(gameDir, backupRootDir) {
  return backupRootDir ? path.resolve(backupRootDir) : path.join(gameDir, 'world-backups');
}

function backupWorld(gameDir, worldName, backupRootDir) {
  const safeName = validateWorldName(worldName);
  const worldDir = path.join(gameDir, 'saves', safeName);
  if (!fs.existsSync(worldDir)) {
    throw new Error(`World "${safeName}" not found.`);
  }
  const destRoot = resolveBackupDir(gameDir, backupRootDir);
  fs.mkdirSync(destRoot, { recursive: true });
  const stamp = new Date().toISOString().replace(/[:.]/g, '-').slice(0, 19);
  const archiveName = `${safeName}_${stamp}.zip`;
  const archivePath = path.join(destRoot, archiveName);
  const zipped = zipDirectoryToFile(worldDir, archivePath, { rootPrefix: safeName });
  return {
    worldName: safeName,
    archiveName,
    archivePath: zipped.filePath,
    files: zipped.files,
    size: zipped.size,
    createdAt: new Date().toISOString(),
  };
}

function listWorldBackups(gameDir, worldName = '', backupRootDir) {
  const destRoot = resolveBackupDir(gameDir, backupRootDir);
  if (!fs.existsSync(destRoot)) return [];
  const filterSafe = worldName ? validateWorldName(worldName) : '';
  const items = [];
  for (const entry of fs.readdirSync(destRoot, { withFileTypes: true })) {
    if (!entry.isFile() || !/\.zip$/i.test(entry.name)) continue;
    if (filterSafe && !entry.name.startsWith(`${filterSafe}_`)) continue;
    const full = path.join(destRoot, entry.name);
    try {
      const st = fs.statSync(full);
      items.push({
        archiveName: entry.name,
        archivePath: full,
        size: st.size,
        mtimeMs: st.mtimeMs,
      });
    } catch { /* ignore */ }
  }
  items.sort((a, b) => b.mtimeMs - a.mtimeMs);
  return items;
}

function migrateWorldBetweenInstances(
  srcGameDir,
  dstGameDir,
  worldName,
  { targetName = '', overwrite = false, backupFirst = true } = {}
) {
  const safeSrcName = validateWorldName(worldName);
  const safeDstName = validateWorldName(targetName || safeSrcName);
  if (path.resolve(srcGameDir) === path.resolve(dstGameDir) && safeSrcName === safeDstName) {
    throw new Error('Source and destination world paths are identical.');
  }
  const srcWorld = path.join(srcGameDir, 'saves', safeSrcName);
  if (!fs.existsSync(srcWorld)) {
    throw new Error(`Source world "${safeSrcName}" not found.`);
  }
  const dstSaves = path.join(dstGameDir, 'saves');
  fs.mkdirSync(dstSaves, { recursive: true });
  const dstWorld = path.join(dstSaves, safeDstName);

  let backup = null;
  if (fs.existsSync(dstWorld)) {
    if (!overwrite) {
      throw new Error(`Destination already has a world named "${safeDstName}". Enable overwrite or choose a new name.`);
    }
    if (backupFirst) {
      backup = backupWorld(dstGameDir, safeDstName);
    }
    fs.rmSync(dstWorld, { recursive: true, force: true });
  }

  copyDirRecursive(srcWorld, dstWorld);

  const srcNeonWorld = path.join(srcGameDir, NEON_CLIENT_CONFIG_REL, 'worlds', safeSrcName);
  const dstNeonWorld = path.join(dstGameDir, NEON_CLIENT_CONFIG_REL, 'worlds', safeDstName);
  let migratedNeonData = false;
  if (fs.existsSync(srcNeonWorld)) {
    migratedNeonData = copyDirRecursive(srcNeonWorld, dstNeonWorld);
  }

  return {
    worldName: safeDstName,
    srcPath: srcWorld,
    dstPath: dstWorld,
    backup,
    migratedNeonData,
  };
}

// ============================================================================
// 10. Server Quick-Join Neon Client Profiles
// ============================================================================
const STARTER_NEON_PROFILES = [
  { id: 'default', name: 'Default', description: 'Balanced utility, HUD, and performance defaults.' },
  { id: 'Legit', name: 'Legit', description: 'HUD, Fullbright, Zoom, ShulkerPeek, Armor/Potion/Item/CombatStats HUD & Crosshair.' },
  { id: 'SMP', name: 'SMP / Survival', description: 'Legit utilities plus StorageESP, WeatherNotifier, CoordSnapper, Trajectories & Keybinds.' },
  { id: 'Mace-PvP', name: 'Mace PvP', description: 'TargetHUD, CombatStatsHUD, ViewModel, MaceSwap, AutoTotem, KeyWindCharge & KeyPearl.' },
  { id: 'Anticheat-Lab', name: 'Anticheat Lab', description: 'HUD, TargetHUD, CombatStatsHUD, PacketLogger, KillAura, Velocity, Speed & NoFall.' },
];

function listNeonProfiles(gameDir) {
  const byLower = new Map();
  for (const starter of STARTER_NEON_PROFILES) {
    byLower.set(starter.id.toLowerCase(), { ...starter, source: 'starter' });
  }
  if (gameDir) {
    const profilesDir = path.join(gameDir, NEON_CLIENT_CONFIG_REL, 'profiles');
    if (fs.existsSync(profilesDir)) {
      for (const entry of fs.readdirSync(profilesDir, { withFileTypes: true })) {
        if (!entry.isFile() || !/\.json$/i.test(entry.name)) continue;
        const id = entry.name.replace(/\.json$/i, '').replace(/[^a-zA-Z0-9._-]/g, '');
        if (!id) continue;
        const key = id.toLowerCase();
        const existing = byLower.get(key);
        byLower.set(key, {
          id: existing ? existing.id : id,
          name: existing?.name || id,
          description: existing?.description || 'Custom saved Neon Client profile',
          source: existing ? existing.source : 'custom',
        });
      }
    }
  }
  return [...byLower.values()];
}

function applyNeonProfileSelection(gameDir, profileId) {
  if (!gameDir) throw new Error('gameDir is required.');
  const clean = String(profileId || '')
    .trim()
    .replace(/[^a-zA-Z0-9._-]/g, '');
  const configDir = path.join(gameDir, NEON_CLIENT_CONFIG_REL);
  const overridePath = path.join(configDir, 'launcher-profile.json');
  if (!clean || clean.toLowerCase() === 'none') {
    try {
      if (fs.existsSync(overridePath)) fs.unlinkSync(overridePath);
    } catch { /* ignore */ }
    return { profileId: '', cleared: true, filePath: overridePath };
  }
  fs.mkdirSync(configDir, { recursive: true });
  const payload = {
    activeProfile: clean,
    selectedAt: new Date().toISOString(),
  };
  fs.writeFileSync(overridePath, JSON.stringify(payload, null, 2), 'utf8');
  return { profileId: clean, cleared: false, filePath: overridePath };
}

module.exports = {
  INSTANCE_PRESETS,
  STARTER_NEON_PROFILES,
  syncSettingsToInstance,
  captureSettingsFromInstance,
  listNeonExports,
  readNeonExport,
  readFabricModMeta,
  analyzeModConflicts,
  checkModDependencies,
  disableDuplicateMods,
  sha1File,
  checkModrinthModUpdates,
  applyModrinthModUpdates,
  autoUpdatePackModsOnLaunch,
  validateWorldName,
  listWorlds,
  backupWorld,
  listWorldBackups,
  migrateWorldBetweenInstances,
  listNeonProfiles,
  applyNeonProfileSelection,
  createSnapshot,
  listSnapshots,
  restoreSnapshot,
  analyzeCrashLog,
  getLatestCrashAnalysis,
  deduplicateInstances,
  createDesktopShortcut,
};
