const fs = require('node:fs');
const path = require('node:path');
const { spawn } = require('node:child_process');
const { fetchJson, downloadFile, probeJavaMajorVersion } = require('./utils');

/**
 * Curated catalog of high-performance Java 21+ runtimes downloadable directly inside Neon Launcher.
 */
const JAVA_CATALOG = [
  {
    id: 'graalvm-21',
    name: 'Oracle GraalVM 21',
    vendor: 'Oracle',
    major: 21,
    badge: 'PEAK FPS',
    badgeTone: 'emerald',
    description: 'Oracle Graal JIT compiler delivers top Minecraft frame rates and ultra-smooth 1% lows.',
    recommendedArgs: '-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 -XX:MaxGCPauseMillis=35 -XX:G1HeapRegionSize=32M',
  },
  {
    id: 'graalvm-25',
    name: 'Oracle GraalVM 25',
    vendor: 'Oracle',
    major: 25,
    badge: 'ZGC ULTRA',
    badgeTone: 'crimson',
    description: 'Latest GraalVM 25 LTS with Generational ZGC for near-zero GC stutter spikes.',
    recommendedArgs: '-XX:+UseZGC -XX:+AlwaysPreTouch',
  },
  {
    id: 'zulu-21',
    name: 'Azul Zulu 21',
    vendor: 'Azul',
    major: 21,
    badge: 'LOW LATENCY',
    badgeTone: 'emerald',
    description: 'Production-tuned OpenJDK 21 widely favored for consistent frame pacing in modded MC.',
    recommendedArgs: '-XX:+UseZGC -XX:+ZGenerational -XX:+AlwaysPreTouch',
  },
  {
    id: 'temurin-21',
    name: 'Eclipse Temurin 21',
    vendor: 'Adoptium',
    major: 21,
    badge: 'STANDARD',
    badgeTone: 'neutral',
    description: 'Official Adoptium OpenJDK 21 reference build with rock-solid Fabric mod compatibility.',
    recommendedArgs: '-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions -XX:MaxGCPauseMillis=40',
  },
  {
    id: 'corretto-21',
    name: 'Amazon Corretto 21',
    vendor: 'AWS',
    major: 21,
    badge: 'TUNED GC',
    badgeTone: 'neutral',
    description: 'AWS-optimized OpenJDK 21 with strong G1GC and Shenandoah garbage collection.',
    recommendedArgs: '-XX:+UseShenandoahGC -XX:+AlwaysPreTouch',
  },
  {
    id: 'liberica-21',
    name: 'BellSoft Liberica 21',
    vendor: 'BellSoft',
    major: 21,
    badge: 'FAST BOOT',
    badgeTone: 'neutral',
    description: 'Lightweight OpenJDK 21 build with fast JVM startup and low baseline overhead.',
    recommendedArgs: '-XX:+UseG1GC -XX:+AlwaysPreTouch',
  },
  {
    id: 'temurin-17',
    name: 'Eclipse Temurin 17',
    vendor: 'Adoptium',
    major: 17,
    badge: 'MC 1.17–1.20.4',
    badgeTone: 'neutral',
    description: 'Adoptium OpenJDK 17 LTS for Minecraft 1.17 through 1.20.4 instances.',
    recommendedArgs: '-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions -XX:MaxGCPauseMillis=40',
  },
  {
    id: 'zulu-17',
    name: 'Azul Zulu 17',
    vendor: 'Azul',
    major: 17,
    badge: 'LEGACY 17',
    badgeTone: 'neutral',
    description: 'Low-latency Azul OpenJDK 17 build for older Fabric/Forge modpacks.',
    recommendedArgs: '-XX:+UseG1GC -XX:+AlwaysPreTouch',
  },
  {
    id: 'temurin-8',
    name: 'Eclipse Temurin 8',
    vendor: 'Adoptium',
    major: 8,
    badge: 'MC ≤ 1.16.5',
    badgeTone: 'neutral',
    description: 'Adoptium OpenJDK 8 LTS for classic Minecraft 1.8.9 – 1.16.5 packs.',
    recommendedArgs: '-XX:+UseG1GC',
  },
];

