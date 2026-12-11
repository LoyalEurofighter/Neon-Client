const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { fetchJson, postJson, postForm } = require('./utils');

// Official Minecraft Launcher public Microsoft OAuth client
const MS_CLIENT_ID = '00000000402b5328';
const MS_REDIRECT_URI = 'https://login.live.com/oauth20_desktop.srf';
const MS_SCOPE = 'service::user.auth.xboxlive.com::MBI_SSL';

function buildMicrosoftAuthUrl() {
  const params = new URLSearchParams({
    client_id: MS_CLIENT_ID,
    response_type: 'code',
    redirect_uri: MS_REDIRECT_URI,
    scope: MS_SCOPE,
    prompt: 'select_account',
  });
  return `https://login.live.com/oauth20_authorize.srf?${params.toString()}`;
}

function formatUuid(raw) {
  const hex = String(raw || '').replace(/-/g, '').trim();
  if (hex.length !== 32) return raw || '';
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

function offlineUuidFor(username) {
  const safe = (username || 'NeonPlayer').trim() || 'NeonPlayer';
  const hex = crypto.createHash('md5').update(`OfflinePlayer:${safe}`).digest('hex');
  return formatUuid(hex);
}

function maskToken(token) {
  if (!token || token.length < 12) return token ? '••••••' : '';
  return `${token.slice(0, 6)}••••${token.slice(-4)}`;
}

async function exchangeMicrosoftCode(code) {
  const res = await postForm('https://login.live.com/oauth20_token.srf', {
    client_id: MS_CLIENT_ID,
    code,
    grant_type: 'authorization_code',
    redirect_uri: MS_REDIRECT_URI,
    scope: MS_SCOPE,
  });
  if (res.statusCode < 200 || res.statusCode >= 300 || !res.json?.access_token) {
    throw new Error(`Microsoft OAuth token exchange failed: ${res.json?.error_description || res.text || res.statusCode}`);
  }
  return res.json;
}

async function refreshMicrosoftToken(refreshToken) {
  const res = await postForm('https://login.live.com/oauth20_token.srf', {
    client_id: MS_CLIENT_ID,
    refresh_token: refreshToken,
    grant_type: 'refresh_token',
    redirect_uri: MS_REDIRECT_URI,
    scope: MS_SCOPE,
  });
  if (res.statusCode < 200 || res.statusCode >= 300 || !res.json?.access_token) {
    throw new Error(`Microsoft token refresh failed: ${res.json?.error_description || res.statusCode}`);
  }
  return res.json;
}

async function authenticateXboxAndMinecraft(msAccessToken, log) {
  if (log) log('Authenticating with Xbox Live...');
  const xbl = await postJson('https://user.auth.xboxlive.com/user/authenticate', {
    Properties: {
      AuthMethod: 'RPS',
      SiteName: 'user.auth.xboxlive.com',
      RpsTicket: msAccessToken,
    },
    RelyingParty: 'http://auth.xboxlive.com',
    TokenType: 'JWT',
  });
  if (xbl.statusCode < 200 || xbl.statusCode >= 300 || !xbl.json?.Token) {
    throw new Error(`Xbox Live auth failed (HTTP ${xbl.statusCode})`);
  }
  const xblToken = xbl.json.Token;
  const uhs = xbl.json.DisplayClaims?.xui?.[0]?.uhs;
  if (!uhs) throw new Error('Xbox Live response missing user hash (uhs).');

  if (log) log('Requesting XSTS Minecraft security token...');
  const xsts = await postJson('https://xsts.auth.xboxlive.com/xsts/authorize', {
    Properties: {
      SandboxId: 'RETAIL',
      UserTokens: [xblToken],
    },
    RelyingParty: 'rp://api.minecraftservices.com/',
    TokenType: 'JWT',
  });

  if (xsts.statusCode === 401 && xsts.json?.XErr) {
    const xerr = Number(xsts.json.XErr);
    if (xerr === 2148916233) {
      throw new Error('This Microsoft account does not have an Xbox profile yet. Sign in once at xbox.com first.');
    }
    if (xerr === 2148916238) {
      throw new Error('This is a child Microsoft account and must be added to a Microsoft Family group first.');
    }
    throw new Error(`Xbox XSTS authorization refused (XErr ${xerr}).`);
  }
  if (xsts.statusCode < 200 || xsts.statusCode >= 300 || !xsts.json?.Token) {
    throw new Error(`XSTS auth failed (HTTP ${xsts.statusCode})`);
  }

  if (log) log('Exchanging XSTS token for Minecraft Services session...');
  const mcAuth = await postJson('https://api.minecraftservices.com/authentication/login_with_xbox', {
    identityToken: `XBL3.0 x=${uhs};${xsts.json.Token}`,
  });
  if (mcAuth.statusCode < 200 || mcAuth.statusCode >= 300 || !mcAuth.json?.access_token) {
    throw new Error(`Minecraft Xbox login failed (HTTP ${mcAuth.statusCode})`);
  }

  const mcAccessToken = mcAuth.json.access_token;
  const expiresIn = Number(mcAuth.json.expires_in || 86400);

  if (log) log('Fetching Minecraft profile & skin...');
  const profile = await fetchMinecraftProfile(mcAccessToken);

  return {
    mcAccessToken,
    expiresAt: Date.now() + expiresIn * 1000,
    profile,
  };
}

async function fetchMinecraftProfile(accessToken) {
  const cleaned = cleanBearerToken(accessToken);
  if (!cleaned) throw new Error('Access token is empty.');
  const profile = await fetchJson('https://api.minecraftservices.com/minecraft/profile', {
    Authorization: `Bearer ${cleaned}`,
  });
  if (!profile || !profile.id || !profile.name) {
    throw new Error('No Minecraft Java Edition profile found on this account/token.');
  }
  const activeSkin = (profile.skins || []).find((s) => s.state === 'ACTIVE') || profile.skins?.[0] || null;
  const activeCape = (profile.capes || []).find((c) => c.state === 'ACTIVE') || null;
  return {
    uuid: formatUuid(profile.id),
    username: profile.name,
    skinUrl: activeSkin?.url || null,
    skinVariant: (activeSkin?.variant || 'CLASSIC').toLowerCase(),
    capes: (profile.capes || []).map((c) => ({
      id: c.id,
      alias: c.alias || 'Cape',
      url: c.url,
      active: c.state === 'ACTIVE',
    })),
    activeCapeId: activeCape?.id || null,
  };
}

function cleanBearerToken(raw) {
  return String(raw || '')
    .trim()
    .replace(/^Bearer\s+/i, '')
    .trim();
}

/**
 * Persistent multi-account manager supporting Microsoft OAuth, User Access Tokens, and Offline accounts.
 */
class AuthManager {
  constructor(userDataDir, safeStorage = null) {
    this.filePath = path.join(userDataDir, 'neon-accounts.json');
    this.safeStorage = safeStorage;
    this.state = { activeAccountId: null, accounts: [] };
    this.load();
  }

  encryptSecret(plain) {
    if (!plain) return '';
    try {
      if (this.safeStorage && this.safeStorage.isEncryptionAvailable()) {
        return `enc:${this.safeStorage.encryptString(plain).toString('base64')}`;
      }
    } catch {
      // fallback on headless/no-keyring Linux
    }
    return `b64:${Buffer.from(plain, 'utf8').toString('base64')}`;
  }

  decryptSecret(stored) {
    if (!stored) return '';
    try {
      if (stored.startsWith('enc:') && this.safeStorage && this.safeStorage.isEncryptionAvailable()) {
        return this.safeStorage.decryptString(Buffer.from(stored.slice(4), 'base64'));
      }
      if (stored.startsWith('b64:')) {
        return Buffer.from(stored.slice(4), 'base64').toString('utf8');
      }
      return stored;
    } catch {
      return '';
    }
  }

  load() {
    try {
      if (fs.existsSync(this.filePath)) {
        const parsed = JSON.parse(fs.readFileSync(this.filePath, 'utf8'));
        if (parsed && Array.isArray(parsed.accounts)) {
          this.state = {
            activeAccountId: parsed.activeAccountId || null,
            accounts: parsed.accounts,
          };
        }
      }
    } catch {
      this.state = { activeAccountId: null, accounts: [] };
    }
  }

  save() {
    fs.mkdirSync(path.dirname(this.filePath), { recursive: true });
    const tmp = `${this.filePath}.tmp`;
    fs.writeFileSync(tmp, JSON.stringify(this.state, null, 2), 'utf8');
    fs.renameSync(tmp, this.filePath);
  }

  toPublicAccount(acc) {
    const token = this.decryptSecret(acc.mcAccessTokenEnc);
    return {
      id: acc.id,
      type: acc.type, // 'microsoft' | 'token' | 'offline'
      username: acc.username,
      uuid: acc.uuid,
      skinUrl: acc.skinUrl || null,
      skinVariant: acc.skinVariant || 'classic',
      localSkinPath: acc.localSkinPath || null,
      capes: acc.capes || [],
      activeCapeId: acc.activeCapeId || null,
      expiresAt: acc.expiresAt || null,
      tokenPreview: acc.type === 'token' ? maskToken(token) : null,
      canEditMojangSkin: acc.type === 'microsoft' || (acc.type === 'token' && Boolean(acc.verifiedMojang)),
      verifiedMojang: Boolean(acc.verifiedMojang),
    };
  }

  listPublic() {
    return {
      activeAccountId: this.state.activeAccountId,
      accounts: this.state.accounts.map((a) => this.toPublicAccount(a)),
    };
  }

  getActiveRaw() {
    if (!this.state.activeAccountId) {
      return this.state.accounts[0] || null;
    }
    return (
      this.state.accounts.find((a) => a.id === this.state.activeAccountId) ||
      this.state.accounts[0] ||
      null
    );
  }

  getActivePublic() {
    const raw = this.getActiveRaw();
    return raw ? this.toPublicAccount(raw) : null;
  }

  getActiveToken() {
    const raw = this.getActiveRaw();
    if (!raw || raw.type === 'offline') return null;
    return this.decryptSecret(raw.mcAccessTokenEnc);
  }

  setActiveAccount(accountId) {
    const exists = this.state.accounts.some((a) => a.id === accountId);
    if (!exists) throw new Error('Account not found.');
    this.state.activeAccountId = accountId;
    this.save();
    return this.listPublic();
  }

  removeAccount(accountId) {
    this.state.accounts = this.state.accounts.filter((a) => a.id !== accountId);
    if (this.state.activeAccountId === accountId) {
      this.state.activeAccountId = this.state.accounts[0]?.id || null;
    }
    this.save();
    return this.listPublic();
  }

  upsertAccount(account) {
    const idx = this.state.accounts.findIndex(
      (a) => a.id === account.id || (a.type === account.type && a.uuid === account.uuid)
    );
    if (idx >= 0) {
      this.state.accounts[idx] = { ...this.state.accounts[idx], ...account };
    } else {
      this.state.accounts.push(account);
    }
    this.state.activeAccountId = account.id;
    this.save();
    return this.toPublicAccount(account);
  }

  updateActiveProfileMeta(patch) {
    const raw = this.getActiveRaw();
    if (!raw) return null;
    Object.assign(raw, patch);
    this.save();
    return this.toPublicAccount(raw);
  }

  /**
   * Opens an Electron OAuth BrowserWindow to sign in with Microsoft, exchanges for Xbox/Minecraft tokens.
   */
  async loginWithMicrosoft(BrowserWindowClass, parentWindow, log) {
    if (log) log('Opening Microsoft sign-in window...');
    const code = await new Promise((resolve, reject) => {
      let settled = false;
      const authWin = new BrowserWindowClass({
        width: 500,
        height: 660,
        parent: parentWindow || undefined,
        modal: false,
        title: 'Sign in with Microsoft — Neon Client',
        backgroundColor: '#0b0c10',
        autoHideMenuBar: true,
        webPreferences: {
          nodeIntegration: false,
          contextIsolation: true,
        },
      });

      const handleUrl = (urlStr) => {
        if (settled || !urlStr || !urlStr.startsWith(MS_REDIRECT_URI)) return;
        const parsed = new URL(urlStr);
        const authCode = parsed.searchParams.get('code');
        const err = parsed.searchParams.get('error');
        const errDesc = parsed.searchParams.get('error_description');
        settled = true;
        authWin.destroy();
        if (authCode) resolve(authCode);
        else reject(new Error(errDesc || err || 'Microsoft login did not return an authorization code.'));
      };

      authWin.webContents.on('will-redirect', (_e, urlStr) => handleUrl(urlStr));
      authWin.webContents.on('did-navigate', (_e, urlStr) => handleUrl(urlStr));
      authWin.on('closed', () => {
        if (!settled) {
          settled = true;
          reject(new Error('Microsoft sign-in window was closed before completing login.'));
        }
      });

      authWin.loadURL(buildMicrosoftAuthUrl());
    });

    if (log) log('Received Microsoft OAuth code, completing token exchange...');
    const msTokens = await exchangeMicrosoftCode(code);
    const { mcAccessToken, expiresAt, profile } = await authenticateXboxAndMinecraft(msTokens.access_token, log);

    const record = {
      id: `ms:${profile.uuid}`,
      type: 'microsoft',
      username: profile.username,
      uuid: profile.uuid,
      skinUrl: profile.skinUrl,
      skinVariant: profile.skinVariant,
      capes: profile.capes,
      activeCapeId: profile.activeCapeId,
      mcAccessTokenEnc: this.encryptSecret(mcAccessToken),
      msRefreshTokenEnc: this.encryptSecret(msTokens.refresh_token || ''),
      expiresAt,
      verifiedMojang: true,
    };

    const pub = this.upsertAccount(record);
    if (log) log(`Signed in with Microsoft as ${pub.username} (${pub.uuid})`);
    return { account: pub, state: this.listPublic() };
  }

  /**
   * Signs in with a user-provided Minecraft access token (Bearer JWT).
   * Validates against Mojang Services API automatically to fetch real username/UUID/skin.
   */
  async loginWithToken({ token, fallbackUsername, fallbackUuid }, log) {
    const cleaned = cleanBearerToken(token);
    if (!cleaned) {
      throw new Error('Please paste a valid Minecraft access token.');
    }

    let profile = null;
    let verifiedMojang = false;
    try {
      if (log) log('Validating user token with Minecraft Services API...');
      profile = await fetchMinecraftProfile(cleaned);
      verifiedMojang = true;
    } catch (err) {
      if (!fallbackUsername || !fallbackUsername.trim()) {
        throw new Error(
          `Token could not be verified with Mojang (${err.message}). If this is a custom/offline session token, also enter a Username.`
        );
      }
      if (log) log(`Mojang profile check skipped (${err.message}); using provided username ${fallbackUsername}.`);
      const safeName = fallbackUsername.trim().replace(/[^a-zA-Z0-9_]/g, '').slice(0, 16) || 'NeonPlayer';
      profile = {
        uuid: fallbackUuid && fallbackUuid.trim() ? formatUuid(fallbackUuid) : offlineUuidFor(safeName),
        username: safeName,
        skinUrl: null,
        skinVariant: 'classic',
        capes: [],
        activeCapeId: null,
      };
    }

    const record = {
      id: `tok:${profile.uuid}`,
      type: 'token',
      username: profile.username,
      uuid: profile.uuid,
      skinUrl: profile.skinUrl,
      skinVariant: profile.skinVariant,
      capes: profile.capes,
      activeCapeId: profile.activeCapeId,
      mcAccessTokenEnc: this.encryptSecret(cleaned),
      msRefreshTokenEnc: '',
      expiresAt: null,
      verifiedMojang,
    };

    const pub = this.upsertAccount(record);
    if (log) log(`Signed in with user token as ${pub.username} (${verifiedMojang ? 'Mojang Verified' : 'Custom Token'})`);
    return { account: pub, state: this.listPublic() };
  }

  addOfflineAccount(username, log) {
    const safeName = String(username || '').trim().replace(/[^a-zA-Z0-9_]/g, '').slice(0, 16);
    if (!safeName) {
      throw new Error('Please enter a valid username (letters, numbers, underscores, max 16 chars).');
    }
    const uuid = offlineUuidFor(safeName);
    const record = {
      id: `off:${safeName.toLowerCase()}`,
      type: 'offline',
      username: safeName,
      uuid,
      skinUrl: null,
      skinVariant: 'classic',
      capes: [],
      activeCapeId: null,
      mcAccessTokenEnc: '',
      msRefreshTokenEnc: '',
      expiresAt: null,
      verifiedMojang: false,
    };
    const pub = this.upsertAccount(record);
    if (log) log(`Added offline/test account: ${pub.username}`);
    return { account: pub, state: this.listPublic() };
  }

  /**
   * Ensures the active account has a fresh Minecraft access token (auto-refreshes Microsoft tokens).
   */
  async resolveLaunchCredentials(log) {
    const raw = this.getActiveRaw();
    if (!raw) return null;

    if (raw.type === 'microsoft') {
      const needsRefresh = !raw.expiresAt || Date.now() > raw.expiresAt - 5 * 60 * 1000;
      const refreshToken = this.decryptSecret(raw.msRefreshTokenEnc);
      if (needsRefresh && refreshToken) {
        if (log) log(`Refreshing Microsoft session for ${raw.username}...`);
        const msTokens = await refreshMicrosoftToken(refreshToken);
        const { mcAccessToken, expiresAt, profile } = await authenticateXboxAndMinecraft(msTokens.access_token, log);
        raw.mcAccessTokenEnc = this.encryptSecret(mcAccessToken);
        if (msTokens.refresh_token) {
          raw.msRefreshTokenEnc = this.encryptSecret(msTokens.refresh_token);
        }
        raw.expiresAt = expiresAt;
        raw.username = profile.username;
        raw.uuid = profile.uuid;
        raw.skinUrl = profile.skinUrl;
        raw.skinVariant = profile.skinVariant;
        raw.capes = profile.capes;
        raw.activeCapeId = profile.activeCapeId;
        this.save();
      }
      return {
        type: 'microsoft',
        username: raw.username,
        uuid: raw.uuid,
        accessToken: this.decryptSecret(raw.mcAccessTokenEnc),
        userType: 'msa',
      };
    }

    if (raw.type === 'token') {
      return {
        type: 'token',
        username: raw.username,
        uuid: raw.uuid,
        accessToken: this.decryptSecret(raw.mcAccessTokenEnc),
        userType: 'msa',
      };
    }

    return {
      type: 'offline',
      username: raw.username,
      uuid: raw.uuid,
      accessToken: '0',
      userType: 'legacy',
    };
  }
}

module.exports = {
  AuthManager,
  buildMicrosoftAuthUrl,
  formatUuid,
  offlineUuidFor,
  cleanBearerToken,
  maskToken,
  fetchMinecraftProfile,
};
