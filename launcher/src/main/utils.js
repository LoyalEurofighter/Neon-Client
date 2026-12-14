const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const http = require('node:http');
const https = require('node:https');
const { execFile } = require('node:child_process');

const USER_AGENT = 'Neon-Client-Launcher/1.0.0 (+https://github.com/LoyalEurofighter/Neon-Client)';

/**
 * Parses a version tag like "v0.11.0", "launcher-v1.0.2", or "1.0.0-beta.1"
 * into comparable numeric segments.
 */
function parseVersion(raw) {
  if (!raw || typeof raw !== 'string') return [0, 0, 0];
  const cleaned = raw
    .trim()
    .replace(/^launcher-/i, '')
    .replace(/^v/i, '')
    .split('-')[0];
  const parts = cleaned.split('.').map((n) => {
    const parsed = Number.parseInt(n, 10);
    return Number.isNaN(parsed) ? 0 : parsed;
  });
  while (parts.length < 3) parts.push(0);
  return parts;
}

/**
 * Returns >0 if a > b, <0 if a < b, 0 if equal.
 */
function compareVersions(a, b) {
  const va = parseVersion(a);
  const vb = parseVersion(b);
  const len = Math.max(va.length, vb.length);
  for (let i = 0; i < len; i++) {
    const diff = (va[i] || 0) - (vb[i] || 0);
    if (diff !== 0) return diff;
  }
  return 0;
}

function requestWithRedirects(urlStr, options = {}, maxRedirects = 8) {
  return new Promise((resolve, reject) => {
    const urlObj = new URL(urlStr);
    const client = urlObj.protocol === 'http:' ? http : https;
    const req = client.get(
      urlObj,
      {
        headers: {
          'User-Agent': USER_AGENT,
          Accept: 'application/json, */*',
          ...(options.headers || {}),
        },
        timeout: options.timeoutMs || 20000,
      },
      (res) => {
        if (
          res.statusCode >= 300 &&
          res.statusCode < 400 &&
          res.headers.location &&
          maxRedirects > 0
        ) {
          res.resume();
          const nextUrl = new URL(res.headers.location, urlObj).toString();
          requestWithRedirects(nextUrl, options, maxRedirects - 1).then(resolve, reject);
          return;
        }
        resolve(res);
      }
    );
    req.on('timeout', () => {
      req.destroy(new Error(`Request timed out: ${urlStr}`));
    });
    req.on('error', reject);
  });
}

async function fetchJson(urlStr, headers = {}) {
  const res = await requestWithRedirects(urlStr, { headers });
  const chunks = [];
  for await (const chunk of res) {
    chunks.push(chunk);
  }
  const body = Buffer.concat(chunks).toString('utf8');
  if (res.statusCode < 200 || res.statusCode >= 300) {
    throw new Error(`HTTP ${res.statusCode} from ${urlStr}: ${body.slice(0, 180)}`);
  }
  return JSON.parse(body);
}

function requestRaw(urlStr, options = {}) {
  return new Promise((resolve, reject) => {
    const urlObj = new URL(urlStr);
    const client = urlObj.protocol === 'http:' ? http : https;
    const req = client.request(
      urlObj,
      {
        method: options.method || 'GET',
        headers: {
          'User-Agent': USER_AGENT,
          ...(options.headers || {}),
        },
        timeout: options.timeoutMs || 25000,
      },
      async (res) => {
        try {
          const chunks = [];
          for await (const chunk of res) {
            chunks.push(chunk);
          }
          resolve({
            statusCode: res.statusCode || 0,
            headers: res.headers,
            buffer: Buffer.concat(chunks),
          });
        } catch (err) {
          reject(err);
        }
      }
    );
    req.on('timeout', () => req.destroy(new Error(`Request timed out: ${urlStr}`)));
    req.on('error', reject);
    if (options.body) {
      req.write(options.body);
    }
    req.end();
  });
}

async function postJson(urlStr, payload, headers = {}) {
  const body = Buffer.from(JSON.stringify(payload), 'utf8');
  const res = await requestRaw(urlStr, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'application/json',
      'Content-Length': String(body.length),
      ...headers,
    },
    body,
  });
  const text = res.buffer.toString('utf8');
  let json = null;
  try {
    json = text ? JSON.parse(text) : null;
  } catch {
    // non-json error body
  }
  return { statusCode: res.statusCode, json, text };
}

async function postForm(urlStr, params, headers = {}) {
  const body = Buffer.from(new URLSearchParams(params).toString(), 'utf8');
  const res = await requestRaw(urlStr, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/x-www-form-urlencoded',
      Accept: 'application/json',
      'Content-Length': String(body.length),
      ...headers,
    },
    body,
  });
  const text = res.buffer.toString('utf8');
  let json = null;
  try {
    json = text ? JSON.parse(text) : null;
  } catch {
    // non-json error body
  }
  return { statusCode: res.statusCode, json, text };
}

