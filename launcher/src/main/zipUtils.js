const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');

const EOCD_SIG = 0x06054b50;
const CD_SIG = 0x02014b50;
const LFH_SIG = 0x04034b50;

/**
 * Finds the End of Central Directory record in a ZIP buffer.
 */
function findEocdOffset(buf) {
  const minOffset = Math.max(0, buf.length - 65557);
  for (let i = buf.length - 22; i >= minOffset; i--) {
    if (buf.readUInt32LE(i) === EOCD_SIG) {
      return i;
    }
  }
  throw new Error('Invalid ZIP archive: End of Central Directory signature not found.');
}

/**
 * Lists all entries in a ZIP buffer (supports standard STORED and DEFLATE entries).
 */
function listZipEntries(buf) {
  if (!Buffer.isBuffer(buf) || buf.length < 22) {
    throw new Error('Invalid ZIP buffer.');
  }
  const eocdOffset = findEocdOffset(buf);
  const totalEntries = buf.readUInt16LE(eocdOffset + 10);
  const cdOffset = buf.readUInt32LE(eocdOffset + 16);

  const entries = new Map();
  let ptr = cdOffset;

  for (let i = 0; i < totalEntries; i++) {
    if (ptr + 46 > buf.length || buf.readUInt32LE(ptr) !== CD_SIG) {
      break;
    }
    const method = buf.readUInt16LE(ptr + 10);
    const compressedSize = buf.readUInt32LE(ptr + 20);
    const uncompressedSize = buf.readUInt32LE(ptr + 24);
    const nameLen = buf.readUInt16LE(ptr + 28);
    const extraLen = buf.readUInt16LE(ptr + 30);
    const commentLen = buf.readUInt16LE(ptr + 32);
    const localHeaderOffset = buf.readUInt32LE(ptr + 42);

    const name = buf.subarray(ptr + 46, ptr + 46 + nameLen).toString('utf8');
    entries.set(name, {
      name,
      method,
      compressedSize,
      uncompressedSize,
      localHeaderOffset,
    });

    ptr += 46 + nameLen + extraLen + commentLen;
  }

  return entries;
}

/**
 * Reads and decompresses a single named entry from a ZIP buffer.
 */
function readZipEntry(buf, entryName, entriesMap = null) {
  const entries = entriesMap || listZipEntries(buf);
  const meta = entries.get(entryName);
  if (!meta) return null;

  const lfh = meta.localHeaderOffset;
  if (lfh + 30 > buf.length || buf.readUInt32LE(lfh) !== LFH_SIG) {
    throw new Error(`Corrupt ZIP local file header for "${entryName}".`);
  }
  const nameLen = buf.readUInt16LE(lfh + 26);
  const extraLen = buf.readUInt16LE(lfh + 28);
  const dataStart = lfh + 30 + nameLen + extraLen;
  const compressed = buf.subarray(dataStart, dataStart + meta.compressedSize);

  if (meta.method === 0) {
    return Buffer.from(compressed);
  }
  if (meta.method === 8) {
    return zlib.inflateRawSync(compressed);
  }
  throw new Error(`Unsupported ZIP compression method ${meta.method} for "${entryName}".`);
}

/**
 * Safely extracts all files under `prefix` (e.g. "overrides/") into `destDir`,
 * preventing Zip-Slip directory traversal attacks.
 */
async function extractZipPrefix(buf, prefix, destDir) {
  const entries = listZipEntries(buf);
  const normalizedPrefix = prefix ? (prefix.endsWith('/') ? prefix : `${prefix}/`) : '';
  const resolvedDest = path.resolve(destDir);
  await fs.promises.mkdir(resolvedDest, { recursive: true });

  let count = 0;
  for (const [name] of entries) {
    if (normalizedPrefix && !name.startsWith(normalizedPrefix)) continue;
    if (name.endsWith('/')) continue;

    const rel = normalizedPrefix ? name.slice(normalizedPrefix.length) : name;
    if (!rel || rel.includes('\0')) continue;

    const target = path.resolve(resolvedDest, rel);
    if (!target.startsWith(`${resolvedDest}${path.sep}`) && target !== resolvedDest) {
      continue; // Zip-Slip guard
    }

    const data = readZipEntry(buf, name, entries);
    if (!data) continue;

    await fs.promises.mkdir(path.dirname(target), { recursive: true });
    await fs.promises.writeFile(target, data);
    count++;
  }
  return count;
}

const CRC_TABLE = (() => {
  const table = new Uint32Array(256);
  for (let i = 0; i < 256; i++) {
    let c = i;
    for (let k = 0; k < 8; k++) {
      c = (c & 1) ? (0xedb88320 ^ (c >>> 1)) : (c >>> 1);
    }
    table[i] = c >>> 0;
  }
  return table;
})();

