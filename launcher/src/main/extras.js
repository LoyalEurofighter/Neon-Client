const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');

const HOST_RE = /^(?=.{1,253}$)([a-z0-9]([a-z0-9-]*[a-z0-9])?)(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)*$/i;
const IMAGE_RE = /\.(png|jpe?g)$/i;

/** Validates & normalizes a user-entered server. Throws on bad input. */
function normalizeServer(input = {}) {
  let address = String(input.address || '').trim().toLowerCase();
  if (!address || /[\s"'`;|&<>]/.test(address)) throw new Error('Enter a valid server address.');
  let host = address;
  let port = 25565;
  const m = address.match(/^(.+):(\d{1,5})$/);
  if (m) {
    host = m[1];
    port = Number(m[2]);
  }
  if (!HOST_RE.test(host)) throw new Error('Invalid server hostname.');
  if (port < 1 || port > 65535) throw new Error('Port must be 1-65535.');
  const name = String(input.name || '').trim().slice(0, 40) || host;
  const neonProfile = String(input.neonProfile || '')
    .trim()
    .replace(/[^a-zA-Z0-9._-]/g, '')
    .slice(0, 32);
  return {
    id: input.id || crypto.randomBytes(5).toString('hex'),
    name,
    address: port === 25565 ? host : `${host}:${port}`,
    neonProfile,
  };
}

function isLocalhostAddress(address) {
  const raw = String(address || '').trim().toLowerCase();
  if (!raw) return false;
  let host = raw;
  if (raw.startsWith('[')) {
    const endIdx = raw.indexOf(']');
    host = endIdx > 0 ? raw.slice(1, endIdx) : raw;
  } else {
    const colonCount = (raw.match(/:/g) || []).length;
    if (colonCount === 1) {
      host = raw.split(':')[0];
    }
  }
  return host === 'localhost' || host === '127.0.0.1' || host === '::1' || host === '0.0.0.0';
}

function addServer(list, input) {
  const server = normalizeServer(input);
  const arr = Array.isArray(list) ? list : [];
  if (arr.some((s) => s.address === server.address)) throw new Error('Server already saved.');
  if (arr.length >= 30) throw new Error('Server limit reached (30).');
  return [...arr, server];
}

function removeServer(list, id) {
  return (Array.isArray(list) ? list : []).filter((s) => s.id !== id);
}

/** Minecraft 1.20+ quick play args. */
function buildQuickPlayArgs(address) {
  if (!address) return [];
  return ['--quickPlayMultiplayer', address];
}

function normalizeTagList(tags) {
  const rawList = Array.isArray(tags)
    ? tags
    : String(tags || '').split(/[,;\n]+/);
  const seen = new Set();
  const out = [];
  for (const item of rawList) {
    const clean = String(item || '')
      .trim()
      .toLowerCase()
      .replace(/[^a-z0-9_ -]/g, '')
      .slice(0, 24);
    if (!clean || seen.has(clean)) continue;
    seen.add(clean);
    out.push(clean);
    if (out.length >= 12) break;
  }
  return out;
}

function setScreenshotTags(tagMap = {}, filePath, tags) {
  const next = { ...(tagMap && typeof tagMap === 'object' ? tagMap : {}) };
  const key = path.basename(String(filePath || '').trim());
  if (!key) return next;
  const clean = normalizeTagList(tags);
  if (clean.length === 0) {
    delete next[key];
    delete next[String(filePath)];
  } else {
    next[key] = clean;
  }
  return next;
}

function getShotTags(shot, tagMap = {}) {
  if (!shot || !tagMap || typeof tagMap !== 'object') return [];
  return normalizeTagList(tagMap[path.basename(shot.path || '')] || tagMap[shot.path] || []);
}

function filterScreenshots(shots = [], tagMap = {}, { query = '', tag = '' } = {}) {
  const q = String(query || '').trim().toLowerCase();
  const wantTag = String(tag || '').trim().toLowerCase();
  return (Array.isArray(shots) ? shots : [])
    .map((shot) => ({
      ...shot,
      tags: getShotTags(shot, tagMap),
    }))
    .filter((shot) => {
      if (wantTag && !shot.tags.includes(wantTag)) return false;
      if (!q) return true;
      const haystack = `${shot.name || ''} ${shot.packName || ''} ${shot.tags.join(' ')}`.toLowerCase();
      return haystack.includes(q);
    });
}

/** Lists screenshots across a set of {packId, packName, gameDir}, newest first. */
function listScreenshots(sources, limit = 300) {
  const out = [];
  for (const src of sources) {
    const dir = path.join(src.gameDir, 'screenshots');
    let names = [];
    try {
      names = fs.readdirSync(dir);
    } catch {
      continue;
    }
    for (const name of names) {
      if (!IMAGE_RE.test(name)) continue;
      const full = path.join(dir, name);
      try {
        const st = fs.statSync(full);
        out.push({ path: full, name, packId: src.packId, packName: src.packName, mtime: st.mtimeMs, size: st.size });
      } catch { /* skip */ }
    }
  }
  out.sort((a, b) => b.mtime - a.mtime);
  return out.slice(0, limit);
}

/** Only allow operating on files inside a known screenshots dir. */
function isAllowedScreenshotPath(file, sources) {
  const resolved = path.resolve(String(file || ''));
  if (!IMAGE_RE.test(resolved)) return false;
  return sources.some((s) => path.dirname(resolved) === path.resolve(s.gameDir, 'screenshots'));
}

module.exports = {
  normalizeServer,
  isLocalhostAddress,
  addServer,
  removeServer,
  buildQuickPlayArgs,
  normalizeTagList,
  setScreenshotTags,
  filterScreenshots,
  listScreenshots,
  isAllowedScreenshotPath,
};