const JVM_PRESETS = [
  {
    id: 'graal-fps',
    label: 'GraalVM Peak FPS (G1GC)',
    args: '-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 -XX:MaxGCPauseMillis=35 -XX:G1HeapRegionSize=32M -XX:+AlwaysPreTouch',
  },
  {
    id: 'gen-zgc',
    label: 'Zero-Stutter Generational ZGC',
    args: '-XX:+UseZGC -XX:+ZGenerational -XX:+AlwaysPreTouch',
  },
  {
    id: 'zgc-25',
    label: 'Java 25 Default ZGC',
    args: '-XX:+UseZGC -XX:+AlwaysPreTouch',
  },
  {
    id: 'shenandoah',
    label: 'Low-Pause Shenandoah GC',
    args: '-XX:+UseShenandoahGC -XX:+AlwaysPreTouch',
  },
];

/**
 * Resolves the official direct download URL + archive format for a runtime on the current OS.
 */
async function resolveRuntimeDownload(runtimeId, platform = process.platform) {
  const isWin = platform === 'win32';
  const ext = isWin ? 'zip' : 'tar.gz';

  switch (runtimeId) {
    case 'graalvm-21':
      return {
        url: isWin
          ? 'https://download.oracle.com/graalvm/21/latest/graalvm-jdk-21_windows-x64_bin.zip'
          : 'https://download.oracle.com/graalvm/21/latest/graalvm-jdk-21_linux-x64_bin.tar.gz',
        ext,
        version: '21 (latest)',
      };

    case 'graalvm-25':
      return {
        url: isWin
          ? 'https://download.oracle.com/graalvm/25/latest/graalvm-jdk-25_windows-x64_bin.zip'
          : 'https://download.oracle.com/graalvm/25/latest/graalvm-jdk-25_linux-x64_bin.tar.gz',
        ext,
        version: '25 (latest)',
      };

    case 'corretto-21':
      return {
        url: isWin
          ? 'https://corretto.aws/downloads/latest/amazon-corretto-21-x64-windows-jdk.zip'
          : 'https://corretto.aws/downloads/latest/amazon-corretto-21-x64-linux-jdk.tar.gz',
        ext,
        version: '21 (latest)',
      };

    case 'temurin-21':
    case 'temurin-17':
    case 'temurin-8': {
      const major = runtimeId.split('-')[1];
      const osKey = isWin ? 'windows' : 'linux';
      const data = await fetchJson(
        `https://api.adoptium.net/v3/assets/latest/${major}/hotspot?architecture=x64&image_type=jdk&os=${osKey}`
      );
      const first = Array.isArray(data) ? data[0] : null;
      const link = first?.binary?.package?.link;
      if (!link) throw new Error(`Adoptium API did not return a Temurin ${major} package.`);
      return {
        url: link,
        ext: link.endsWith('.zip') ? 'zip' : 'tar.gz',
        version: first.version?.semver || major,
      };
    }

    case 'zulu-21':
    case 'zulu-17': {
      const major = runtimeId.split('-')[1];
      const osKey = isWin ? 'windows' : 'linux';
      const data = await fetchJson(
        `https://api.azul.com/metadata/v1/zulu/packages/?java_version=${major}&os=${osKey}&arch=x64&archive_type=${ext}&java_package_type=jdk&javafx_bundled=false&crac_supported=false&latest=true`
      );
      const list = Array.isArray(data) ? data : [];
      const chosen = list.find((p) => !String(p.name || '').includes('musl')) || list[0];
      if (!chosen?.download_url) throw new Error(`Azul API did not return a Zulu ${major} package.`);
      return {
        url: chosen.download_url,
        ext,
        version: Array.isArray(chosen.java_version) ? chosen.java_version.join('.') : major,
      };
    }

    case 'liberica-21': {
      const osKey = isWin ? 'windows' : 'linux';
      const data = await fetchJson(
        `https://api.bell-sw.com/v1/liberica/releases?version-feature=21&os=${osKey}&arch=x86&bitness=64&bundle-type=jdk&package-type=${ext}&version-modifier=latest`
      );
      const first = Array.isArray(data) ? data[0] : null;
      if (!first?.downloadUrl) throw new Error('BellSoft API did not return a Liberica 21 package.');
      return {
        url: first.downloadUrl,
        ext,
        version: first.version || '21',
      };
    }

    default:
      throw new Error(`Unknown Java runtime id: ${runtimeId}`);
  }
}

