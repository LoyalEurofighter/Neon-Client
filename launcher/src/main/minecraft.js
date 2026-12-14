const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { spawn } = require('node:child_process');
const { fetchJson, downloadFile, detectJava21 } = require('./utils');
const { MC_VERSION } = require('./modUpdater');

const FABRIC_META_API = `https://meta.fabricmc.net/v2/versions/loader/${MC_VERSION}`;
const MOJANG_MANIFEST_API = 'https://piston-meta.mojang.com/mc/game/version_manifest_v2.json';
const MOJANG_RESOURCES_BASE = 'https://resources.download.minecraft.net';

function getMinecraftOsName(platform = process.platform) {
  if (platform === 'win32') return 'windows';
  if (platform === 'darwin') return 'osx';
  return 'linux';
}

function ruleMatches(rules, platform = process.platform) {
  if (!Array.isArray(rules) || rules.length === 0) return true;
  const osName = getMinecraftOsName(platform);
  let allowed = false;
  for (const rule of rules) {
    if (rule.features) continue; // skip feature-gated rules (demo, custom resolution, etc.)
    const osRule = rule.os;
    const matches = !osRule || !osRule.name || osRule.name === osName;
    if (matches) {
      allowed = rule.action === 'allow';
    }
  }
  return allowed;
}

function mavenCoordinateToPath(coord) {
  const parts = coord.split(':');
  const group = parts[0].replace(/\./g, '/');
  const artifact = parts[1];
  const version = parts[2];
  const classifier = parts[3] ? `-${parts[3]}` : '';
  return `${group}/${artifact}/${version}/${artifact}-${version}${classifier}.jar`;
}

/**
 * Installs Fabric Loader for MC 1.21.11 into <mcDir>/versions/ and creates/updates
 * the "Neon Client 1.21.11" profile in <mcDir>/launcher_profiles.json.
 */
