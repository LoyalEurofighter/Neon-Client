const fs = require('node:fs');
const path = require('node:path');
const { fetchJson, downloadFile } = require('./utils');

const MODRINTH_API = 'https://api.modrinth.com/v2';
const CURSEFORGE_API = 'https://api.curseforge.com/v1';
const CF_MINECRAFT_GAME_ID = 432;
const CF_FABRIC_LOADER_TYPE = 4;

const CF_CLASS_IDS = {
  mod: 6,
  resourcepack: 12,
  shader: 6552,
  modpack: 4471,
};

function getTargetSubdir(contentType) {
  if (contentType === 'shader') return 'shaderpacks';
  if (contentType === 'resourcepack') return 'resourcepacks';
  return 'mods';
}

function buildModrinthFacets(type, mcVersion, strictVersion = true) {
  const facets = [[`project_type:${type}`]];
  if (type === 'mod' || type === 'modpack') {
    facets.push(['categories:fabric']);
  }
  if (strictVersion && mcVersion && (type === 'mod' || type === 'modpack')) {
    facets.push([`versions:${mcVersion}`]);
  }
  return JSON.stringify(facets);
}

/**
 * Searches Modrinth for mods, shaders, resource packs, or modpacks.
 */
async function searchModrinth({ query = '', type = 'mod', mcVersion = '1.21.11', limit = 20, strictVersion = true }) {
  const facets = buildModrinthFacets(type, mcVersion, strictVersion);
  const params = new URLSearchParams({
    query: String(query || '').trim(),
    facets,
    limit: String(limit),
    index: query && query.trim() ? 'relevance' : 'downloads',
  });

  const data = await fetchJson(`${MODRINTH_API}/search?${params.toString()}`);
  const hits = Array.isArray(data.hits) ? data.hits : [];

  // If strict 1.21.11 modpack search had 0 hits, retry across all Fabric versions so users can still browse
  if (hits.length === 0 && strictVersion && type === 'modpack') {
    return searchModrinth({ query, type, mcVersion, limit, strictVersion: false });
  }

  return hits.map((h) => ({
    source: 'modrinth',
    id: h.project_id || h.slug,
    slug: h.slug,
    title: h.title,
    description: h.description || '',
    author: h.author || 'Unknown',
    downloads: h.downloads || 0,
    iconUrl: h.icon_url || null,
    type,
    versions: h.versions || [],
    categories: h.categories || [],
    pageUrl: `https://modrinth.com/${type}/${h.slug}`,
  }));
}

/**
 * Picks the best compatible Modrinth version + primary file for a given project & MC version.
 */
async function resolveModrinthFile(projectId, { type = 'mod', mcVersion = '1.21.11' }) {
  const params = new URLSearchParams();
  if (type === 'mod' || type === 'modpack') {
    params.set('loaders', JSON.stringify(['fabric']));
  }
  if (mcVersion && type === 'mod') {
    params.set('game_versions', JSON.stringify([mcVersion]));
  }

  let versions = await fetchJson(
    `${MODRINTH_API}/project/${encodeURIComponent(projectId)}/version?${params.toString()}`
  );

  // Relax game_version filter for shaders / resourcepacks / modpacks if exact version wasn't tagged
  if ((!Array.isArray(versions) || versions.length === 0) && type !== 'mod') {
    const fallbackParams = new URLSearchParams();
    if (type === 'modpack') fallbackParams.set('loaders', JSON.stringify(['fabric']));
    versions = await fetchJson(
      `${MODRINTH_API}/project/${encodeURIComponent(projectId)}/version?${fallbackParams.toString()}`
    );
  }

  if (!Array.isArray(versions) || versions.length === 0) {
    throw new Error(`No compatible ${type} build found on Modrinth for MC ${mcVersion}.`);
  }

  const preferred =
    versions.find((v) => Array.isArray(v.game_versions) && v.game_versions.includes(mcVersion)) ||
    versions.find((v) => v.version_type === 'release') ||
    versions[0];

  const primary = (preferred.files || []).find((f) => f.primary) || preferred.files?.[0];
  if (!primary || !primary.url) {
    throw new Error(`Modrinth version ${preferred.version_number} has no downloadable file.`);
  }

  return {
    versionId: preferred.id,
    versionNumber: preferred.version_number,
    filename: primary.filename,
    url: primary.url,
    size: primary.size || 0,
    gameVersions: preferred.game_versions || [],
  };
}