function runCommand(cmd, args) {
  return new Promise((resolve, reject) => {
    const child = spawn(cmd, args, { stdio: ['ignore', 'pipe', 'pipe'], windowsHide: true });
    let stderr = '';
    child.stderr.on('data', (d) => {
      stderr += d.toString('utf8');
    });
    child.on('error', reject);
    child.on('exit', (code) => {
      if (code === 0) resolve();
      else reject(new Error(`${cmd} exited with code ${code}: ${stderr.slice(0, 220)}`));
    });
  });
}

async function extractArchive(archivePath, destDir, ext) {
  await fs.promises.mkdir(destDir, { recursive: true });
  if (ext === 'tar.gz') {
    await runCommand('tar', ['-xzf', archivePath, '-C', destDir]);
    return;
  }

  // ZIP extraction (Windows has native bsdtar on Win10/11; fallback to PowerShell Expand-Archive or Linux unzip)
  if (process.platform === 'win32') {
    try {
      await runCommand('tar', ['-xf', archivePath, '-C', destDir]);
    } catch {
      await runCommand('powershell.exe', [
        '-NoProfile',
        '-Command',
        `Expand-Archive -LiteralPath '${archivePath.replace(/'/g, "''")}' -DestinationPath '${destDir.replace(/'/g, "''")}' -Force`,
      ]);
    }
  } else {
    try {
      await runCommand('unzip', ['-qo', archivePath, '-d', destDir]);
    } catch {
      await runCommand('tar', ['-xf', archivePath, '-C', destDir]);
    }
  }
}

function findJavaBinaryInDir(rootDir, maxDepth = 4) {
  const exe = process.platform === 'win32' ? 'java.exe' : 'java';
  const walk = (dir, depth) => {
    if (depth > maxDepth) return null;
    const direct = path.join(dir, 'bin', exe);
    if (fs.existsSync(direct)) return direct;
    let entries;
    try {
      entries = fs.readdirSync(dir, { withFileTypes: true });
    } catch {
      return null;
    }
    for (const entry of entries) {
      if (entry.isDirectory()) {
        const hit = walk(path.join(dir, entry.name), depth + 1);
        if (hit) return hit;
      }
    }
    return null;
  };
  return walk(rootDir, 0);
}

class JavaManager {
  constructor(userDataDir) {
    this.runtimesDir = path.join(userDataDir, 'runtimes');
    this.filePath = path.join(userDataDir, 'neon-runtimes.json');
    this.installed = {};
    this.load();
  }

  load() {
    try {
      if (fs.existsSync(this.filePath)) {
        const parsed = JSON.parse(fs.readFileSync(this.filePath, 'utf8'));
        if (parsed && typeof parsed === 'object') {
          this.installed = parsed;
        }
      }
    } catch {
      this.installed = {};
    }
    // Verify recorded binaries still exist on disk
    for (const [id, info] of Object.entries(this.installed)) {
      if (!info?.javaPath || !fs.existsSync(info.javaPath)) {
        delete this.installed[id];
      }
    }
  }

  save() {
    fs.mkdirSync(path.dirname(this.filePath), { recursive: true });
    const tmp = `${this.filePath}.tmp`;
    fs.writeFileSync(tmp, JSON.stringify(this.installed, null, 2), 'utf8');
    fs.renameSync(tmp, this.filePath);
  }

  getCatalogWithState(activeJavaPath) {
    return JAVA_CATALOG.map((item) => {
      const inst = this.installed[item.id] || null;
      const isInstalled = Boolean(inst && inst.javaPath && fs.existsSync(inst.javaPath));
      const isActive = isInstalled && activeJavaPath && path.resolve(activeJavaPath) === path.resolve(inst.javaPath);
      return {
        ...item,
        installed: isInstalled,
        active: Boolean(isActive),
        javaPath: isInstalled ? inst.javaPath : null,
        installedVersion: isInstalled ? inst.version : null,
      };
    });
  }