async function ensureFabricProfile(mcDir, ramGb, jvmArgs, iconDataUri, onProgress, log, options = {}) {
  const targetMcVersion = options.mcVersion || MC_VERSION;
  const targetGameDir = options.gameDir || mcDir;
  const profileDisplayName = options.profileName || `Neon Client ${targetMcVersion}`;
  const offline = Boolean(options.offline);

  const findCachedProfile = () => {
    const versionsDir = path.join(mcDir, 'versions');
    if (!fs.existsSync(versionsDir)) return null;
    const prefix = 'fabric-loader-';
    const suffix = `-${targetMcVersion}`;
    const candidates = fs
      .readdirSync(versionsDir, { withFileTypes: true })
      .filter((d) => d.isDirectory() && d.name.startsWith(prefix) && d.name.endsWith(suffix))
      .map((d) => d.name)
      .sort()
      .reverse();
    for (const profileId of candidates) {
      const jsonPath = path.join(versionsDir, profileId, `${profileId}.json`);
      if (fs.existsSync(jsonPath)) {
        const loaderVersion = profileId.slice(prefix.length, profileId.length - suffix.length);
        return {
          profileId,
          loaderVersion,
          profileJsonPath: jsonPath,
          fabricProfile: JSON.parse(fs.readFileSync(jsonPath, 'utf8')),
        };
      }
    }
    return null;
  };

  let loaderVersion;
  let profileId;
  let fabricProfile;

  if (offline) {
    const cached = findCachedProfile();
    if (!cached) {
      throw new Error(`Offline mode requires Fabric to be launched online at least once for MC ${targetMcVersion}.`);
    }
    loaderVersion = cached.loaderVersion;
    profileId = cached.profileId;
    fabricProfile = cached.fabricProfile;
    if (log) log(`Using cached Fabric profile (Offline/Fast): ${profileId}`);
    if (onProgress) onProgress({ stage: 'fabric', label: `Cached Fabric (${targetMcVersion})`, percent: 18 });
  } else {
    const fabricMetaUrl = `https://meta.fabricmc.net/v2/versions/loader/${targetMcVersion}`;
    if (log) log(`Checking Fabric Loader for Minecraft ${targetMcVersion}...`);
    if (onProgress) onProgress({ stage: 'fabric', label: `Fetching Fabric Loader (${targetMcVersion})...`, percent: 15 });

    let loaders;
    try {
      loaders = await fetchJson(fabricMetaUrl);
    } catch (err) {
      const cached = findCachedProfile();
      if (cached) {
        loaderVersion = cached.loaderVersion;
        profileId = cached.profileId;
        fabricProfile = cached.fabricProfile;
        if (log) log(`Network unreachable; falling back to cached Fabric profile ${profileId}`, 'warn');
      } else {
        throw err;
      }
    }

    if (!fabricProfile) {
      if (!Array.isArray(loaders) || loaders.length === 0) {
        throw new Error(`No Fabric Loader found for Minecraft ${targetMcVersion}`);
      }
      const chosen = loaders.find((l) => l.loader && l.loader.stable) || loaders[0];
      loaderVersion = chosen.loader.version;
      profileId = `fabric-loader-${loaderVersion}-${targetMcVersion}`;

      const versionDir = path.join(mcDir, 'versions', profileId);
      const profileJsonPath = path.join(versionDir, `${profileId}.json`);

      if (fs.existsSync(profileJsonPath)) {
        fabricProfile = JSON.parse(fs.readFileSync(profileJsonPath, 'utf8'));
        if (log) log(`Fabric profile already installed: ${profileId}`);
      } else {
        const profileUrl = `https://meta.fabricmc.net/v2/versions/loader/${targetMcVersion}/${loaderVersion}/profile/json`;
        if (log) log(`Installing Fabric profile ${profileId}...`);
        fabricProfile = await fetchJson(profileUrl);
        await fs.promises.mkdir(versionDir, { recursive: true });
        await fs.promises.writeFile(profileJsonPath, JSON.stringify(fabricProfile, null, 2), 'utf8');
      }
    }
  }

  // Upsert profile into launcher_profiles.json for the Official Minecraft Launcher
  const launcherProfilesPath = path.join(mcDir, 'launcher_profiles.json');
  let lpData = { profiles: {}, version: 3 };
  try {
    if (fs.existsSync(launcherProfilesPath)) {
      lpData = JSON.parse(fs.readFileSync(launcherProfilesPath, 'utf8'));
      if (!lpData.profiles || typeof lpData.profiles !== 'object') {
        lpData.profiles = {};
      }
    }
  } catch {
    lpData = { profiles: {}, version: 3 };
  }

  const nowIso = new Date().toISOString();
  const extraArgs = (jvmArgs || '').trim();
  const javaArgs = `-Xmx${ramGb}G ${extraArgs}`.trim();

  const profileEntry = {
    created: lpData.profiles['neon-client-1.21.11']?.created || nowIso,
    icon: iconDataUri || 'Redstone_Block',
    javaArgs,
    lastUsed: nowIso,
    lastVersionId: profileId,
    name: profileDisplayName,
    type: 'custom',
  };
  if (path.resolve(targetGameDir) !== path.resolve(mcDir)) {
    profileEntry.gameDir = targetGameDir;
  }
  lpData.profiles['neon-client-1.21.11'] = profileEntry;

  await fs.promises.mkdir(mcDir, { recursive: true });
  await fs.promises.writeFile(launcherProfilesPath, JSON.stringify(lpData, null, 2), 'utf8');
  if (log) log(`Synced "${profileDisplayName}" profile in launcher_profiles.json (${javaArgs})`);

  return { profileId, loaderVersion, mcVersion: targetMcVersion, fabricProfile };
}

/**
 * Launches the installed Official Minecraft Launcher (or Prism Launcher if the selected path is Prism)
 * on Windows or Linux.
 */