async function fetchBuffer(urlStr, headers = {}) {
  const res = await requestWithRedirects(urlStr, { headers });
  const chunks = [];
  for await (const chunk of res) {
    chunks.push(chunk);
  }
  const buffer = Buffer.concat(chunks);
  if (res.statusCode < 200 || res.statusCode >= 300) {
    throw new Error(`HTTP ${res.statusCode} fetching ${urlStr}`);
  }
  return buffer;
}

async function downloadFile(urlStr, destPath, onProgress) {
  await fs.promises.mkdir(path.dirname(destPath), { recursive: true });
  const tmpPath = `${destPath}.tmp-${Date.now()}`;
  const res = await requestWithRedirects(urlStr, {
    headers: { Accept: 'application/octet-stream, */*' },
    timeoutMs: 60000,
  });
  if (res.statusCode < 200 || res.statusCode >= 300) {
    res.resume();
    throw new Error(`Download failed (HTTP ${res.statusCode}): ${urlStr}`);
  }

  const totalBytes = Number.parseInt(res.headers['content-length'] || '0', 10) || 0;
  let downloaded = 0;
  const startedAt = Date.now();
  let lastEmit = 0;

  const fileStream = fs.createWriteStream(tmpPath);

  try {
    await new Promise((resolve, reject) => {
      res.on('data', (chunk) => {
        downloaded += chunk.length;
        const now = Date.now();
        if (onProgress && (now - lastEmit >= 60 || downloaded === totalBytes)) {
          lastEmit = now;
          const elapsedSec = Math.max(0.05, (now - startedAt) / 1000);
          onProgress({
            downloaded,
            total: totalBytes,
            percent: totalBytes > 0 ? Math.min(100, Math.round((downloaded / totalBytes) * 100)) : 0,
            speedBps: Math.round(downloaded / elapsedSec),
          });
        }
      });
      res.on('error', reject);
      fileStream.on('error', reject);
      fileStream.on('finish', resolve);
      res.pipe(fileStream);
    });

    await fs.promises.rename(tmpPath, destPath);
    if (onProgress) {
      onProgress({ downloaded, total: totalBytes || downloaded, percent: 100, speedBps: 0 });
    }
    return destPath;
  } catch (err) {
    try {
      await fs.promises.unlink(tmpPath);
    } catch {
      // ignore cleanup failure
    }
    throw err;
  }
}

/**
 * Returns default Minecraft directory for the current OS.
 */
function getDefaultMinecraftDir(platform = process.platform, env = process.env, homeDir = os.homedir()) {
  if (platform === 'win32') {
    const appData = env.APPDATA || path.join(homeDir, 'AppData', 'Roaming');
    return path.join(appData, '.minecraft');
  }
  if (platform === 'darwin') {
    return path.join(homeDir, 'Library', 'Application Support', 'minecraft');
  }
  return path.join(homeDir, '.minecraft');
}

/**
 * Discovers existing Minecraft / Prism / Modrinth installations on Windows and Linux.
 */
function detectMinecraftInstalls(platform = process.platform, env = process.env, homeDir = os.homedir()) {
  const found = [];
  const seen = new Set();

  const addIfExists = (label, dirPath, kind) => {
    if (!dirPath) return;
    const normalized = path.resolve(dirPath);
    if (seen.has(normalized)) return;
    if (fs.existsSync(normalized)) {
      seen.add(normalized);
      found.push({ label, path: normalized, kind });
    }
  };

  const defaultMc = getDefaultMinecraftDir(platform, env, homeDir);
  // Always include default .minecraft first even if not created yet
  seen.add(path.resolve(defaultMc));
  found.push({
    label: 'Official Minecraft (.minecraft)',
    path: path.resolve(defaultMc),
    kind: 'official',
    exists: fs.existsSync(defaultMc),
  });

  if (platform === 'linux') {
    addIfExists(
      'Official Minecraft (Flatpak)',
      path.join(homeDir, '.var', 'app', 'com.mojang.Minecraft', '.minecraft'),
      'official'
    );
    scanSubInstances(
      path.join(homeDir, '.local', 'share', 'PrismLauncher', 'instances'),
      'Prism',
      'prism',
      addIfExists
    );
    scanSubInstances(
      path.join(homeDir, '.var', 'app', 'org.prismlauncher.PrismLauncher', 'data', 'PrismLauncher', 'instances'),
      'Prism Flatpak',
      'prism',
      addIfExists
    );
    scanSubInstances(
      path.join(homeDir, '.config', 'ModrinthApp', 'profiles'),
      'Modrinth',
      'modrinth',
      addIfExists
    );
  } else if (platform === 'win32') {
    const appData = env.APPDATA || path.join(homeDir, 'AppData', 'Roaming');
    scanSubInstances(path.join(appData, 'PrismLauncher', 'instances'), 'Prism', 'prism', addIfExists);
    scanSubInstances(path.join(appData, 'ModrinthApp', 'profiles'), 'Modrinth', 'modrinth', addIfExists);
    scanSubInstances(path.join(appData, 'MultiMC', 'instances'), 'MultiMC', 'multimc', addIfExists);
  }

  return found;
}

