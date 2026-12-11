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
  return {
    id: input.id || crypto.randomBytes(5).toString('hex'),
    name,
    address: port === 25565 ? host : `${host}:${port}`,
  };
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
  addServer,
  removeServer,
  buildQuickPlayArgs,
  listScreenshots,
  isAllowedScreenshotPath,
};