async function openOfficialMinecraftLauncher(mcDir, log) {
  const isWin = process.platform === 'win32';

  if (mcDir.toLowerCase().includes('prismlauncher')) {
    const prismBin = isWin ? 'prismlauncher.exe' : 'prismlauncher';
    if (log) log(`Opening Prism Launcher...`);
    const child = spawn(prismBin, [], { detached: true, stdio: 'ignore' });
    child.unref();
    return { launched: true, launcher: 'Prism Launcher' };
  }

  if (isWin) {
    // Try UWP Microsoft Store Minecraft Launcher first, then classic Win32 paths
    const classicCandidates = [
      'C:\\XboxGames\\Minecraft Launcher\\Content\\Minecraft.exe',
      'C:\\Program Files (x86)\\Minecraft Launcher\\MinecraftLauncher.exe',
      path.join(process.env.LOCALAPPDATA || '', 'Programs', 'Minecraft Launcher', 'MinecraftLauncher.exe'),
    ];

    for (const exe of classicCandidates) {
      if (exe && fs.existsSync(exe)) {
        if (log) log(`Launching Minecraft Launcher: ${exe}`);
        spawn(exe, [], { detached: true, stdio: 'ignore' }).unref();
        return { launched: true, launcher: exe };
      }
    }

    if (log) log(`Opening Microsoft Store Minecraft Launcher via shell:AppsFolder...`);
    spawn('explorer.exe', ['shell:AppsFolder\\Microsoft.4297127D64EC6_8wekyb3d8bbwe!Minecraft'], {
      detached: true,
      stdio: 'ignore',
    }).unref();
    return { launched: true, launcher: 'Minecraft Launcher (Microsoft Store)' };
  }

  // Linux: check native minecraft-launcher or Flatpak
  const linuxCandidates = [
    { cmd: 'minecraft-launcher', args: [] },
    { cmd: '/usr/bin/minecraft-launcher', args: [] },
    { cmd: 'flatpak', args: ['run', 'com.mojang.Minecraft'] },
  ];

  for (const cand of linuxCandidates) {
    try {
      const ok = await new Promise((resolve) => {
        const probe = spawn('which', [cand.cmd]);
        probe.on('exit', (code) => resolve(code === 0));
        probe.on('error', () => resolve(false));
      });
      if (!ok) continue;

      if (cand.cmd === 'flatpak') {
        const hasFlatpakApp = await new Promise((resolve) => {
          const p = spawn('flatpak', ['info', 'com.mojang.Minecraft']);
          p.on('exit', (code) => resolve(code === 0));
          p.on('error', () => resolve(false));
        });
        if (!hasFlatpakApp) continue;
      }

      if (log) log(`Launching ${cand.cmd} ${cand.args.join(' ')}`.trim());
      spawn(cand.cmd, cand.args, { detached: true, stdio: 'ignore' }).unref();
      return { launched: true, launcher: cand.cmd };
    } catch {
      // try next
    }
  }

  throw new Error(
    'Could not find Minecraft Launcher installed on this system. Switch Launch Mode to "Direct Launch (Standalone)" in Settings, or open your Minecraft Launcher manually — Neon Client is already installed & updated!'
  );
}

/**
 * Ensures vanilla MC 1.21.11 JSON, client JAR, libraries, Fabric libraries, and assets
 * are present, then directly launches Minecraft with Fabric + Neon Client.
 */