function scanSubInstances(rootDir, prefix, kind, addIfExists) {
  try {
    if (!fs.existsSync(rootDir)) return;
    const entries = fs.readdirSync(rootDir, { withFileTypes: true });
    for (const entry of entries) {
      if (!entry.isDirectory()) continue;
      const mcSub = path.join(rootDir, entry.name, '.minecraft');
      const directSub = path.join(rootDir, entry.name);
      if (fs.existsSync(mcSub)) {
        addIfExists(`${prefix}: ${entry.name}`, mcSub, kind);
      } else if (fs.existsSync(path.join(directSub, 'mods'))) {
        addIfExists(`${prefix}: ${entry.name}`, directSub, kind);
      }
    }
  } catch {
    // ignore unreadable directory
  }
}

function probeJavaMajorVersion(javaPath) {
  return new Promise((resolve) => {
    execFile(javaPath, ['-version'], { timeout: 4000 }, (err, stdout, stderr) => {
      if (err) {
        resolve(0);
        return;
      }
      const combined = `${stdout || ''}\n${stderr || ''}`;
      const match = combined.match(/version\s+"(\d+)(?:\.(\d+))?/i);
      if (!match) {
        resolve(0);
        return;
      }
      const major = Number.parseInt(match[1], 10);
      resolve(Number.isNaN(major) ? 0 : major);
    });
  });
}

async function detectAllSystemJavas() {
  const isWin = process.platform === 'win32';
  const exe = isWin ? 'java.exe' : 'java';
  const candidates = [];

  if (process.env.JAVA_HOME) {
    candidates.push(path.join(process.env.JAVA_HOME, 'bin', exe));
  }
  candidates.push(exe);

  if (isWin) {
    const roots = [
      'C:\\Program Files\\Eclipse Adoptium',
      'C:\\Program Files\\Java',
      'C:\\Program Files\\Microsoft',
      'C:\\Program Files\\Zulu',
      path.join(process.env.LOCALAPPDATA || '', 'Packages', 'Microsoft.4297127D64EC6_8wekyb3d8bbwe', 'LocalCache', 'Local', 'runtime'),
      'C:\\Program Files (x86)\\Minecraft Launcher\\runtime',
    ];
    for (const root of roots) {
      try {
        if (!root || !fs.existsSync(root)) continue;
        for (const sub of fs.readdirSync(root)) {
          candidates.push(path.join(root, sub, 'bin', exe));
          candidates.push(path.join(root, sub, 'windows-x64', sub, 'bin', exe));
        }
      } catch {
        // ignore
      }
    }
  } else {
    const jvmDirs = ['/usr/lib/jvm', '/usr/local/lib/jvm', path.join(os.homedir(), '.sdkman', 'candidates', 'java')];
    for (const root of jvmDirs) {
      try {
        if (!fs.existsSync(root)) continue;
        for (const sub of fs.readdirSync(root)) {
          candidates.push(path.join(root, sub, 'bin', exe));
        }
      } catch {
        // ignore
      }
    }
  }

  const unique = [...new Set(candidates)];
  const found = [];
  const seenResolved = new Set();

  for (const candidate of unique) {
    if (candidate !== exe && !fs.existsSync(candidate)) continue;
    let resolved = candidate;
    try {
      resolved = candidate === exe ? candidate : fs.realpathSync(candidate);
    } catch { /* keep candidate */ }
    if (seenResolved.has(resolved)) continue;
    const major = await probeJavaMajorVersion(candidate);
    if (major > 0) {
      seenResolved.add(resolved);
      found.push({ path: candidate, major });
    }
  }

  found.sort((a, b) => b.major - a.major);
  return found;
}

async function detectJava21() {
  const all = await detectAllSystemJavas();
  return all.find((j) => j.major >= 21) || null;
}

module.exports = {
  USER_AGENT,
  parseVersion,
  compareVersions,
  fetchJson,
  requestRaw,
  postJson,
  postForm,
  fetchBuffer,
  downloadFile,
  getDefaultMinecraftDir,
  detectMinecraftInstalls,
  detectAllSystemJavas,
  detectJava21,
  probeJavaMajorVersion,
};
