const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');

/**
 * Default instance root directories for popular third-party Minecraft launchers.
 */
function getKnownLauncherRoots(platform = process.platform, home = os.homedir(), env = process.env) {
  if (platform === 'win32') {
    const appData = env.APPDATA || path.join(home, 'AppData', 'Roaming');
    return [
      { launcher: 'Prism Launcher', dir: path.join(appData, 'PrismLauncher', 'instances'), nestedMinecraft: true },
      { launcher: 'Modrinth App', dir: path.join(appData, 'ModrinthApp', 'profiles'), nestedMinecraft: false },
      { launcher: 'ATLauncher', dir: path.join(appData, 'ATLauncher', 'instances'), nestedMinecraft: false },
      { launcher: 'CurseForge', dir: path.join(home, 'curseforge', 'minecraft', 'Instances'), nestedMinecraft: false },
    ];
  }
  return [
    { launcher: 'Prism Launcher', dir: path.join(home, '.local', 'share', 'PrismLauncher', 'instances'), nestedMinecraft: true },
    {
      launcher: 'Prism Launcher (Flatpak)',
      dir: path.join(home, '.var', 'app', 'org.prismlauncher.PrismLauncher', 'data', 'PrismLauncher', 'instances'),
      nestedMinecraft: true,
    },
    { launcher: 'Modrinth App', dir: path.join(home, '.config', 'ModrinthApp', 'profiles'), nestedMinecraft: false },
    { launcher: 'Modrinth App', dir: path.join(home, '.local', 'share', 'ModrinthApp', 'profiles'), nestedMinecraft: false },
    { launcher: 'ATLauncher', dir: path.join(home, '.local', 'share', 'ATLauncher', 'instances'), nestedMinecraft: false },
    { launcher: 'CurseForge', dir: path.join(home, 'curseforge', 'minecraft', 'Instances'), nestedMinecraft: false },
  ];
}

function resolveInstanceMcRoot(instanceDir, preferNested = false) {
  const candidates = preferNested
    ? [path.join(instanceDir, '.minecraft'), path.join(instanceDir, 'minecraft'), instanceDir]
    : [instanceDir, path.join(instanceDir, '.minecraft'), path.join(instanceDir, 'minecraft')];

  for (const cand of candidates) {
    if (
      fs.existsSync(path.join(cand, 'mods')) ||
      fs.existsSync(path.join(cand, 'saves')) ||
      fs.existsSync(path.join(cand, 'config')) ||
      fs.existsSync(path.join(cand, 'options.txt'))
    ) {
      return cand;
    }
  }
  return null;
}

function detectMcVersionFromInstance(instanceDir) {
  // Prism mmc-pack.json
  try {
    const mmc = JSON.parse(fs.readFileSync(path.join(instanceDir, 'mmc-pack.json'), 'utf8'));
    const mc = (mmc.components || []).find((c) => c.uid === 'net.minecraft');
    if (mc?.version) return mc.version;
  } catch { /* ignore */ }
  // Modrinth profile.json
  try {
    const prof = JSON.parse(fs.readFileSync(path.join(instanceDir, 'profile.json'), 'utf8'));
    if (prof.metadata?.game_version) return prof.metadata.game_version;
  } catch { /* ignore */ }
  // CurseForge minecraftinstance.json
  try {
    const cf = JSON.parse(fs.readFileSync(path.join(instanceDir, 'minecraftinstance.json'), 'utf8'));
    if (cf.gameVersion) return cf.gameVersion;
  } catch { /* ignore */ }
  // ATLauncher instance.json
  try {
    const at = JSON.parse(fs.readFileSync(path.join(instanceDir, 'instance.json'), 'utf8'));
    if (at.id) return at.id;
  } catch { /* ignore */ }
  return '1.21.11';
}

function countJarFiles(dir) {
  try {
    return fs.readdirSync(dir).filter((f) => /\.jar(\.disabled)?$/i.test(f)).length;
  } catch {
    return 0;
  }
}

/**
 * Scans known third-party launcher directories and returns importable instances (read-only).
 */
function discoverExternalInstances(roots = getKnownLauncherRoots()) {
  const found = [];
  const seen = new Set();

  for (const root of roots) {
    if (!fs.existsSync(root.dir)) continue;
    let entries = [];
    try {
      entries = fs.readdirSync(root.dir, { withFileTypes: true });
    } catch {
      continue;
    }
    for (const ent of entries) {
      if (!ent.isDirectory() || ent.name.startsWith('.')) continue;
      const instDir = path.join(root.dir, ent.name);
      const mcRoot = resolveInstanceMcRoot(instDir, root.nestedMinecraft);
      if (!mcRoot || seen.has(mcRoot)) continue;
      seen.add(mcRoot);

      found.push({
        launcher: root.launcher,
        name: ent.name,
        instanceDir: instDir,
        mcRoot,
        mcVersion: detectMcVersionFromInstance(instDir),
        modCount: countJarFiles(path.join(mcRoot, 'mods')),
      });
    }
  }
  return found;
}

const COPY_SUBDIRS = ['mods', 'config', 'saves', 'resourcepacks', 'shaderpacks', 'datapacks'];
const COPY_FILES = ['options.txt', 'servers.dat', 'hotbar.nbt'];

function copyDirRecursive(src, dest) {
  fs.mkdirSync(dest, { recursive: true });
  for (const ent of fs.readdirSync(src, { withFileTypes: true })) {
    const s = path.join(src, ent.name);
    const d = path.join(dest, ent.name);
    if (ent.isDirectory()) {
      copyDirRecursive(s, d);
    } else if (ent.isFile()) {
      fs.copyFileSync(s, d);
    }
  }
}

/**
 * Non-destructively imports an external instance into a fresh isolated Neon Launcher pack.
 * Never modifies or deletes anything in the source directory.
 */
function importExternalInstance(sourceDir, packManager, opts = {}) {
  const mcRoot = resolveInstanceMcRoot(sourceDir, true) || sourceDir;
  if (!fs.existsSync(mcRoot)) {
    throw new Error(`Source directory does not exist: ${sourceDir}`);
  }

  const name = (opts.name || path.basename(sourceDir) || 'Imported Instance').trim();
  const mcVersion = opts.mcVersion || detectMcVersionFromInstance(sourceDir);
  const pack = packManager.createPack({
    name,
    description: `Imported from ${opts.launcher || 'external launcher'} (read-only copy).`,
    mcVersion,
    includeNeonClient: opts.includeNeonClient !== false,
    usePerformanceBase: Boolean(opts.usePerformanceBase),
  });

  let copiedDirs = 0;
  let copiedFiles = 0;

  for (const sub of COPY_SUBDIRS) {
    const srcSub = path.join(mcRoot, sub);
    if (fs.existsSync(srcSub) && fs.statSync(srcSub).isDirectory()) {
      copyDirRecursive(srcSub, path.join(pack.gameDir, sub));
      copiedDirs++;
    }
  }
  for (const file of COPY_FILES) {
    const srcFile = path.join(mcRoot, file);
    if (fs.existsSync(srcFile) && fs.statSync(srcFile).isFile()) {
      fs.copyFileSync(srcFile, path.join(pack.gameDir, file));
      copiedFiles++;
    }
  }

  return { pack, copiedDirs, copiedFiles };
}

module.exports = {
  getKnownLauncherRoots,
  resolveInstanceMcRoot,
  detectMcVersionFromInstance,
  discoverExternalInstances,
  importExternalInstance,
};