async function directLaunchMinecraft({
  mcDir,
  gameDir,
  fabricInfo,
  ramGb,
  jvmArgs,
  javaPath,
  username,
  credentials,
  quickPlayServer,
  onProgress,
  onLog,
  onExit,
}) {
  const log = (msg) => onLog && onLog(msg);
  const effectiveGameDir = gameDir || mcDir;
  const targetMcVersion = fabricInfo?.mcVersion || MC_VERSION;
  await fs.promises.mkdir(effectiveGameDir, { recursive: true });

  // 1. Resolve Java 21+
  let resolvedJava = javaPath && fs.existsSync(javaPath) ? javaPath : null;
  if (!resolvedJava) {
    const detected = await detectJava21();
    if (!detected) {
      throw new Error('Java 21+ not found. Please install JDK 21 (Adoptium Temurin) or set Java path in Settings.');
    }
    resolvedJava = detected.path;
    log(`Using detected Java ${detected.major}: ${resolvedJava}`);
  }

  // 2. Fetch vanilla metadata
  const vanillaDir = path.join(mcDir, 'versions', targetMcVersion);
  const vanillaJsonPath = path.join(vanillaDir, `${targetMcVersion}.json`);
  let vanillaMeta;

  if (fs.existsSync(vanillaJsonPath)) {
    vanillaMeta = JSON.parse(fs.readFileSync(vanillaJsonPath, 'utf8'));
  } else {
    if (onProgress) onProgress({ stage: 'vanilla', label: `Fetching Minecraft ${targetMcVersion} manifest...`, percent: 10 });
    const manifest = await fetchJson(MOJANG_MANIFEST_API);
    const entry = manifest.versions.find((v) => v.id === targetMcVersion);
    if (!entry) throw new Error(`Minecraft ${targetMcVersion} not found in Mojang version manifest.`);
    vanillaMeta = await fetchJson(entry.url);
    await fs.promises.mkdir(vanillaDir, { recursive: true });
    await fs.promises.writeFile(vanillaJsonPath, JSON.stringify(vanillaMeta, null, 2), 'utf8');
  }

  // 3. Ensure vanilla client JAR
  const clientJarPath = path.join(vanillaDir, `${targetMcVersion}.jar`);
  if (!fs.existsSync(clientJarPath)) {
    log(`Downloading Minecraft ${targetMcVersion} client JAR...`);
    await downloadFile(vanillaMeta.downloads.client.url, clientJarPath, (p) => {
      if (onProgress) onProgress({ stage: 'client', label: `Downloading Minecraft ${targetMcVersion} JAR`, ...p });
    });
  }

  // 4. Collect & download libraries (Fabric + Vanilla)
  const libsDir = path.join(mcDir, 'libraries');
  const classpath = [];
  const addedArtifacts = new Set();
  const downloadQueue = [];

  const queueLib = (relPath, url, artifactKey) => {
    if (addedArtifacts.has(artifactKey)) return;
    addedArtifacts.add(artifactKey);
    const fullPath = path.join(libsDir, relPath);
    classpath.push(fullPath);
    if (!fs.existsSync(fullPath) && url) {
      downloadQueue.push({ url, fullPath, relPath });
    }
  };

  // Fabric libraries first (so newer ASM/Fabric libs win over vanilla)
  for (const lib of fabricInfo.fabricProfile.libraries || []) {
    const relPath = mavenCoordinateToPath(lib.name);
    const base = (lib.url || 'https://maven.fabricmc.net/').replace(/\/?$/, '/');
    const artifactKey = lib.name.split(':').slice(0, 2).join(':');
    queueLib(relPath, `${base}${relPath}`, artifactKey);
  }

  // Vanilla libraries respecting OS rules
  for (const lib of vanillaMeta.libraries || []) {
    if (!ruleMatches(lib.rules)) continue;
    const artifact = lib.downloads?.artifact;
    if (!artifact || !artifact.path) continue;
    const parts = (lib.name || artifact.path).split(':');
    const artifactKey = parts.length >= 2 ? `${parts[0]}:${parts[1]}${parts[3] ? ':' + parts[3] : ''}` : artifact.path;
    queueLib(artifact.path, artifact.url, artifactKey);
  }

  classpath.push(clientJarPath);

  if (downloadQueue.length > 0) {
    log(`Downloading ${downloadQueue.length} missing libraries...`);
    let done = 0;
    const concurrency = 6;
    const workers = Array.from({ length: concurrency }, async () => {
      while (downloadQueue.length > 0) {
        const item = downloadQueue.shift();
        if (!item) break;
        await downloadFile(item.url, item.fullPath);
        done++;
        if (onProgress) {
          onProgress({
            stage: 'libraries',
            label: `Downloading libraries (${done}/${done + downloadQueue.length})`,
            percent: Math.round((done / (done + downloadQueue.length)) * 100),
          });
        }
      }
    });
    await Promise.all(workers);
  }

  // 5. Ensure asset index & objects
  const assetsDir = path.join(mcDir, 'assets');
  const assetIndexId = vanillaMeta.assetIndex.id;
  const assetIndexPath = path.join(assetsDir, 'indexes', `${assetIndexId}.json`);
  let assetIndex;

  if (fs.existsSync(assetIndexPath)) {
    assetIndex = JSON.parse(fs.readFileSync(assetIndexPath, 'utf8'));
  } else {
    log(`Downloading asset index ${assetIndexId}...`);
    assetIndex = await fetchJson(vanillaMeta.assetIndex.url);
    await fs.promises.mkdir(path.dirname(assetIndexPath), { recursive: true });
    await fs.promises.writeFile(assetIndexPath, JSON.stringify(assetIndex, null, 2), 'utf8');
  }

  const missingAssets = [];
  for (const obj of Object.values(assetIndex.objects || {})) {
    const prefix = obj.hash.slice(0, 2);
    const target = path.join(assetsDir, 'objects', prefix, obj.hash);
    if (!fs.existsSync(target)) {
      missingAssets.push({
        url: `${MOJANG_RESOURCES_BASE}/${prefix}/${obj.hash}`,
        target,
      });
    }
  }

  if (missingAssets.length > 0) {
    log(`Downloading ${missingAssets.length} Minecraft assets (first launch only)...`);
    const totalAssets = missingAssets.length;
    let doneAssets = 0;
    const workers = Array.from({ length: 10 }, async () => {
      while (missingAssets.length > 0) {
        const item = missingAssets.shift();
        if (!item) break;
        await downloadFile(item.url, item.target);
        doneAssets++;
        if (onProgress && (doneAssets % 25 === 0 || doneAssets === totalAssets)) {
          onProgress({
            stage: 'assets',
            label: `Downloading game assets (${doneAssets}/${totalAssets})`,
            percent: Math.round((doneAssets / totalAssets) * 100),
          });
        }
      }
    });
    await Promise.all(workers);
  }

  // 6. Build JVM + Game arguments (supports Microsoft OAuth, User Token, and Offline accounts)
  const effectiveUser = credentials?.username || username || 'NeonPlayer';
  const safeUser = effectiveUser.replace(/[^a-zA-Z0-9_]/g, '').slice(0, 16) || 'NeonPlayer';
  const fallbackOfflineUuid = crypto
    .createHash('md5')
    .update(`OfflinePlayer:${safeUser}`)
    .digest('hex')
    .replace(/(.{8})(.{4})(.{4})(.{4})(.{12})/, '$1-$2-$3-$4-$5');

  const launchUuid = credentials?.uuid || fallbackOfflineUuid;
  const launchToken = credentials?.accessToken || '0';
  const launchUserType = credentials?.userType || 'legacy';

  const nativesDir = path.join(mcDir, 'versions', fabricInfo.profileId, 'natives');
  await fs.promises.mkdir(nativesDir, { recursive: true });

  const cpSep = process.platform === 'win32' ? ';' : ':';
  const extraJvm = (jvmArgs || '').trim().split(/\s+/).filter(Boolean);
  const mainClass = fabricInfo.fabricProfile.mainClass || 'net.fabricmc.loader.impl.launch.knot.KnotClient';

  const args = [
    `-Xmx${ramGb}G`,
    '-Xms1G',
    ...extraJvm,
    `-Djava.library.path=${nativesDir}`,
    '-Dminecraft.launcher.brand=Neon-Client-Launcher',
    '-Dminecraft.launcher.version=1.1.0',
    '-cp',
    classpath.join(cpSep),
    mainClass,
    '--username',
    safeUser,
    '--version',
    fabricInfo.profileId,
    '--gameDir',
    effectiveGameDir,
    '--assetsDir',
    assetsDir,
    '--assetIndex',
    assetIndexId,
    '--uuid',
    launchUuid,
    '--accessToken',
    launchToken,
    '--userType',
    launchUserType,
    '--versionType',
    'Neon-Client',
    ...(quickPlayServer ? ['--quickPlayMultiplayer', String(quickPlayServer)] : []),
  ];

  log(`Spawning Minecraft ${targetMcVersion} (Fabric ${fabricInfo.loaderVersion}) as ${safeUser} [${credentials?.type || 'offline'}] in ${effectiveGameDir}...`);
  if (onProgress) onProgress({ stage: 'running', label: 'Minecraft is running!', percent: 100 });

  const child = spawn(resolvedJava, args, {
    cwd: effectiveGameDir,
    stdio: ['ignore', 'pipe', 'pipe'],
  });

  child.stdout.on('data', (buf) => {
    for (const line of buf.toString('utf8').split(/\r?\n/)) {
      if (line.trim()) log(line);
    }
  });

  child.stderr.on('data', (buf) => {
    for (const line of buf.toString('utf8').split(/\r?\n/)) {
      if (line.trim()) log(`[STDERR] ${line}`);
    }
  });

  child.on('exit', (code) => {
    log(`Minecraft exited with code ${code}`);
    if (onExit) onExit(code);
  });

  return child;
}

module.exports = {
  getMinecraftOsName,
  ruleMatches,
  mavenCoordinateToPath,
  ensureFabricProfile,
  openOfficialMinecraftLauncher,
  directLaunchMinecraft,
};