/**
 * Searches CurseForge Core API v1 (requires a user-provided CurseForge API key).
 */
async function searchCurseForge({ apiKey, query = '', type = 'mod', mcVersion = '1.21.11', limit = 20 }) {
  if (!apiKey || !apiKey.trim()) {
    throw new Error('CURSEFORGE_KEY_REQUIRED');
  }
  const classId = CF_CLASS_IDS[type] || CF_CLASS_IDS.mod;
  const params = new URLSearchParams({
    gameId: String(CF_MINECRAFT_GAME_ID),
    classId: String(classId),
    pageSize: String(limit),
    sortField: query && query.trim() ? '1' : '2', // 1 = Featured/Relevance, 2 = Popularity
    sortOrder: 'desc',
  });
  if (query && query.trim()) params.set('searchFilter', query.trim());
  if (type === 'mod' || type === 'modpack') {
    params.set('modLoaderType', String(CF_FABRIC_LOADER_TYPE));
  }
  if (mcVersion && type === 'mod') {
    params.set('gameVersion', mcVersion);
  }

  const res = await fetchJson(`${CURSEFORGE_API}/mods/search?${params.toString()}`, {
    'x-api-key': apiKey.trim(),
  });
  const items = Array.isArray(res.data) ? res.data : [];

  return items.map((m) => ({
    source: 'curseforge',
    id: String(m.id),
    slug: m.slug || String(m.id),
    title: m.name,
    description: m.summary || '',
    author: m.authors?.[0]?.name || 'Unknown',
    downloads: m.downloadCount || 0,
    iconUrl: m.logo?.thumbnailUrl || m.logo?.url || null,
    type,
    categories: (m.categories || []).map((c) => c.name),
    pageUrl: m.links?.websiteUrl || `https://www.curseforge.com/minecraft/${type}s/${m.slug}`,
  }));
}

function buildCurseForgeFallbackCdnUrl(fileId, fileName) {
  const idStr = String(fileId);
  const part1 = idStr.slice(0, 4);
  const part2 = String(Number.parseInt(idStr.slice(4), 10) || 0);
  return `https://edge.forgecdn.net/files/${part1}/${part2}/${encodeURIComponent(fileName)}`;
}

async function resolveCurseForgeFile(apiKey, modId, { type = 'mod', mcVersion = '1.21.11', fileId = null }) {
  if (!apiKey || !apiKey.trim()) {
    throw new Error('CURSEFORGE_KEY_REQUIRED');
  }
  const headers = { 'x-api-key': apiKey.trim() };

  if (fileId) {
    const res = await fetchJson(`${CURSEFORGE_API}/mods/${modId}/files/${fileId}`, headers);
    const f = res.data;
    if (!f) throw new Error(`CurseForge file ${modId}/${fileId} not found.`);
    return {
      fileId: f.id,
      filename: f.fileName,
      url: f.downloadUrl || buildCurseForgeFallbackCdnUrl(f.id, f.fileName),
      size: f.fileLength || 0,
      versionNumber: f.displayName || f.fileName,
    };
  }

  const params = new URLSearchParams({ pageSize: '20' });
  if (type === 'mod' || type === 'modpack') {
    params.set('modLoaderType', String(CF_FABRIC_LOADER_TYPE));
  }
  if (mcVersion && type === 'mod') {
    params.set('gameVersion', mcVersion);
  }

  let res = await fetchJson(`${CURSEFORGE_API}/mods/${modId}/files?${params.toString()}`, headers);
  let files = Array.isArray(res.data) ? res.data : [];

  if (files.length === 0 && type !== 'mod') {
    res = await fetchJson(`${CURSEFORGE_API}/mods/${modId}/files?pageSize=20`, headers);
    files = Array.isArray(res.data) ? res.data : [];
  }
  if (files.length === 0) {
    throw new Error(`No compatible CurseForge files found for mod #${modId} (MC ${mcVersion}).`);
  }

  const chosen =
    files.find((f) => Array.isArray(f.gameVersions) && f.gameVersions.includes(mcVersion)) ||
    files[0];

  return {
    fileId: chosen.id,
    filename: chosen.fileName,
    url: chosen.downloadUrl || buildCurseForgeFallbackCdnUrl(chosen.id, chosen.fileName),
    size: chosen.fileLength || 0,
    versionNumber: chosen.displayName || chosen.fileName,
  };
}