  async installRuntime(runtimeId, onProgress, log) {
    const spec = JAVA_CATALOG.find((r) => r.id === runtimeId);
    if (!spec) throw new Error(`Unknown Java runtime: ${runtimeId}`);

    if (log) log(`Resolving latest ${spec.name} download URL...`);
    if (onProgress) onProgress({ stage: 'java', label: `Resolving ${spec.name}...`, percent: 5 });

    const dl = await resolveRuntimeDownload(runtimeId);
    const downloadsDir = path.join(this.runtimesDir, '_downloads');
    const archivePath = path.join(downloadsDir, `${runtimeId}.${dl.ext}`);
    const destDir = path.join(this.runtimesDir, runtimeId);

    if (log) log(`Downloading ${spec.name} (${dl.version})...`);
    await downloadFile(dl.url, archivePath, (p) => {
      if (onProgress) {
        onProgress({
          stage: 'java',
          label: `Downloading ${spec.name} (${Math.round((p.downloaded || 0) / (1024 * 1024))} MB)`,
          percent: Math.min(88, Math.round((p.percent || 0) * 0.85)),
        });
      }
    });

    if (log) log(`Extracting ${spec.name} to ${destDir}...`);
    if (onProgress) onProgress({ stage: 'java', label: `Extracting ${spec.name}...`, percent: 92 });

    fs.rmSync(destDir, { recursive: true, force: true });
    await extractArchive(archivePath, destDir, dl.ext);
    await fs.promises.unlink(archivePath).catch(() => {});

    const javaBin = findJavaBinaryInDir(destDir);
    if (!javaBin) {
      throw new Error(`Extracted ${spec.name} but could not locate bin/java executable.`);
    }

    if (process.platform !== 'win32') {
      await fs.promises.chmod(javaBin, 0o755).catch(() => {});
    }

    const major = await probeJavaMajorVersion(javaBin);
    this.installed[runtimeId] = {
      id: runtimeId,
      name: spec.name,
      version: dl.version,
      major: major || spec.major,
      javaPath: javaBin,
      dir: destDir,
      installedAt: new Date().toISOString(),
    };
    this.save();

    if (onProgress) onProgress({ stage: 'idle', label: `${spec.name} ready!`, percent: 100 });
    if (log) log(`Installed ${spec.name} (Java ${major || spec.major}) -> ${javaBin}`, 'success');
    return this.installed[runtimeId];
  }

  removeRuntime(runtimeId) {
    const info = this.installed[runtimeId];
    delete this.installed[runtimeId];
    this.save();
    const targetDir = info?.dir || path.join(this.runtimesDir, runtimeId);
    if (targetDir.startsWith(this.runtimesDir)) {
      fs.rmSync(targetDir, { recursive: true, force: true });
    }
    return true;
  }

  /**
   * Finds an already-installed managed runtime matching the required Java major for a Minecraft version.
   */
  findInstalledForMcVersion(mcVersion) {
    const targetMajor = recommendedJavaMajorForMc(mcVersion);
    const installedList = Object.values(this.installed).filter((r) => r?.javaPath && fs.existsSync(r.javaPath));
    const exact = installedList.find((r) => Number(r.major) === targetMajor);
    if (exact) return exact;
    if (targetMajor === 21) {
      return installedList.find((r) => Number(r.major) >= 21) || null;
    }
    return null;
  }
}

/**
 * Determines the required Java major version for a given Minecraft version string.
 * - <= 1.16.x -> Java 8
 * - 1.17.x – 1.20.4 -> Java 17
 * - 1.20.5+ -> Java 21
 */
function recommendedJavaMajorForMc(mcVersion = '1.21.11') {
  const m = String(mcVersion || '').match(/^(\d+)\.(\d+)(?:\.(\d+))?/);
  if (!m) return 21;
  const minor = Number(m[2]);
  const patch = Number(m[3] || 0);
  if (minor <= 16) return 8;
  if (minor <= 19 || (minor === 20 && patch <= 4)) return 17;
  return 21;
}

function pickRuntimeIdForMajor(major) {
  if (major <= 8) return 'temurin-8';
  if (major <= 17) return 'temurin-17';
  return 'temurin-21';
}

