const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { downloadFile, fetchBuffer } = require('./utils');
const { listZipEntries, readZipEntry, extractZipPrefix, createZipBuffer } = require('./zipUtils');
const { resolveModrinthFile, resolveCurseForgeFile } = require('./contentStore');
const { MC_VERSION } = require('./modUpdater');

const BUILTIN_PACK_ID = 'neon-performance';

function slugify(raw) {
  const cleaned = String(raw || '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 32);
  return cleaned || 'custom-pack';
}

/**
 * Manages built-in, custom, and Modrinth/CurseForge-imported modpacks (isolated instances).
 */
class PackManager {
  constructor(userDataDir) {
    this.userDataDir = userDataDir;
    this.instancesDir = path.join(userDataDir, 'instances');
    this.filePath = path.join(userDataDir, 'neon-modpacks.json');
    this.state = { activePackId: BUILTIN_PACK_ID, packs: [] };
    this.load();
  }

  load() {
    try {
      if (fs.existsSync(this.filePath)) {
        const parsed = JSON.parse(fs.readFileSync(this.filePath, 'utf8'));
        if (parsed && Array.isArray(parsed.packs)) {
          this.state = {
            activePackId: parsed.activePackId || BUILTIN_PACK_ID,
            packs: parsed.packs,
          };
        }
      }
    } catch {
      this.state = { activePackId: BUILTIN_PACK_ID, packs: [] };
    }
    this.ensureBuiltinPack();
  }

  ensureBuiltinPack() {
    if (!this.state.packs.some((p) => p.id === BUILTIN_PACK_ID)) {
      this.state.packs.unshift({
        id: BUILTIN_PACK_ID,
        name: 'Neon Performance Pack',
        description: 'Official Neon Client + 12 curated MC 1.21.11 Fabric FPS & memory mods',
        mcVersion: MC_VERSION,
        loader: 'fabric',
        source: 'builtin',
        includeNeonClient: true,
        usePerformanceBase: true,
        gameDir: null, // null -> resolves dynamically to configured minecraftDir
        createdAt: new Date().toISOString(),
      });
    }
    if (!this.state.packs.some((p) => p.id === this.state.activePackId)) {
      this.state.activePackId = BUILTIN_PACK_ID;
    }
  }

  save() {
    fs.mkdirSync(path.dirname(this.filePath), { recursive: true });
    const tmp = `${this.filePath}.tmp`;
    fs.writeFileSync(tmp, JSON.stringify(this.state, null, 2), 'utf8');
    fs.renameSync(tmp, this.filePath);
  }

  resolveGameDir(pack, defaultMcDir) {
    if (!pack || !pack.gameDir) return defaultMcDir;
    return pack.gameDir;
  }

  getPack(packId) {
    return this.state.packs.find((p) => p.id === packId) || null;
  }

  getActivePack(defaultMcDir) {
    const found =
      this.state.packs.find((p) => p.id === this.state.activePackId) ||
      this.state.packs[0];
    return {
      ...found,
      resolvedGameDir: this.resolveGameDir(found, defaultMcDir),
    };
  }

  listWithCounts(defaultMcDir) {
    return {
      activePackId: this.state.activePackId,
      packs: this.state.packs.map((p) => {
        const gameDir = this.resolveGameDir(p, defaultMcDir);
        const contents = this.scanPackContents(gameDir);
        return {
          ...p,
          resolvedGameDir: gameDir,
          counts: {
            mods: contents.mods.length,
            shaders: contents.shaderpacks.length,
            resourcepacks: contents.resourcepacks.length,
            datapacks: contents.datapacks.length,
          },
        };
      }),
    };
  }

  scanPackContents(gameDir) {
    const scan = (sub, exts) => {
      const dir = path.join(gameDir, sub);
      if (!fs.existsSync(dir)) return [];
      try {
        return fs
          .readdirSync(dir)
          .filter((name) => {
            if (name.startsWith('.')) return false;
            const low = name.toLowerCase();
            return exts.some((e) => low.endsWith(e) || low.endsWith(`${e}.disabled`));
          })
          .sort((a, b) => a.localeCompare(b))
          .map((name) => {
            const disabled = name.toLowerCase().endsWith('.disabled');
            const fullPath = path.join(dir, name);
            let size = 0;
            try {
              size = fs.statSync(fullPath).size;
            } catch {
              // ignore
            }
            return {
              filename: name,
              displayName: disabled ? name.slice(0, -'.disabled'.length) : name,
              enabled: !disabled,
              size,
              subDir: sub,
            };
          });
      } catch {
        return [];
      }
    };

    return {
      mods: scan('mods', ['.jar']),
      shaderpacks: scan('shaderpacks', ['.zip']),
      resourcepacks: scan('resourcepacks', ['.zip']),
      datapacks: scan('datapacks', ['.zip']),
    };
  }

  setActivePack(packId, defaultMcDir) {
    if (!this.state.packs.some((p) => p.id === packId)) {
      throw new Error('Modpack not found.');
    }
    this.state.activePackId = packId;
    this.save();
    return this.listWithCounts(defaultMcDir);
  }

  createCustomPack(
    { name, description, mcVersion = MC_VERSION, includeNeonClient = true, usePerformanceBase = true, javaRuntimeId = '', bannerColor = '' },
    defaultMcDir
  ) {
    const trimmed = String(name || '').trim();
    if (!trimmed) throw new Error('Enter a modpack name.');

    const id = `${slugify(trimmed)}-${crypto.randomBytes(3).toString('hex')}`;
    const gameDir = path.join(this.instancesDir, id);
    for (const sub of ['mods', 'config', 'saves', 'shaderpacks', 'resourcepacks', 'datapacks']) {
      fs.mkdirSync(path.join(gameDir, sub), { recursive: true });
    }

    const pack = {
      id,
      name: trimmed,
      description: (description || '').trim() || 'Custom Neon Client Fabric modpack',
      mcVersion: String(mcVersion || MC_VERSION),
      loader: 'fabric',
      source: 'custom',
      includeNeonClient: Boolean(includeNeonClient),
      usePerformanceBase: Boolean(usePerformanceBase),
      autoUpdateMods: true,
      javaRuntimeId: String(javaRuntimeId || ''),
      bannerColor: String(bannerColor || ''),
      gameDir,
      createdAt: new Date().toISOString(),
    };

    this.state.packs.push(pack);
    this.state.activePackId = id;
    this.save();
    return { pack, state: this.listWithCounts(defaultMcDir) };
  }

  createPack(opts, defaultMcDir = this.instancesDir) {
    return this.createCustomPack(opts, defaultMcDir).pack;
  }

  updatePack(packId, patch, defaultMcDir) {
    const pack = this.state.packs.find((p) => p.id === packId);
    if (!pack) throw new Error('Modpack not found.');
    if (typeof patch.includeNeonClient === 'boolean') pack.includeNeonClient = patch.includeNeonClient;
    if (typeof patch.usePerformanceBase === 'boolean') pack.usePerformanceBase = patch.usePerformanceBase;
    if (typeof patch.autoUpdateMods === 'boolean') pack.autoUpdateMods = patch.autoUpdateMods;
    if (typeof patch.javaRuntimeId === 'string') pack.javaRuntimeId = patch.javaRuntimeId;
    if (typeof patch.bannerColor === 'string') pack.bannerColor = patch.bannerColor;
    if (typeof patch.name === 'string' && patch.name.trim() && pack.id !== BUILTIN_PACK_ID) {
      pack.name = patch.name.trim();
    }
    this.save();
    return this.listWithCounts(defaultMcDir);
  }

  deletePack(packId, defaultMcDir) {
    if (packId === BUILTIN_PACK_ID) {
      throw new Error('The built-in Neon Performance Pack cannot be deleted.');
    }
    const target = this.state.packs.find((p) => p.id === packId);
    this.state.packs = this.state.packs.filter((p) => p.id !== packId);
    if (this.state.activePackId === packId) {
      this.state.activePackId = BUILTIN_PACK_ID;
    }
    this.save();
    if (target?.gameDir && target.gameDir.startsWith(this.instancesDir)) {
      fs.rmSync(target.gameDir, { recursive: true, force: true });
    }
    return this.listWithCounts(defaultMcDir);
  }

  togglePackFile(gameDir, subDir, filename) {
    const allowed = new Set(['mods', 'shaderpacks', 'resourcepacks', 'datapacks']);
    if (!allowed.has(subDir)) throw new Error('Invalid folder.');
    const baseDir = path.resolve(gameDir, subDir);
    const src = path.resolve(baseDir, path.basename(filename));
    if (!fs.existsSync(src)) throw new Error('File not found.');

    const disabled = src.toLowerCase().endsWith('.disabled');
    const dst = disabled ? src.slice(0, -'.disabled'.length) : `${src}.disabled`;
    fs.renameSync(src, dst);
    return this.scanPackContents(gameDir);
  }

  removePackFile(gameDir, subDir, filename) {
    const allowed = new Set(['mods', 'shaderpacks', 'resourcepacks', 'datapacks']);
    if (!allowed.has(subDir)) throw new Error('Invalid folder.');
    const baseDir = path.resolve(gameDir, subDir);
    const target = path.resolve(baseDir, path.basename(filename));
    if (fs.existsSync(target)) {
      fs.unlinkSync(target);
    }
    return this.scanPackContents(gameDir);
  }

  setAllPackFilesEnabled(gameDir, subDir, enabled) {
    const allowed = new Set(['mods', 'shaderpacks', 'resourcepacks', 'datapacks']);
    if (!allowed.has(subDir)) throw new Error('Invalid folder.');
    const baseDir = path.resolve(gameDir, subDir);
    if (!fs.existsSync(baseDir)) return this.scanPackContents(gameDir);
    const entries = fs.readdirSync(baseDir);
    for (const file of entries) {
      const full = path.join(baseDir, file);
      try {
        if (!fs.statSync(full).isFile()) continue;
      } catch {
        continue;
      }
      const isDisabled = file.toLowerCase().endsWith('.disabled');
      if (enabled && isDisabled) {
        const dst = full.slice(0, -'.disabled'.length);
        if (!fs.existsSync(dst)) fs.renameSync(full, dst);
      } else if (!enabled && !isDisabled) {
        const dst = `${full}.disabled`;
        if (!fs.existsSync(dst)) fs.renameSync(full, dst);
      }
    }
    return this.scanPackContents(gameDir);
  }

  importLocalPackFile(gameDir, subDir, srcFilePath) {
    const allowed = new Set(['mods', 'shaderpacks', 'resourcepacks', 'datapacks']);
    if (!allowed.has(subDir)) throw new Error('Invalid folder.');
    const resolvedSrc = path.resolve(String(srcFilePath || ''));
    if (!resolvedSrc || !fs.existsSync(resolvedSrc) || !fs.statSync(resolvedSrc).isFile()) {
      throw new Error('Selected file does not exist.');
    }
    const destDir = path.resolve(gameDir, subDir);
    fs.mkdirSync(destDir, { recursive: true });
    const filename = path.basename(resolvedSrc);
    const destPath = path.join(destDir, filename);
    fs.copyFileSync(resolvedSrc, destPath);
    return this.scanPackContents(gameDir);
  }

  /**
   * Pulls and installs a complete Modrinth modpack (.mrpack) from a search item or local buffer.
   */
  async importModrinthModpack({ item, mrpackBuffer, includeNeonClient = true, defaultMcDir, onProgress, log }) {
    let zipBuf = mrpackBuffer;
    let packName = item?.title || 'Modrinth Modpack';

    if (!zipBuf) {
      if (log) log(`Fetching Modrinth modpack "${item.title}"...`);
      const resolved = await resolveModrinthFile(item.id || item.slug, {
        type: 'modpack',
        mcVersion: MC_VERSION,
      });
      if (onProgress) onProgress({ stage: 'modpack', label: `Downloading ${resolved.filename}`, percent: 10 });
      zipBuf = await fetchBuffer(resolved.url);
    }

    const entries = listZipEntries(zipBuf);
    const indexBuf = readZipEntry(zipBuf, 'modrinth.index.json', entries);
    if (!indexBuf) {
      throw new Error('Archive is not a valid Modrinth .mrpack (missing modrinth.index.json).');
    }

    const index = JSON.parse(indexBuf.toString('utf8'));
    packName = index.name || packName;
    const mcVer = index.dependencies?.minecraft || MC_VERSION;

    const id = `${slugify(packName)}-${crypto.randomBytes(3).toString('hex')}`;
    const gameDir = path.join(this.instancesDir, id);
    await fs.promises.mkdir(path.join(gameDir, 'mods'), { recursive: true });
    await fs.promises.mkdir(path.join(gameDir, 'shaderpacks'), { recursive: true });
    await fs.promises.mkdir(path.join(gameDir, 'resourcepacks'), { recursive: true });

    // Extract overrides & client-overrides
    const ov1 = await extractZipPrefix(zipBuf, 'overrides', gameDir);
    const ov2 = await extractZipPrefix(zipBuf, 'client-overrides', gameDir);
    if (log) log(`Extracted ${ov1 + ov2} override files for "${packName}" (MC ${mcVer}).`);

    // Download all client-compatible pack files (mods, resourcepacks, shaderpacks, configs)
    const files = (index.files || []).filter((f) => f.env?.client !== 'unsupported');
    const total = files.length;
    let done = 0;
    const resolvedRoot = path.resolve(gameDir);

    const queue = [...files];
    const workers = Array.from({ length: 5 }, async () => {
      while (queue.length > 0) {
        const entry = queue.shift();
        if (!entry || !entry.path || !Array.isArray(entry.downloads) || entry.downloads.length === 0) continue;
        const target = path.resolve(resolvedRoot, entry.path);
        if (!target.startsWith(`${resolvedRoot}${path.sep}`)) continue;
        try {
          await downloadFile(entry.downloads[0], target);
        } catch (err) {
          if (entry.downloads[1]) {
            await downloadFile(entry.downloads[1], target).catch(() => {});
          } else if (log) {
            log(`Skipped ${entry.path}: ${err.message}`, 'warn');
          }
        }
        done++;
        if (onProgress) {
          onProgress({
            stage: 'modpack',
            label: `Pulling ${packName} (${done}/${total})`,
            percent: Math.min(99, Math.round((done / Math.max(1, total)) * 100)),
          });
        }
      }
    });
    await Promise.all(workers);

    const pack = {
      id,
      name: packName,
      description: index.summary || item?.description || `Imported from Modrinth (MC ${mcVer})`,
      mcVersion: mcVer,
      loader: 'fabric',
      source: 'modrinth',
      sourceProjectId: item?.id || null,
      includeNeonClient: Boolean(includeNeonClient),
      usePerformanceBase: false,
      gameDir,
      createdAt: new Date().toISOString(),
    };

    this.state.packs.push(pack);
    this.state.activePackId = id;
    this.save();
    if (log) log(`Imported Modrinth modpack "${packName}" (${done} files downloaded)!`, 'success');
    return { pack, state: this.listWithCounts(defaultMcDir) };
  }

  /**
   * Pulls and installs a CurseForge modpack (.zip containing manifest.json + overrides/)
   * from CurseForge search OR a local CurseForge export .zip.
   */
  async importCurseForgeModpack({ apiKey, item, zipBuffer, includeNeonClient = true, defaultMcDir, onProgress, log }) {
    let zipBuf = zipBuffer;
    let packName = item?.title || 'CurseForge Modpack';

    if (!zipBuf) {
      if (log) log(`Fetching CurseForge modpack "${item.title}"...`);
      const resolved = await resolveCurseForgeFile(apiKey, item.id, {
        type: 'modpack',
        mcVersion: MC_VERSION,
      });
      if (onProgress) onProgress({ stage: 'modpack', label: `Downloading ${resolved.filename}`, percent: 10 });
      zipBuf = await fetchBuffer(resolved.url);
    }

    const entries = listZipEntries(zipBuf);
    const manifestBuf = readZipEntry(zipBuf, 'manifest.json', entries);
    if (!manifestBuf) {
      throw new Error('Archive is not a valid CurseForge modpack ZIP (missing manifest.json).');
    }

    const manifest = JSON.parse(manifestBuf.toString('utf8'));
    packName = manifest.name || packName;
    const mcVer = manifest.minecraft?.version || MC_VERSION;
    const overridesFolder = manifest.overrides || 'overrides';

    const id = `${slugify(packName)}-${crypto.randomBytes(3).toString('hex')}`;
    const gameDir = path.join(this.instancesDir, id);
    await fs.promises.mkdir(path.join(gameDir, 'mods'), { recursive: true });
    await fs.promises.mkdir(path.join(gameDir, 'shaderpacks'), { recursive: true });
    await fs.promises.mkdir(path.join(gameDir, 'resourcepacks'), { recursive: true });

    const extracted = await extractZipPrefix(zipBuf, overridesFolder, gameDir);
    if (log) log(`Extracted ${extracted} override files for "${packName}" (MC ${mcVer}).`);

    const manifestFiles = Array.isArray(manifest.files) ? manifest.files : [];
    let done = 0;

    if (manifestFiles.length > 0 && apiKey && apiKey.trim()) {
      const queue = [...manifestFiles];
      const total = queue.length;
      const workers = Array.from({ length: 4 }, async () => {
        while (queue.length > 0) {
          const entry = queue.shift();
          if (!entry) break;
          try {
            const fileMeta = await resolveCurseForgeFile(apiKey, entry.projectID, {
              fileId: entry.fileID,
            });
            const sub = fileMeta.filename.toLowerCase().endsWith('.jar') ? 'mods' : 'resourcepacks';
            await downloadFile(fileMeta.url, path.join(gameDir, sub, fileMeta.filename));
          } catch (err) {
            if (log) log(`Skipped CF file ${entry.projectID}/${entry.fileID}: ${err.message}`, 'warn');
          }
          done++;
          if (onProgress) {
            onProgress({
              stage: 'modpack',
              label: `Pulling ${packName} (${done}/${total})`,
              percent: Math.min(99, Math.round((done / Math.max(1, total)) * 100)),
            });
          }
        }
      });
      await Promise.all(workers);
    } else if (manifestFiles.length > 0 && log) {
      log(
        `Extracted overrides for "${packName}". Add a free CurseForge API key in Settings to auto-download the ${manifestFiles.length} CurseForge manifest mods.`,
        'warn'
      );
    }

    const pack = {
      id,
      name: packName,
      description: item?.description || `Imported from CurseForge (MC ${mcVer})`,
      mcVersion: mcVer,
      loader: 'fabric',
      source: 'curseforge',
      sourceProjectId: item?.id || null,
      includeNeonClient: Boolean(includeNeonClient),
      usePerformanceBase: false,
      gameDir,
      createdAt: new Date().toISOString(),
    };

    this.state.packs.push(pack);
    this.state.activePackId = id;
    this.save();
    if (log) log(`Imported CurseForge modpack "${packName}" (${done} mods downloaded)!`, 'success');
    return { pack, state: this.listWithCounts(defaultMcDir) };
  }

  /**
   * Exports a Neon Client modpack/instance as a portable Modrinth .mrpack archive.
   */
  async exportModrinthModpack(
    packId,
    outPath,
    {
      defaultMcDir,
      includeDisabled = false,
      includeConfigs = true,
      lookupModrinth = false,
      fetchFn = globalThis.fetch,
    } = {}
  ) {
    const resolvedPack = typeof packId === 'object' ? packId : this.getPack(packId);
    if (!resolvedPack) throw new Error('Modpack not found.');
    const gameDir = resolvedPack.id === BUILTIN_PACK_ID && !resolvedPack.gameDir
      ? defaultMcDir
      : resolvedPack.gameDir;
    if (!gameDir || !fs.existsSync(gameDir)) {
      throw new Error('Modpack game directory does not exist.');
    }

    const collectFiles = (dirPath, baseRel, out = []) => {
      if (!fs.existsSync(dirPath)) return out;
      for (const entry of fs.readdirSync(dirPath, { withFileTypes: true })) {
        if (entry.name.startsWith('.')) continue;
        const full = path.join(dirPath, entry.name);
        const rel = `${baseRel}/${entry.name}`;
        if (entry.isDirectory()) {
          collectFiles(full, rel, out);
        } else if (entry.isFile()) {
          if (entry.name.endsWith('.tmp') || entry.name.endsWith('.dedup.tmp')) continue;
          if (!includeDisabled && entry.name.toLowerCase().endsWith('.disabled')) continue;
          out.push({ full, rel });
        }
      }
      return out;
    };

    const folders = includeConfigs
      ? ['mods', 'config', 'resourcepacks', 'shaderpacks', 'datapacks']
      : ['mods', 'resourcepacks', 'shaderpacks', 'datapacks'];
    const allFiles = [];
    for (const folder of folders) {
      collectFiles(path.join(gameDir, folder), folder, allFiles);
    }

    const modFiles = allFiles.filter((f) => f.rel.startsWith('mods/') && /\.jar$/i.test(f.rel));
    const modByHash = new Map();
    const hashes = [];
    for (const mf of modFiles) {
      try {
        const buf = fs.readFileSync(mf.full);
        const sha1 = crypto.createHash('sha1').update(buf).digest('hex');
        const sha512 = crypto.createHash('sha512').update(buf).digest('hex');
        modByHash.set(sha1, { ...mf, buf, sha1, sha512 });
        hashes.push(sha1);
      } catch { /* skip */ }
    }

    const indexFiles = [];
    const indexedRelSet = new Set();
    if (lookupModrinth && hashes.length > 0 && typeof fetchFn === 'function') {
      try {
        for (let i = 0; i < hashes.length; i += 100) {
          const res = await fetchFn('https://api.modrinth.com/v2/version_files', {
            method: 'POST',
            headers: {
              'User-Agent': 'Neon-Client-Launcher/1.1.0',
              'Content-Type': 'application/json',
            },
            body: JSON.stringify({ hashes: hashes.slice(i, i + 100), algorithm: 'sha1' }),
          });
          if (!res || !res.ok) continue;
          const map = await res.json();
          for (const [sha1, ver] of Object.entries(map || {})) {
            const local = modByHash.get(sha1);
            const fileObj = ver?.files?.find((f) => f.primary) || ver?.files?.[0];
            if (!local || !fileObj?.url) continue;
            indexedRelSet.add(local.rel);
            indexFiles.push({
              path: local.rel,
              hashes: {
                sha1: fileObj.hashes?.sha1 || local.sha1,
                sha512: fileObj.hashes?.sha512 || local.sha512,
              },
              env: { client: 'required', server: 'optional' },
              downloads: [fileObj.url],
              fileSize: fileObj.size || local.buf.length,
            });
          }
        }
      } catch {
        // Fallback to bundling mods directly inside overrides/
      }
    }

    const manifest = {
      formatVersion: 1,
      game: 'minecraft',
      versionId: `${slugify(resolvedPack.name)}-${new Date().toISOString().slice(0, 10)}`,
      name: resolvedPack.name,
      summary: resolvedPack.description || 'Exported from Neon Client Launcher',
      dependencies: {
        minecraft: resolvedPack.mcVersion || MC_VERSION,
        'fabric-loader': '0.16.10',
      },
      files: indexFiles,
    };

    const zipEntries = [
      {
        name: 'modrinth.index.json',
        data: Buffer.from(JSON.stringify(manifest, null, 2), 'utf8'),
      },
    ];

    for (const file of allFiles) {
      if (indexedRelSet.has(file.rel)) continue;
      zipEntries.push({
        name: `overrides/${file.rel}`,
        data: fs.readFileSync(file.full),
      });
    }

    const zipBuf = createZipBuffer(zipEntries);
    const resolvedOut = path.resolve(outPath);
    fs.mkdirSync(path.dirname(resolvedOut), { recursive: true });
    fs.writeFileSync(resolvedOut, zipBuf);

    return {
      outPath: resolvedOut,
      packName: resolvedPack.name,
      indexedMods: indexFiles.length,
      overrideFiles: zipEntries.length - 1,
      size: zipBuf.length,
    };
  }
}

module.exports = {
  BUILTIN_PACK_ID,
  PackManager,
  slugify,
};