function crc32(buf) {
  const b = Buffer.isBuffer(buf) ? buf : Buffer.from(buf || '');
  let c = 0xffffffff;
  for (let i = 0; i < b.length; i++) {
    c = CRC_TABLE[(c ^ b[i]) & 0xff] ^ (c >>> 8);
  }
  return (c ^ 0xffffffff) >>> 0;
}

/**
 * Builds a valid ZIP buffer with DEFLATE compression from Array<{ name, data }> or { [name]: Buffer }.
 */
function createZipBuffer(entriesInput) {
  const list = Array.isArray(entriesInput)
    ? entriesInput
    : Object.entries(entriesInput || {}).map(([name, data]) => ({ name, data }));

  const localParts = [];
  const cdParts = [];
  let offset = 0;

  for (const item of list) {
    const posixName = String(item.name || '').replace(/\\/g, '/').replace(/^\/+/, '');
    if (!posixName) continue;
    const raw = Buffer.isBuffer(item.data) ? item.data : Buffer.from(item.data || '');
    const nameBuf = Buffer.from(posixName, 'utf8');
    const crc = crc32(raw);
    const compressed = zlib.deflateRawSync(raw);

    const lfh = Buffer.alloc(30);
    lfh.writeUInt32LE(LFH_SIG, 0);
    lfh.writeUInt16LE(20, 4);
    lfh.writeUInt16LE(0x0800, 6); // UTF-8 filename flag
    lfh.writeUInt16LE(8, 8); // DEFLATE
    lfh.writeUInt32LE(crc, 14);
    lfh.writeUInt32LE(compressed.length, 18);
    lfh.writeUInt32LE(raw.length, 22);
    lfh.writeUInt16LE(nameBuf.length, 26);
    localParts.push(lfh, nameBuf, compressed);

    const cd = Buffer.alloc(46);
    cd.writeUInt32LE(CD_SIG, 0);
    cd.writeUInt16LE(20, 4);
    cd.writeUInt16LE(20, 6);
    cd.writeUInt16LE(0x0800, 8);
    cd.writeUInt16LE(8, 10);
    cd.writeUInt32LE(crc, 16);
    cd.writeUInt32LE(compressed.length, 20);
    cd.writeUInt32LE(raw.length, 24);
    cd.writeUInt16LE(nameBuf.length, 28);
    cd.writeUInt32LE(offset, 42);
    cdParts.push(cd, nameBuf);

    offset += lfh.length + nameBuf.length + compressed.length;
  }

  const cdBuf = Buffer.concat(cdParts);
  const eocd = Buffer.alloc(22);
  eocd.writeUInt32LE(EOCD_SIG, 0);
  eocd.writeUInt16LE(list.length, 8);
  eocd.writeUInt16LE(list.length, 10);
  eocd.writeUInt32LE(cdBuf.length, 12);
  eocd.writeUInt32LE(offset, 16);

  return Buffer.concat([...localParts, cdBuf, eocd]);
}

function zipDirectoryToFile(srcDir, outZipPath, opts = {}) {
  const rawPrefix = opts.prefix ?? opts.rootPrefix ?? '';
  const prefix = rawPrefix ? String(rawPrefix).replace(/\\/g, '/').replace(/\/+$/, '') : '';
  const filter = typeof opts.filter === 'function' ? opts.filter : null;
  const entries = [];

  const walk = (dir, relBase) => {
    for (const ent of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, ent.name);
      const rel = relBase ? `${relBase}/${ent.name}` : ent.name;
      if (filter && !filter(rel, full, ent)) continue;
      if (ent.isDirectory()) {
        walk(full, rel);
      } else if (ent.isFile()) {
        if (ent.name.endsWith('.tmp') || ent.name.endsWith('.bak')) continue;
        const zipName = prefix ? `${prefix}/${rel}` : rel;
        entries.push({ name: zipName, data: fs.readFileSync(full) });
      }
    }
  };

  if (fs.existsSync(srcDir)) {
    walk(srcDir, '');
  }
  const zipBuf = createZipBuffer(entries);
  fs.mkdirSync(path.dirname(outZipPath), { recursive: true });
  fs.writeFileSync(outZipPath, zipBuf);
  return { filePath: outZipPath, fileCount: entries.length, files: entries.length, size: zipBuf.length };
}

module.exports = {
  crc32,
  createZipBuffer,
  zipDirectoryToFile,
  listZipEntries,
  readZipEntry,
  extractZipPrefix,
};