function resolveBestJavaForMcVersion(mcVersion, managedList = [], systemList = []) {
  const target = recommendedJavaMajorForMc(mcVersion);
  const validManaged = (managedList || []).filter((r) => r?.javaPath);
  const validSystem = (systemList || []).filter((r) => r?.path);

  const exactManaged = validManaged.find((r) => Number(r.major) === target);
  if (exactManaged) {
    return {
      path: exactManaged.javaPath,
      javaPath: exactManaged.javaPath,
      major: Number(exactManaged.major),
      name: exactManaged.name || `Managed Java ${exactManaged.major}`,
      source: 'managed',
    };
  }
  const exactSystem = validSystem.find((r) => Number(r.major) === target);
  if (exactSystem) {
    return {
      path: exactSystem.path,
      javaPath: exactSystem.path,
      major: Number(exactSystem.major),
      name: `System Java ${exactSystem.major}`,
      source: 'system',
    };
  }
  if (target === 21) {
    const highManaged = validManaged
      .filter((r) => Number(r.major) >= 21)
      .sort((a, b) => Number(b.major) - Number(a.major))[0];
    if (highManaged) {
      return {
        path: highManaged.javaPath,
        javaPath: highManaged.javaPath,
        major: Number(highManaged.major),
        name: highManaged.name || `Managed Java ${highManaged.major}`,
        source: 'managed',
      };
    }
    const highSystem = validSystem
      .filter((r) => Number(r.major) >= 21)
      .sort((a, b) => Number(b.major) - Number(a.major))[0];
    if (highSystem) {
      return {
        path: highSystem.path,
        javaPath: highSystem.path,
        major: Number(highSystem.major),
        name: `System Java ${highSystem.major}`,
        source: 'system',
      };
    }
  }
  return null;
}

function getRamAwareJvmPreset(totalRamGb = 8, allocatedRamGb = null, javaMajor = 21) {
  const total = Math.max(4, Number(totalRamGb) || 8);
  const recommendedRamGb = total <= 8 ? 4 : (total <= 16 ? 6 : 8);
  const ram = Math.max(2, Number(allocatedRamGb) || recommendedRamGb);
  const jMajor = Number(javaMajor) || 21;

  const finalize = (presetId, label, gcLabel, args, rationale) => ({
    totalRamGb: total,
    recommendedRamGb,
    allocatedRamGb: ram,
    presetId,
    label,
    presetName: label,
    gcLabel,
    args,
    jvmArgs: args,
    rationale,
  });

  if (ram <= 4) {
    return finalize(
      'low-ram-g1',
      'Compact G1GC (<=4 GB)',
      'G1GC',
      '-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions -XX:MaxGCPauseMillis=50 -XX:G1HeapRegionSize=8M',
      `${ram} GB allocated: compact G1GC keeps pause overhead low on modest RAM.`
    );
  }
  if (ram <= 7) {
    return finalize(
      'balanced-g1',
      'Balanced G1GC (5-7 GB)',
      'G1GC',
      '-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 -XX:MaxGCPauseMillis=35 -XX:G1HeapRegionSize=16M -XX:+AlwaysPreTouch',
      `${ram} GB allocated: balanced G1GC with 16M regions and AlwaysPreTouch for steady 1% lows.`
    );
  }
  if (jMajor >= 25) {
    return finalize(
      'high-ram-zgc25',
      'Java 25 ZGC (8+ GB)',
      'ZGC',
      '-XX:+UseZGC -XX:+AlwaysPreTouch',
      `${ram} GB on Java ${jMajor}: ZGC eliminates long GC pauses.`
    );
  }
  if (jMajor >= 21) {
    return finalize(
      'high-ram-genzgc',
      'Generational ZGC (8+ GB)',
      'Generational ZGC',
      '-XX:+UseZGC -XX:+ZGenerational -XX:+AlwaysPreTouch',
      `${ram} GB on Java ${jMajor}: Generational ZGC delivers near-zero stutter spikes.`
    );
  }
  return finalize(
    'high-ram-g1',
    'High-Memory G1GC (8+ GB)',
    'G1GC',
    '-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 -XX:MaxGCPauseMillis=35 -XX:G1HeapRegionSize=32M -XX:+AlwaysPreTouch',
    `${ram} GB on Java ${jMajor}: tuned 32M region G1GC.`
  );
}

module.exports = {
  JAVA_CATALOG,
  JVM_PRESETS,
  resolveRuntimeDownload,
  findJavaBinaryInDir,
  recommendedJavaMajorForMc,
  pickRuntimeIdForMajor,
  resolveBestJavaForMcVersion,
  getRamAwareJvmPreset,
  JavaManager,
};