/**
 * Ensures Iris Shaders (+ Sodium) are installed into <gameDir>/mods whenever a shaderpack is installed.
 */
async function ensureIrisForShaders(gameDir, mcVersion, onProgress, log) {
  const modsDir = path.join(gameDir, 'mods');
  await fs.promises.mkdir(modsDir, { recursive: true });
  const files = await fs.promises.readdir(modsDir);
  const hasIris = files.some((f) => f.toLowerCase().startsWith('iris-') && f.endsWith('.jar'));
  if (hasIris) return;

  try {
    if (log) log(`Auto-installing Iris Shaders for MC ${mcVersion} so shaders work immediately...`);
    const irisFile = await resolveModrinthFile('iris', { type: 'mod', mcVersion });
    await downloadFile(irisFile.url, path.join(modsDir, irisFile.filename), (p) => {
      if (onProgress) onProgress({ stage: 'shader-dep', label: `Installing Iris Shaders ${irisFile.versionNumber}`, ...p });
    });
    if (log) log(`Installed Iris Shaders -> ${irisFile.filename}`);
  } catch (err) {
    if (log) log(`Could not auto-install Iris Shaders: ${err.message}`, 'warn');
  }
}

/**
 * Installs a single mod, shader pack, or resource pack from Modrinth or CurseForge into a modpack directory.
 */
async function installContentItem({ source, apiKey, gameDir, item, type, mcVersion, onProgress, log }) {
  const subDir = getTargetSubdir(type);
  const destDir = path.join(gameDir, subDir);
  await fs.promises.mkdir(destDir, { recursive: true });

  const resolved =
    source === 'curseforge'
      ? await resolveCurseForgeFile(apiKey, item.id, { type, mcVersion })
      : await resolveModrinthFile(item.id || item.slug, { type, mcVersion });

  const destPath = path.join(destDir, resolved.filename);
  if (log) log(`Downloading ${item.title} (${source}) -> ${subDir}/${resolved.filename}`);

  await downloadFile(resolved.url, destPath, (p) => {
    if (onProgress) {
      onProgress({
        stage: 'content',
        label: `Installing ${item.title}`,
        ...p,
      });
    }
  });

  if (type === 'shader') {
    await ensureIrisForShaders(gameDir, mcVersion, onProgress, log);
  }

  return {
    source,
    id: item.id,
    title: item.title,
    type,
    subDir,
    filename: resolved.filename,
    version: resolved.versionNumber,
  };
}

module.exports = {
  MODRINTH_API,
  CURSEFORGE_API,
  CF_CLASS_IDS,
  getTargetSubdir,
  buildModrinthFacets,
  buildCurseForgeFallbackCdnUrl,
  searchModrinth,
  resolveModrinthFile,
  searchCurseForge,
  resolveCurseForgeFile,
  ensureIrisForShaders,
  installContentItem,
};
