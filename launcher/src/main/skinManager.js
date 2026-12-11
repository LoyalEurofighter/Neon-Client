const fs = require('node:fs');
const crypto = require('node:crypto');
const { fetchJson, fetchBuffer, requestRaw } = require('./utils');
const { cleanBearerToken } = require('./authManager');

const PNG_SIGNATURE = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);

/**
 * Validates that a Buffer is a genuine PNG of valid Minecraft skin dimensions (64x64 or 64x32).
 */
function validateSkinPng(buffer) {
  if (!Buffer.isBuffer(buffer) || buffer.length < 24) {
    throw new Error('File is not a valid PNG image.');
  }
  if (!buffer.subarray(0, 8).equals(PNG_SIGNATURE)) {
    throw new Error('File does not have a valid PNG header.');
  }
  const width = buffer.readUInt32BE(16);
  const height = buffer.readUInt32BE(20);
  if (width !== 64 || (height !== 64 && height !== 32)) {
    throw new Error(`Invalid Minecraft skin dimensions (${width}x${height}). Expected 64x64 or 64x32 PNG.`);
  }
  return { width, height };
}

function bufferToPngDataUri(buffer) {
  return `data:image/png;base64,${buffer.toString('base64')}`;
}

async function readLocalSkinFile(filePath) {
  const buf = await fs.promises.readFile(filePath);
  const dims = validateSkinPng(buf);
  return {
    filePath,
    width: dims.width,
    height: dims.height,
    dataUri: bufferToPngDataUri(buf),
    buffer: buf,
  };
}

async function fetchTextureAsDataUri(url) {
  if (!url) return null;
  const buf = await fetchBuffer(url);
  return bufferToPngDataUri(buf);
}

/**
 * Fetches any Minecraft player's skin texture & model variant by username via Mojang Session Server.
 */
async function fetchSkinByUsername(username) {
  const clean = String(username || '').trim();
  if (!clean) throw new Error('Enter a Minecraft username to import a skin.');

  const lookup = await fetchJson(
    `https://api.mojang.com/users/profiles/minecraft/${encodeURIComponent(clean)}`
  );
  if (!lookup || !lookup.id) {
    throw new Error(`Player "${clean}" was not found on Mojang.`);
  }

  const session = await fetchJson(
    `https://sessionserver.mojang.com/session/minecraft/profile/${lookup.id}`
  );
  const texProp = (session.properties || []).find((p) => p.name === 'textures');
  if (!texProp || !texProp.value) {
    throw new Error(`No texture data found for ${lookup.name}.`);
  }

  const decoded = JSON.parse(Buffer.from(texProp.value, 'base64').toString('utf8'));
  const skinInfo = decoded?.textures?.SKIN;
  if (!skinInfo || !skinInfo.url) {
    throw new Error(`${lookup.name} is using a default Minecraft skin.`);
  }

  const variant = skinInfo.metadata?.model === 'slim' ? 'slim' : 'classic';
  const buf = await fetchBuffer(skinInfo.url);
  return {
    username: lookup.name,
    url: skinInfo.url,
    variant,
    dataUri: bufferToPngDataUri(buf),
    buffer: buf,
  };
}

/**
 * Uploads a PNG skin buffer directly to Mojang Services API (POST /minecraft/profile/skins).
 */
async function uploadSkinBufferToMojang(accessToken, pngBuffer, variant = 'classic') {
  const token = cleanBearerToken(accessToken);
  if (!token) throw new Error('Sign in with Microsoft or a verified User Token to upload skins to Mojang.');
  validateSkinPng(pngBuffer);

  const normalizedVariant = variant === 'slim' ? 'slim' : 'classic';
  const boundary = `----NeonSkinBoundary${crypto.randomBytes(8).toString('hex')}`;

  const parts = [
    Buffer.from(
      `--${boundary}\r\nContent-Disposition: form-data; name="variant"\r\n\r\n${normalizedVariant}\r\n`,
      'utf8'
    ),
    Buffer.from(
      `--${boundary}\r\nContent-Disposition: form-data; name="file"; filename="skin.png"\r\nContent-Type: image/png\r\n\r\n`,
      'utf8'
    ),
    pngBuffer,
    Buffer.from(`\r\n--${boundary}--\r\n`, 'utf8'),
  ];
  const body = Buffer.concat(parts);

  const res = await requestRaw('https://api.minecraftservices.com/minecraft/profile/skins', {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': `multipart/form-data; boundary=${boundary}`,
      'Content-Length': String(body.length),
      Accept: 'application/json',
    },
    body,
  });

  const text = res.buffer.toString('utf8');
  if (res.statusCode < 200 || res.statusCode >= 300) {
    throw new Error(`Mojang skin upload failed (HTTP ${res.statusCode}): ${text.slice(0, 180)}`);
  }

  let profile = null;
  try {
    profile = JSON.parse(text);
  } catch {
    // ignore
  }
  const activeSkin = (profile?.skins || []).find((s) => s.state === 'ACTIVE') || profile?.skins?.[0] || null;
  return {
    skinUrl: activeSkin?.url || null,
    skinVariant: (activeSkin?.variant || normalizedVariant).toLowerCase(),
  };
}

/**
 * Sets or clears the active Mojang cape on a Microsoft/Token account.
 */
async function setMojangCape(accessToken, capeId) {
  const token = cleanBearerToken(accessToken);
  if (!token) throw new Error('Sign in with Microsoft or a verified User Token to change capes.');

  if (!capeId) {
    const res = await requestRaw('https://api.minecraftservices.com/minecraft/profile/capes/active', {
      method: 'DELETE',
      headers: { Authorization: `Bearer ${token}` },
    });
    if (res.statusCode < 200 || res.statusCode >= 300) {
      throw new Error(`Failed to hide cape (HTTP ${res.statusCode})`);
    }
    return { activeCapeId: null };
  }

  const body = Buffer.from(JSON.stringify({ capeId }), 'utf8');
  const res = await requestRaw('https://api.minecraftservices.com/minecraft/profile/capes/active', {
    method: 'PUT',
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': 'application/json',
      'Content-Length': String(body.length),
    },
    body,
  });
  if (res.statusCode < 200 || res.statusCode >= 300) {
    throw new Error(`Failed to equip cape (HTTP ${res.statusCode})`);
  }
  return { activeCapeId: capeId };
}

module.exports = {
  validateSkinPng,
  bufferToPngDataUri,
  readLocalSkinFile,
  fetchTextureAsDataUri,
  fetchSkinByUsername,
  uploadSkinBufferToMojang,
  setMojangCape,
};
