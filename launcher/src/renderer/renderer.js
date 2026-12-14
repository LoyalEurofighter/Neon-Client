/* ============================================================================
   Neon Client Launcher — Renderer Logic (v1.3.0)
   Modrinth App × Neon Liquid Glass UI, In-App Custom Java Runtimes
   (GraalVM 21/25, Zulu, Temurin, Corretto, Liberica), Modpacks,
   Modrinth & CurseForge Browser, Microsoft/Token Auth & Skin Studio
   ============================================================================ */

const api = window.neonLauncher;

const TAB_TITLES = {
  play: 'Home',
  discover: 'Discover',
  versions: 'Library & Modpacks',
  java: 'Java Runtimes',
  account: 'Account & Skin Studio',
  settings: 'Settings',
  console: 'Live Console',
  screenshots: 'Screenshots',
  tools: 'Power Tools & Importers',
};

const state = {
  boot: null,
  releases: [],
  latestRelease: null,
  installed: null,
  auth: { activeAccountId: null, accounts: [] },
  packsState: { activePackId: 'neon-performance', packs: [] },
  activePackContents: { mods: [], shaderpacks: [], resourcepacks: [], datapacks: [] },
  javaRuntimes: [],
  jvmPresets: [],
  systemJavas: [],
  neonProfiles: [],
  pendingModUpdates: [],
  shotsQuery: '',
  shotsTagFilter: '',
  selectedWorldName: '',
  activeSubtab: 'mypacks', // 'mypacks' | 'releases'
  inspectorFolder: 'perf', // 'perf' | 'mods' | 'shaderpacks' | 'resourcepacks' | 'datapacks'
  discoverSource: 'modrinth', // 'modrinth' | 'curseforge'
  discoverType: 'mod', // 'mod' | 'shader' | 'resourcepack' | 'modpack'
  discoverItems: [],
  discoverLoading: false,
  discoverInitialized: false,
  activeSkinDataUri: null,
  stagedSkinFilePath: null,
  stagedSkinDataUri: null,
  stagedSkinVariant: 'classic',
  launcherUpdate: null,
  launcherUpdateReady: false,
  busy: false,
  gameRunning: false,
  logs: [],
};

const $ = (id) => document.getElementById(id);

function formatDownloads(n) {
  if (!n) return '0';
  if (n >= 1_000_000) return `${(n / 1_000_000).toFixed(1)}M`;
  if (n >= 1_000) return `${(n / 1_000).toFixed(1)}K`;
  return String(n);
}

// ---- Global Progress Bar Helpers ----
function showGlobalProgress(label, percent) {
  const pill = $('global-progress');
  if (!pill) return;
  pill.hidden = false;
  if (label !== undefined) $('progress-label').textContent = label;
  if (percent !== undefined) {
    const pct = Math.max(0, Math.min(100, percent));
    $('progress-percent').textContent = `${pct}%`;
    $('progress-fill').style.width = `${pct}%`;
  }
}

function hideGlobalProgressSoon(delayMs = 1300) {
  setTimeout(() => {
    if (!state.busy) {
      const pill = $('global-progress');
      if (pill) pill.hidden = true;
    }
  }, delayMs);
}

// ---- Sidebar Navigation ----
function switchTab(tabName) {
  document.querySelectorAll('.rail-btn[data-tab]').forEach((btn) => {
    const isActive = btn.dataset.tab === tabName;
    btn.classList.toggle('active', isActive);
    btn.setAttribute('aria-selected', String(isActive));
  });

  document.querySelectorAll('.view').forEach((view) => {
    view.classList.toggle('active', view.id === `view-${tabName}`);
  });

  const titleEl = $('topbar-title');
  if (titleEl) {
    titleEl.textContent = TAB_TITLES[tabName] || 'Neon Client';
  }

  if (tabName === 'screenshots') loadScreenshots();
  if (tabName === 'tools') loadToolsView();
  if (tabName === 'console') {
    $('console-dot').hidden = true;
  }
  if (tabName === 'discover' && !state.discoverInitialized) {
    runDiscoverSearch();
  }
}

function switchSubtab(subtabName) {
  state.activeSubtab = subtabName;
  document.querySelectorAll('.subtab-btn').forEach((btn) => {
    btn.classList.toggle('active', btn.dataset.subtab === subtabName);
  });
  document.querySelectorAll('.subview').forEach((v) => {
    v.classList.toggle('active', v.id === `subview-${subtabName}`);
  });
}

function openCreatePackDialog() {
  switchTab('versions');
  switchSubtab('mypacks');
  const box = $('create-pack-box');
  if (box) {
    box.hidden = false;
    $('input-new-pack-name')?.focus();
  }
}

// ---- Toast Notifications ----
function showToast(message, type = 'info') {
  const container = $('toast-container');
  const el = document.createElement('div');
  el.className = `toast ${type}`;
  el.textContent = message;
  container.appendChild(el);
  setTimeout(() => {
    el.style.opacity = '0';
    el.style.transform = 'translate3d(0, 8px, 0)';
    el.style.transition = 'opacity 200ms ease, transform 200ms ease';
    setTimeout(() => el.remove(), 220);
  }, 3400);
}

// ---- Console Logging ----
function appendLog({ ts, level, message }) {
  state.logs.push(`[${ts}] ${message}`);
  if (state.logs.length > 800) state.logs.shift();

  const out = $('console-output');
  const line = document.createElement('div');
  line.className = `log-line ${level || 'info'}`;

  const tsSpan = document.createElement('span');
  tsSpan.className = 'log-ts';
  tsSpan.textContent = ts;

  const msgSpan = document.createElement('span');
  msgSpan.textContent = message;

  line.append(tsSpan, msgSpan);
  out.appendChild(line);
  out.scrollTop = out.scrollHeight;

  const consoleView = $('view-console');
  if (!consoleView.classList.contains('active')) {
    $('console-dot').hidden = false;
  }
}

// ---- Pixel-Crisp Minecraft Skin Renderer ----
function drawHeadAvatar(canvas, img) {
  if (!canvas) return;
  const ctx = canvas.getContext('2d');
  ctx.imageSmoothingEnabled = false;
  ctx.clearRect(0, 0, canvas.width, canvas.height);

  if (!img) {
    const w = canvas.width;
    const h = canvas.height;
    ctx.fillStyle = '#252936';
    ctx.fillRect(0, 0, w, h);
    ctx.fillStyle = '#ff3344';
    ctx.fillRect(Math.round(w * 0.22), Math.round(h * 0.39), Math.round(w * 0.22), Math.round(h * 0.16));
    ctx.fillRect(Math.round(w * 0.56), Math.round(h * 0.39), Math.round(w * 0.22), Math.round(h * 0.16));
    return;
  }
  ctx.drawImage(img, 8, 8, 8, 8, 0, 0, canvas.width, canvas.height);
  ctx.drawImage(img, 40, 8, 8, 8, 0, 0, canvas.width, canvas.height);
}

function renderSkinCanvases(dataUri, variant) {
  const frontCanvas = $('skin-canvas-front');
  const backCanvas = $('skin-canvas-back');
  const playAvatar = $('play-avatar-canvas');
  const railAvatar = $('rail-avatar-canvas');

  if (!dataUri) {
    drawPlaceholderBody(frontCanvas);
    drawPlaceholderBody(backCanvas);
    drawHeadAvatar(playAvatar, null);
    drawHeadAvatar(railAvatar, null);
    return;
  }

  const img = new Image();
  img.onload = () => {
    const isModern = img.height >= 64;
    const armW = variant === 'slim' ? 3 : 4;
    const scale = 8;
    drawBodyView(frontCanvas, img, scale, armW, isModern, false);
    drawBodyView(backCanvas, img, scale, armW, isModern, true);
    drawHeadAvatar(playAvatar, img);
    drawHeadAvatar(railAvatar, img);
  };
  img.src = dataUri;
}

function drawPlaceholderBody(canvas) {
  if (!canvas) return;
  const ctx = canvas.getContext('2d');
  ctx.imageSmoothingEnabled = false;
  ctx.clearRect(0, 0, canvas.width, canvas.height);
  const s = 8;
  ctx.fillStyle = 'rgba(255, 255, 255, 0.14)';
  ctx.fillRect(4 * s, 0, 8 * s, 8 * s);
  ctx.fillStyle = 'rgba(255, 51, 68, 0.45)';
  ctx.fillRect(5 * s, 3 * s, 2 * s, 1 * s);
  ctx.fillRect(9 * s, 3 * s, 2 * s, 1 * s);
  ctx.fillStyle = 'rgba(255, 255, 255, 0.1)';
  ctx.fillRect(4 * s, 8 * s, 8 * s, 12 * s);
  ctx.fillRect(0, 8 * s, 4 * s, 12 * s);
  ctx.fillRect(12 * s, 8 * s, 4 * s, 12 * s);
  ctx.fillStyle = 'rgba(255, 255, 255, 0.08)';
  ctx.fillRect(4 * s, 20 * s, 4 * s, 12 * s);
  ctx.fillRect(8 * s, 20 * s, 4 * s, 12 * s);
}

function drawBodyView(canvas, img, s, armW, isModern, isBack) {
  if (!canvas) return;
  const ctx = canvas.getContext('2d');
  ctx.imageSmoothingEnabled = false;
  ctx.clearRect(0, 0, canvas.width, canvas.height);

  const armOffsetX = 4 - armW;
  const drawPart = (sx, sy, sw, sh, dx, dy) => {
    ctx.drawImage(img, sx, sy, sw, sh, dx * s, dy * s, sw * s, sh * s);
  };

  if (!isBack) {
    drawPart(8, 8, 8, 8, 4, 0);
    drawPart(20, 20, 8, 12, 4, 8);
    drawPart(44, 20, armW, 12, armOffsetX, 8);
    drawPart(isModern ? 36 : 44, isModern ? 52 : 20, armW, 12, 12, 8);
    drawPart(4, 20, 4, 12, 4, 20);
    drawPart(isModern ? 20 : 4, isModern ? 52 : 20, 4, 12, 8, 20);

    drawPart(40, 8, 8, 8, 4, 0);
    if (isModern) {
      drawPart(20, 36, 8, 12, 4, 8);
      drawPart(44, 36, armW, 12, armOffsetX, 8);
      drawPart(52, 52, armW, 12, 12, 8);
      drawPart(4, 36, 4, 12, 4, 20);
      drawPart(4, 52, 4, 12, 8, 20);
    }
  } else {
    drawPart(24, 8, 8, 8, 4, 0);
    drawPart(32, 20, 8, 12, 4, 8);
    const armBackSrcX = 44 + armW + 4;
    const leftArmBackSrcX = 36 + armW + 4;
    drawPart(isModern ? leftArmBackSrcX : armBackSrcX, isModern ? 52 : 20, armW, 12, armOffsetX, 8);
    drawPart(armBackSrcX, 20, armW, 12, 12, 8);
    drawPart(isModern ? 28 : 12, isModern ? 52 : 20, 4, 12, 4, 20);
    drawPart(12, 20, 4, 12, 8, 20);

    drawPart(56, 8, 8, 8, 4, 0);
    if (isModern) {
      drawPart(32, 36, 8, 12, 4, 8);
      drawPart(52 + armW + 4, 52, armW, 12, armOffsetX, 8);
      drawPart(44 + armW + 4, 36, armW, 12, 12, 8);
      drawPart(12, 52, 4, 12, 4, 20);
      drawPart(12, 36, 4, 12, 8, 20);
    }
  }
}

// ---- Safe Release Notes Renderer ----
function renderReleaseNotes(release) {
  const container = $('release-notes-body');
  container.textContent = '';

  if (!release) {
    const p = document.createElement('p');
    p.className = 'muted';
    p.textContent = 'No release notes available yet.';
    container.appendChild(p);
    return;
  }

  const h3 = document.createElement('h3');
  h3.textContent = `${release.name || release.tag} (${release.tag})`;
  container.appendChild(h3);

  const rawLines = (release.body || '').split(/\r?\n/);
  const ul = document.createElement('ul');

  for (const raw of rawLines) {
    const line = raw.trim();
    if (!line || line.startsWith('##') || line.startsWith('>')) continue;
    const cleaned = line.replace(/^[-*]\s+/, '');
    const li = document.createElement('li');
    appendFormattedInline(li, cleaned);
    ul.appendChild(li);
  }

  if (ul.childElementCount > 0) {
    container.appendChild(ul);
  } else {
    const p = document.createElement('p');
    p.className = 'muted';
    p.textContent = 'Latest Neon-Client build for Minecraft 1.21.11 (Fabric).';
    container.appendChild(p);
  }
}

function appendFormattedInline(parent, text) {
  const regex = /(\*\*[^*]+\*\*|`[^`]+`)/g;
  let lastIdx = 0;
  let match;
  while ((match = regex.exec(text)) !== null) {
    if (match.index > lastIdx) {
      parent.appendChild(document.createTextNode(text.slice(lastIdx, match.index)));
    }
    const token = match[0];
    if (token.startsWith('**')) {
      const strong = document.createElement('strong');
      strong.textContent = token.slice(2, -2);
      parent.appendChild(strong);
    } else if (token.startsWith('`')) {
      const code = document.createElement('code');
      code.textContent = token.slice(1, -1);
      parent.appendChild(code);
    }
    lastIdx = regex.lastIndex;
  }
  if (lastIdx < text.length) {
    parent.appendChild(document.createTextNode(text.slice(lastIdx)));
  }
}

function getActiveAccount() {
  const list = state.auth?.accounts || [];
  if (!list.length) return null;
  return list.find((a) => a.id === state.auth.activeAccountId) || list[0];
}

function getActivePack() {
  const packs = state.packsState?.packs || [];
  if (!packs.length) return null;
  return packs.find((p) => p.id === state.packsState.activePackId) || packs[0];
}

function getActiveJavaSummary() {
  const managed = (state.javaRuntimes || []).find((r) => r.active);
  if (managed) {
    return { shortLabel: managed.name, longLabel: `Active: ${managed.name}` };
  }
  const customPath = (state.boot?.config?.javaPath || '').trim();
  if (customPath) {
    return { shortLabel: 'Custom Java', longLabel: `Active: Custom (${customPath})` };
  }
  const sysJava = state.boot?.javaInfo;
  if (sysJava?.major) {
    return { shortLabel: `System Java ${sysJava.major}`, longLabel: `Active: System Java ${sysJava.major} (Auto)` };
  }
  return { shortLabel: 'Download Java 21+', longLabel: 'Active: Auto-Detect (None found)' };
}

// ---- Sync UI from State ----
function renderAll() {
  if (!state.boot) return;
  renderServers();
  applyAppearanceFromConfig();
  const { config, mcVersion, launcherVersion, platform, totalRamGb, javaInfo, installs, companionsMeta } = state.boot;
  const activeAcc = getActiveAccount();
  const activePack = getActivePack();
  const javaSummary = getActiveJavaSummary();

  $('launcher-version-tag').textContent = `v${launcherVersion}`;
  $('platform-meta').textContent = `${platform === 'win32' ? 'Windows' : 'Linux'} · x64`;
  $('java-detected-meta').textContent = javaSummary.shortLabel;

  // Play Account Chip
  const playName = $('play-account-name');
  const playBadge = $('play-account-badge');
  playBadge.classList.remove('token', 'offline');
  if (activeAcc) {
    playName.textContent = activeAcc.username;
    if (activeAcc.type === 'microsoft') {
      playBadge.textContent = 'MICROSOFT';
    } else if (activeAcc.type === 'token') {
      playBadge.textContent = 'TOKEN';
      playBadge.classList.add('token');
    } else {
      playBadge.textContent = 'OFFLINE';
      playBadge.classList.add('offline');
    }
  } else {
    playName.textContent = 'Sign in / Account';
    playBadge.textContent = 'SIGN IN';
    playBadge.classList.add('offline');
  }

  // Play Java Runtime Chip
  $('play-java-text').textContent = `☕ ${javaSummary.shortLabel}`;

  // Launch mode visibility in Settings
  const isDirect = config.launchMode === 'direct';
  $('username-setting-block').style.display = isDirect ? 'flex' : 'none';

  // Installed version + Topbar status pill
  const installedTag = state.installed?.installedTag || null;
  const led = $('mod-status-led');
  const statusText = $('mod-status-text');
  led.classList.remove('ok', 'update');

  if (state.latestRelease) {
    if (!installedTag) {
      led.classList.add('update');
      statusText.textContent = `Ready · ${state.latestRelease.tag}`;
    } else if (installedTag !== state.latestRelease.tag && config.selectedVersion === 'latest') {
      led.classList.add('update');
      statusText.textContent = `Update: ${installedTag} → ${state.latestRelease.tag}`;
    } else {
      led.classList.add('ok');
      statusText.textContent = `Neon ${installedTag} · Up to date`;
    }
  } else {
    statusText.textContent = installedTag ? `Installed · ${installedTag}` : 'Checking releases...';
  }

  // Play Active Modpack selector
  const packSel = $('play-pack-select');
  packSel.textContent = '';
  for (const p of state.packsState.packs || []) {
    const opt = document.createElement('option');
    opt.value = p.id;
    opt.textContent = `${p.name} (${p.mcVersion || mcVersion})`;
    packSel.appendChild(opt);
  }
  if (activePack) packSel.value = activePack.id;

  // Play version dropdown
  const sel = $('play-version-select');
  sel.textContent = '';
  const latestOpt = document.createElement('option');
  latestOpt.value = 'latest';
  latestOpt.textContent = state.latestRelease
    ? `Latest (${state.latestRelease.tag} · Auto)`
    : 'Latest Release (Auto)';
  sel.appendChild(latestOpt);
  for (const rel of state.releases) {
    const opt = document.createElement('option');
    opt.value = rel.tag;
    opt.textContent = `${rel.tag}${rel.jarAsset ? '' : ' (building...)'}`;
    sel.appendChild(opt);
  }
  sel.value = config.selectedVersion || 'latest';

  // Hero banner active pack details
  const counts = activePack?.counts || { mods: 0, shaders: 0, resourcepacks: 0 };
  const enabledPerfCount = Object.keys(companionsMeta || {}).filter(
    (k) => companionsMeta[k].required || Boolean(config.companions?.[k])
  ).length;
  $('play-pack-card-title').textContent = activePack?.name || 'Neon Performance Pack';
  $('play-pack-card-sub').textContent = activePack?.usePerformanceBase
    ? `${enabledPerfCount} Neon Performance mods · ${counts.mods} mods · ${counts.shaders} shaders · ${counts.resourcepacks} RP`
    : `${activePack?.description || 'Custom Fabric modpack'} · ${counts.mods} mods · ${counts.shaders} shaders · ${counts.resourcepacks} RP`;

  // Play button state
  const launchBtn = $('btn-launch');
  const killBtn = $('btn-kill-game');
  if (state.gameRunning) {
    launchBtn.disabled = true;
    $('btn-launch-label').textContent = 'RUNNING';
    $('btn-launch-sub').textContent = 'Open Console for live log';
    killBtn.hidden = false;
  } else if (state.busy) {
    launchBtn.disabled = true;
    $('btn-launch-label').textContent = 'WORKING';
    $('btn-launch-sub').textContent = 'Syncing files...';
    killBtn.hidden = true;
  } else {
    launchBtn.disabled = false;
    $('btn-launch-label').textContent = installedTag ? 'PLAY' : 'INSTALL & PLAY';
    $('btn-launch-sub').textContent = `MC ${activePack?.mcVersion || mcVersion} · ${config.ramGb} GB · ${javaSummary.shortLabel}`;
    killBtn.hidden = true;
  }

  // Settings form
  $('setting-launch-mode').value = config.launchMode;
  $('setting-username').value = config.username || 'NeonPlayer';
  $('setting-mc-dir').value = config.minecraftDir || '';
  $('setting-cf-key').value = config.curseforgeApiKey || '';

  const installsSel = $('setting-detected-installs');
  installsSel.textContent = '';
  for (const inst of installs || []) {
    const opt = document.createElement('option');
    opt.value = inst.path;
    opt.textContent = inst.label;
    installsSel.appendChild(opt);
  }
  if ([...installsSel.options].some((o) => o.value === config.minecraftDir)) {
    installsSel.value = config.minecraftDir;
  }

  const ramSlider = $('setting-ram-slider');
  ramSlider.max = String(Math.min(16, Math.max(4, totalRamGb)));
  ramSlider.value = String(config.ramGb);
  $('setting-ram-value').textContent = `${config.ramGb} GB`;
  $('setting-jvm-args').value = config.jvmArgs || '';
  $('setting-java-path').value = config.javaPath || (javaInfo ? javaInfo.path : '');

  $('toggle-auto-update-mod').checked = Boolean(config.autoUpdateMod);
  $('toggle-auto-check-launcher').checked = Boolean(config.autoCheckLauncherUpdates);
  $('toggle-close-on-launch').checked = Boolean(config.closeOnLaunch);

  renderHomeInstances();
  renderMyPacksAndInspector();
  renderDiscoverHeader();
  renderVersionsList();
  renderJavaView();
  renderAccountsAndSkinPanel();
  renderReleaseNotes(state.latestRelease);
}

// ---- Home: Modrinth-Style "Jump back in" Instance Cards ----
function renderHomeInstances() {
  const grid = $('home-instances-grid');
  if (!grid) return;
  grid.textContent = '';

  const packs = state.packsState?.packs || [];
  const activePack = getActivePack();
  const defaultMc = state.boot?.mcVersion || '1.21.11';

  for (const pack of packs) {
    const isActive = Boolean(activePack && activePack.id === pack.id);
    const counts = pack.counts || { mods: 0, shaders: 0, resourcepacks: 0 };

    const card = document.createElement('div');
    card.className = `instance-card${isActive ? ' active' : ''}`;
    card.addEventListener('click', () => handleSelectPack(pack.id));

    const top = document.createElement('div');
    top.className = 'instance-card-top';

    const iconBox = document.createElement('div');
    iconBox.className = 'instance-icon-box';

    const img = document.createElement('img');
    img.src = '../../assets/icon.png';
    img.alt = '';

    const playOverlay = document.createElement('div');
    playOverlay.className = 'instance-play-overlay';
    playOverlay.title = `Launch ${pack.name}`;
    playOverlay.innerHTML = '<svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor"><polygon points="6 4 20 12 6 20 6 4"/></svg>';
    playOverlay.addEventListener('click', async (e) => {
      e.stopPropagation();
      if (state.busy || state.gameRunning) return;
      if (!isActive) {
        await handleSelectPack(pack.id);
      }
      handleLaunch();
    });

    iconBox.append(img, playOverlay);

    const meta = document.createElement('div');
    meta.className = 'instance-meta';

    const title = document.createElement('div');
    title.className = 'instance-title';
    title.textContent = pack.name;
    title.title = pack.name;

    const sub = document.createElement('div');
    sub.className = 'instance-sub';
    sub.textContent = `Fabric ${pack.mcVersion || defaultMc} · ${(pack.source || 'custom').toUpperCase()}`;

    meta.append(title, sub);
    top.append(iconBox, meta);

    const stats = document.createElement('div');
    stats.className = 'instance-stats-row';

    const countSpan = document.createElement('span');
    countSpan.textContent = `${counts.mods} mods · ${counts.shaders} shaders · ${counts.resourcepacks} RP`;

    const badge = document.createElement('span');
    badge.className = `pill-tag${isActive ? ' emerald' : ''}`;
    badge.textContent = isActive ? 'ACTIVE' : 'SELECT';

    stats.append(countSpan, badge);
    card.append(top, stats);
    grid.appendChild(card);
  }
}

// ---- Java Runtimes View (GraalVM 21/25, Zulu, Temurin, Corretto, Liberica) ----
function renderJavaView() {
  const grid = $('java-runtimes-grid');
  const presetsRow = $('jvm-presets-row');
  if (!grid || !presetsRow) return;

  const summary = getActiveJavaSummary();
  $('java-active-chip').textContent = summary.longLabel;

  grid.textContent = '';
  for (const rt of state.javaRuntimes || []) {
    const card = document.createElement('div');
    card.className = `java-card${rt.active ? ' active' : ''}`;

    const top = document.createElement('div');

    const header = document.createElement('div');
    header.className = 'java-card-header';

    const nameEl = document.createElement('span');
    nameEl.className = 'java-card-name';
    nameEl.textContent = rt.name;

    const badge = document.createElement('span');
    badge.className = `pill-tag${
      rt.badgeTone === 'emerald' ? ' emerald' : rt.badgeTone === 'crimson' ? ' crimson' : ''
    }`;
    badge.textContent = rt.badge || `JAVA ${rt.major}`;

    header.append(nameEl, badge);

    const desc = document.createElement('div');
    desc.className = 'java-card-desc';
    desc.textContent = rt.description;

    const meta = document.createElement('div');
    meta.className = 'java-card-meta';
    meta.textContent = rt.installed
      ? `Installed (${rt.installedVersion || `Java ${rt.major}`}) · ${rt.javaPath}`
      : `${rt.vendor} · Java ${rt.major} · Official Direct Download`;
    meta.title = meta.textContent;

    top.append(header, desc, meta);

    const footer = document.createElement('div');
    footer.className = 'java-card-footer';

    if (!rt.installed) {
      const dlBtn = document.createElement('button');
      dlBtn.className = 'glass-pill-btn glass-pill-sm glass-pill-emerald';
      dlBtn.textContent = 'Download & Use';
      dlBtn.disabled = state.busy;
      dlBtn.addEventListener('click', () => handleInstallJavaRuntime(rt, dlBtn));
      footer.appendChild(dlBtn);
    } else {
      const useBtn = document.createElement('button');
      useBtn.className = `glass-pill-btn glass-pill-sm${rt.active ? ' glass-pill-emerald' : ''}`;
      useBtn.textContent = rt.active ? 'Active ✓' : 'Use Runtime';
      useBtn.disabled = rt.active || state.busy;
      useBtn.addEventListener('click', () => handleUseJavaRuntime(rt));
      footer.appendChild(useBtn);

      const rmBtn = document.createElement('button');
      rmBtn.className = 'glass-pill-btn glass-pill-sm';
      rmBtn.textContent = '×';
      rmBtn.title = `Remove ${rt.name}`;
      rmBtn.disabled = state.busy;
      rmBtn.addEventListener('click', () => handleRemoveJavaRuntime(rt));
      footer.appendChild(rmBtn);
    }

    card.append(top, footer);
    grid.appendChild(card);
  }

  // JVM Flag Presets
  const currentArgs = (state.boot?.config?.jvmArgs || '').trim();
  let matchedLabel = 'Custom JVM Flags';
  presetsRow.textContent = '';

  for (const preset of state.jvmPresets || []) {
    const isMatch = currentArgs === preset.args.trim();
    if (isMatch) matchedLabel = preset.label;

    const btn = document.createElement('button');
    btn.className = `glass-pill-btn glass-pill-sm${isMatch ? ' glass-pill-emerald' : ''}`;
    btn.textContent = preset.label;
    btn.title = preset.args;
    btn.addEventListener('click', async () => {
      await patchConfig({ jvmArgs: preset.args });
      showToast(`Applied JVM preset: ${preset.label}`, 'success');
    });
    presetsRow.appendChild(btn);
  }
  $('jvm-current-preview').textContent = matchedLabel;

  const sysList = $('system-javas-list');
  const sysCount = $('system-javas-count');
  if (sysList && sysCount) {
    const sysJavas = state.systemJavas || [];
    const activePath = state.boot?.config?.javaPath || '';
    sysCount.textContent = `${sysJavas.length} found`;
    sysList.textContent = '';
    if (!sysJavas.length) {
      const p = document.createElement('span');
      p.className = 'section-desc';
      p.textContent = 'No system Javas cached yet — click Rescan System Javas.';
      sysList.appendChild(p);
    } else {
      for (const j of sysJavas) {
        const isUse = activePath && activePath === j.path;
        const btn = document.createElement('button');
        btn.className = `glass-pill-btn glass-pill-sm${isUse ? ' glass-pill-emerald' : ''}`;
        btn.textContent = `Java ${j.major}${isUse ? ' ✓' : ''}`;
        btn.title = j.path;
        btn.addEventListener('click', async () => {
          await patchConfig({ javaPath: j.path });
          showToast(`Switched Java to ${j.path} (Java ${j.major})`, 'success');
        });
        sysList.appendChild(btn);
      }
    }
  }
}

async function handleInstallJavaRuntime(rt, btnEl) {
  if (state.busy) return;
  state.busy = true;
  if (btnEl) {
    btnEl.disabled = true;
    btnEl.textContent = 'Downloading...';
  }
  showGlobalProgress(`Downloading ${rt.name}...`, 4);
  renderAll();

  try {
    const res = await api.installJavaRuntime({
      runtimeId: rt.id,
      activate: true,
      applyFlags: true,
    });
    state.boot.config = res.config;
    state.javaRuntimes = res.javaRuntimes || [];
    showToast(`${rt.name} installed & activated with tuned GC flags!`, 'success');
  } catch (err) {
    showToast(err.message || `Failed to download ${rt.name}`, 'error');
  } finally {
    state.busy = false;
    hideGlobalProgressSoon(1400);
    renderAll();
  }
}

async function handleUseJavaRuntime(rt) {
  if (state.busy) return;
  try {
    const res = await api.useJavaRuntime({ runtimeId: rt.id, applyFlags: true });
    state.boot.config = res.config;
    state.javaRuntimes = res.javaRuntimes || [];
    showToast(`Switched active runtime to ${rt.name}!`, 'success');
    renderAll();
  } catch (err) {
    showToast(err.message || 'Could not switch Java runtime', 'error');
  }
}

async function handleRemoveJavaRuntime(rt) {
  if (state.busy) return;
  try {
    const res = await api.removeJavaRuntime(rt.id);
    state.boot.config = res.config;
    state.javaRuntimes = res.javaRuntimes || [];
    showToast(`Removed ${rt.name}.`, 'info');
    renderAll();
  } catch (err) {
    showToast(err.message || 'Could not remove runtime', 'error');
  }
}

// ---- My Modpacks & Pack Inspector ----
function renderMyPacksAndInspector() {
  const packs = state.packsState?.packs || [];
  const activePack = getActivePack();
  const listEl = $('my-packs-list');
  listEl.textContent = '';

  for (const pack of packs) {
    const isActive = activePack && activePack.id === pack.id;
    const row = document.createElement('div');
    row.className = `pack-card-row${isActive ? ' active' : ''}`;

    const info = document.createElement('div');
    info.className = 'pack-mod-info';

    const nameRow = document.createElement('div');
    nameRow.className = 'pack-mod-name-row';

    const name = document.createElement('span');
    name.className = 'pack-mod-name';
    name.textContent = pack.name;
    nameRow.appendChild(name);

    const srcTag = document.createElement('span');
    srcTag.className = `pill-tag${
      pack.source === 'modrinth' ? ' emerald' : pack.source === 'curseforge' ? ' orange' : pack.source === 'builtin' ? ' crimson' : ''
    }`;
    srcTag.textContent = (pack.source || 'custom').toUpperCase();
    nameRow.appendChild(srcTag);

    const desc = document.createElement('div');
    desc.className = 'pack-mod-desc';
    const c = pack.counts || { mods: 0, shaders: 0, resourcepacks: 0, datapacks: 0 };
    desc.textContent = `MC ${pack.mcVersion || '1.21.11'} · ${c.mods} mods · ${c.shaders} shaders · ${c.resourcepacks} RP · ${c.datapacks || 0} DP`;

    info.append(nameRow, desc);

    const actions = document.createElement('div');
    actions.className = 'pack-card-actions';

    const useBtn = document.createElement('button');
    useBtn.className = `glass-pill-btn glass-pill-sm${isActive ? ' glass-pill-emerald' : ''}`;
    useBtn.textContent = isActive ? 'Active' : 'Use';
    useBtn.disabled = isActive;
    useBtn.addEventListener('click', () => handleSelectPack(pack.id));
    actions.appendChild(useBtn);

    if (pack.source !== 'builtin') {
      const delBtn = document.createElement('button');
      delBtn.className = 'glass-pill-btn glass-pill-sm';
      delBtn.textContent = '×';
      delBtn.title = 'Delete custom modpack';
      delBtn.addEventListener('click', async () => {
        const res = await api.deletePack(pack.id);
        state.packsState = res.packs;
        state.activePackContents = res.activePackContents;
        state.installed = res.installedState;
        showToast(`Deleted modpack "${pack.name}".`, 'info');
        renderAll();
      });
      actions.appendChild(delBtn);
    }

    row.append(info, actions);
    listEl.appendChild(row);
  }

  // Pack Inspector header & counts
  const c = state.activePackContents || { mods: [], shaderpacks: [], resourcepacks: [], datapacks: [] };
  $('inspector-pack-title').textContent = (activePack?.name || 'ACTIVE PACK').toUpperCase();
  $('pill-folder-mods').textContent = `Mods (${(c.mods || []).length})`;
  $('pill-folder-shaders').textContent = `Shaders (${(c.shaderpacks || []).length})`;
  $('pill-folder-rp').textContent = `Resource Packs (${(c.resourcepacks || []).length})`;
  const dpPill = $('pill-folder-datapacks');
  if (dpPill) dpPill.textContent = `Datapacks (${(c.datapacks || []).length})`;

  document.querySelectorAll('[data-folder]').forEach((btn) => {
    btn.classList.toggle('active', btn.dataset.folder === state.inspectorFolder);
  });

  renderModUpdatesBanner();

  const bulkBar = $('pack-bulk-actions');
  if (bulkBar) {
    const folderItems = c[state.inspectorFolder] || [];
    bulkBar.hidden = state.inspectorFolder === 'perf' || folderItems.length === 0;
  }

  const insp = $('pack-inspector-list');
  insp.textContent = '';

  if (state.inspectorFolder === 'perf') {
    // Master toggle for using the Neon Performance Base on the active pack
    if (activePack) {
      const masterRow = document.createElement('div');
      masterRow.className = `pack-card-row${activePack.usePerformanceBase ? ' active' : ''}`;

      const masterInfo = document.createElement('div');
      masterInfo.className = 'pack-mod-info';
      const mTitle = document.createElement('span');
      mTitle.className = 'pack-mod-name';
      mTitle.textContent = 'Include Neon Performance Base in this Modpack';
      const mDesc = document.createElement('div');
      mDesc.className = 'pack-mod-desc';
      mDesc.textContent = 'Auto-sync the enabled Fabric optimization mods below whenever this modpack launches.';
      masterInfo.append(mTitle, mDesc);

      const mSw = document.createElement('label');
      mSw.className = 'neon-switch';
      const mInput = document.createElement('input');
      mInput.type = 'checkbox';
      mInput.checked = Boolean(activePack.usePerformanceBase);
      mInput.addEventListener('change', async (e) => {
        const res = await api.updatePack(activePack.id, { usePerformanceBase: e.target.checked });
        state.packsState = res.packs;
        renderAll();
      });
      const mTrack = document.createElement('span');
      mTrack.className = 'neon-switch-track';
      mTrack.appendChild(document.createElement('span')).className = 'neon-switch-knob';
      mSw.append(mInput, mTrack);

      masterRow.append(masterInfo, mSw);
      insp.appendChild(masterRow);

      // Per-pack toggle for auto-updating Modrinth mods on every launch (#66)
      const autoRow = document.createElement('div');
      autoRow.className = `pack-card-row${activePack.autoUpdateMods !== false ? ' active' : ''}`;
      const autoInfo = document.createElement('div');
      autoInfo.className = 'pack-mod-info';
      const aTitle = document.createElement('span');
      aTitle.className = 'pack-mod-name';
      aTitle.textContent = 'Auto-Update Modpack Mods on Every Launch';
      const aDesc = document.createElement('div');
      aDesc.className = 'pack-mod-desc';
      aDesc.textContent = 'Check & apply Modrinth updates for all mods in this pack before Minecraft starts.';
      autoInfo.append(aTitle, aDesc);

      const aSw = document.createElement('label');
      aSw.className = 'neon-switch';
      const aInput = document.createElement('input');
      aInput.type = 'checkbox';
      aInput.checked = activePack.autoUpdateMods !== false;
      aInput.addEventListener('change', async (e) => {
        const res = await api.updatePack(activePack.id, { autoUpdateMods: e.target.checked });
        state.packsState = res.packs;
        renderAll();
      });
      const aTrack = document.createElement('span');
      aTrack.className = 'neon-switch-track';
      aTrack.appendChild(document.createElement('span')).className = 'neon-switch-knob';
      aSw.append(aInput, aTrack);

      autoRow.append(autoInfo, aSw);
      insp.appendChild(autoRow);
    }

    const meta = state.boot?.companionsMeta || {};
    const config = state.boot?.config || {};
    const installedCompanions = state.installed?.companions || {};

    for (const [key, spec] of Object.entries(meta)) {
      const row = document.createElement('div');
      row.className = 'pack-mod-row';

      const info = document.createElement('div');
      info.className = 'pack-mod-info';

      const nameRow = document.createElement('div');
      nameRow.className = 'pack-mod-name-row';

      const nameEl = document.createElement('span');
      nameEl.className = 'pack-mod-name';
      nameEl.textContent = spec.name;
      nameRow.appendChild(nameEl);

      const catTag = document.createElement('span');
      catTag.className = 'pill-tag';
      catTag.textContent = spec.category || 'Mod';
      nameRow.appendChild(catTag);

      if (spec.required) {
        const reqTag = document.createElement('span');
        reqTag.className = 'pill-tag crimson';
        reqTag.textContent = 'REQUIRED';
        nameRow.appendChild(reqTag);
      } else if (installedCompanions[key]?.filename) {
        const instTag = document.createElement('span');
        instTag.className = 'pill-tag emerald';
        instTag.textContent = 'SYNCED';
        nameRow.appendChild(instTag);
      }

      const desc = document.createElement('div');
      desc.className = 'pack-mod-desc';
      desc.textContent = spec.summary || '';
      info.append(nameRow, desc);

      const sw = document.createElement('label');
      sw.className = 'neon-switch';
      const input = document.createElement('input');
      input.type = 'checkbox';
      input.checked = spec.required || Boolean(config.companions?.[key]);
      input.disabled = Boolean(spec.required);
      input.addEventListener('change', (e) => {
        patchConfig({ companions: { [key]: e.target.checked } });
      });

      const track = document.createElement('span');
      track.className = 'neon-switch-track';
      const knob = document.createElement('span');
      knob.className = 'neon-switch-knob';
      track.appendChild(knob);
      sw.append(input, track);

      row.append(info, sw);
      insp.appendChild(row);
    }
    return;
  }

  const files = c[state.inspectorFolder] || [];
  if (files.length === 0) {
    const empty = document.createElement('div');
    empty.className = 'empty-state';
    empty.textContent = `No files installed in ${state.inspectorFolder}/ yet. Click "+ Add File" or "+ Browse" to add content!`;
    insp.appendChild(empty);
    return;
  }

  for (const file of files) {
    const row = document.createElement('div');
    row.className = 'pack-mod-row';

    const info = document.createElement('div');
    info.className = 'pack-mod-info';

    const nameEl = document.createElement('span');
    nameEl.className = `pack-mod-name${file.enabled ? '' : ' file-disabled'}`;
    nameEl.textContent = file.displayName;

    const desc = document.createElement('div');
    desc.className = 'pack-mod-desc';
    const sizeKb = file.size >= 1024 * 1024 ? `${(file.size / (1024 * 1024)).toFixed(2)} MB` : `${Math.max(1, Math.round(file.size / 1024))} KB`;
    desc.textContent = `${file.subDir}/ · ${sizeKb}${file.enabled ? '' : ' · Disabled'}`;
    info.append(nameEl, desc);

    const actions = document.createElement('div');
    actions.className = 'pack-card-actions';

    const sw = document.createElement('label');
    sw.className = 'neon-switch';
    const input = document.createElement('input');
    input.type = 'checkbox';
    input.checked = file.enabled;
    input.addEventListener('change', async () => {
      const res = await api.togglePackFile(file.subDir, file.filename);
      state.activePackContents = res.activePackContents;
      state.packsState = res.packs;
      renderAll();
    });
    const track = document.createElement('span');
    track.className = 'neon-switch-track';
    track.appendChild(document.createElement('span')).className = 'neon-switch-knob';
    sw.append(input, track);

    const delBtn = document.createElement('button');
    delBtn.className = 'glass-pill-btn glass-pill-sm';
    delBtn.textContent = '×';
    delBtn.title = 'Remove file';
    delBtn.addEventListener('click', async () => {
      const res = await api.removePackFile(file.subDir, file.filename);
      state.activePackContents = res.activePackContents;
      state.packsState = res.packs;
      state.installed = res.installedState;
      showToast(`Removed ${file.displayName}`, 'info');
      renderAll();
    });

    actions.append(sw, delBtn);
    row.append(info, actions);
    insp.appendChild(row);
  }
}

// ---- Modrinth & CurseForge Discover Browser ----
function renderDiscoverHeader() {
  const activePack = getActivePack();
  document.querySelectorAll('.source-btn').forEach((btn) => {
    btn.classList.toggle('active', btn.dataset.source === state.discoverSource);
  });
  document.querySelectorAll('[data-ctype]').forEach((btn) => {
    btn.classList.toggle('active', btn.dataset.ctype === state.discoverType);
  });

  const isModpack = state.discoverType === 'modpack';
  $('discover-bundle-neon-wrap').hidden = !isModpack;
  $('discover-target-label').textContent = isModpack
    ? `Pulling a full ${state.discoverSource === 'curseforge' ? 'CurseForge' : 'Modrinth'} modpack creates a new isolated instance.`
    : `Adding ${state.discoverType}s directly into: ${activePack?.name || 'Neon Performance Pack'}${state.discoverType === 'shader' ? ' (auto-installs Iris Shaders!)' : ''}`;

  const needsCfKey =
    state.discoverSource === 'curseforge' && !(state.boot?.config?.curseforgeApiKey || '').trim();
  $('cf-key-prompt').hidden = !needsCfKey;
}

function renderDiscoverResults() {
  const grid = $('discover-results');
  grid.textContent = '';

  if (state.discoverLoading) {
    const el = document.createElement('div');
    el.className = 'empty-state';
    el.textContent = `Searching ${state.discoverSource === 'curseforge' ? 'CurseForge' : 'Modrinth'}...`;
    grid.appendChild(el);
    return;
  }

  if (!state.discoverItems.length) {
    const el = document.createElement('div');
    el.className = 'empty-state';
    el.textContent =
      state.discoverSource === 'curseforge' && !(state.boot?.config?.curseforgeApiKey || '').trim()
        ? 'Add your free CurseForge API key above to browse & install CurseForge mods, shaders, resource packs, and modpacks.'
        : 'No matching projects found. Try a different search query.';
    grid.appendChild(el);
    return;
  }

  for (const item of state.discoverItems) {
    const card = document.createElement('div');
    card.className = 'discover-card';

    const left = document.createElement('div');
    left.className = 'discover-card-left';

    const img = document.createElement('img');
    img.className = 'discover-icon';
    img.src = item.iconUrl || '../../assets/icon.png';
    img.alt = '';
    img.loading = 'lazy';

    const body = document.createElement('div');
    body.className = 'discover-card-body';

    const titleRow = document.createElement('div');
    titleRow.className = 'discover-title-row';

    const title = document.createElement('span');
    title.className = 'discover-title';
    title.textContent = item.title;
    title.title = item.title;

    const badge = document.createElement('span');
    badge.className = `pill-tag ${item.source === 'curseforge' ? 'orange' : 'emerald'}`;
    badge.textContent = item.source === 'curseforge' ? 'CF' : 'MR';
    titleRow.append(title, badge);

    const desc = document.createElement('div');
    desc.className = 'discover-desc';
    desc.textContent = item.description || 'Minecraft Fabric content';

    const meta = document.createElement('div');
    meta.className = 'discover-meta';
    meta.textContent = `by ${item.author} · ${formatDownloads(item.downloads)} downloads`;

    body.append(titleRow, desc, meta);
    left.append(img, body);

    const btn = document.createElement('button');
    btn.className = 'glass-pill-btn glass-pill-sm glass-pill-emerald';
    btn.textContent = item.type === 'modpack' ? 'Pull Pack' : 'Install';
    btn.disabled = state.busy;
    btn.addEventListener('click', () => handleInstallDiscoverItem(item, btn));

    card.append(left, btn);
    grid.appendChild(card);
  }
}

async function runDiscoverSearch() {
  state.discoverInitialized = true;
  renderDiscoverHeader();

  if (state.discoverSource === 'curseforge' && !(state.boot?.config?.curseforgeApiKey || '').trim()) {
    state.discoverItems = [];
    state.discoverLoading = false;
    renderDiscoverResults();
    return;
  }

  state.discoverLoading = true;
  renderDiscoverResults();

  try {
    const query = $('input-discover-query').value.trim();
    const res = await api.searchContent({
      source: state.discoverSource,
      query,
      type: state.discoverType,
    });
    state.discoverItems = res.items || [];
  } catch (err) {
    state.discoverItems = [];
    if (String(err.message).includes('CURSEFORGE_KEY_REQUIRED')) {
      $('cf-key-prompt').hidden = false;
    } else {
      showToast(err.message || 'Search failed', 'error');
    }
  } finally {
    state.discoverLoading = false;
    renderDiscoverResults();
  }
}

async function handleInstallDiscoverItem(item, btnEl) {
  if (state.busy) return;
  state.busy = true;
  const origLabel = btnEl.textContent;
  btnEl.disabled = true;
  btnEl.textContent = item.type === 'modpack' ? 'Pulling...' : 'Adding...';
  showGlobalProgress(item.type === 'modpack' ? `Pulling ${item.title}...` : `Installing ${item.title}...`, 10);

  try {
    const includeNeonClient = $('chk-pull-bundle-neon').checked;
    const res = await api.installContent({
      source: item.source,
      item,
      type: item.type,
      includeNeonClient,
    });
    state.packsState = res.packs;
    state.activePackContents = res.activePackContents;
    if (res.installedState) state.installed = res.installedState;

    if (res.isModpack) {
      showToast(`Pulled modpack "${res.pack.name}" and set as active!`, 'success');
      switchTab('versions');
      switchSubtab('mypacks');
    } else {
      showToast(`Added ${item.title} to ${res.installedItem.subDir}/!`, 'success');
      btnEl.textContent = 'Installed ✓';
    }
    renderAll();
  } catch (err) {
    showToast(err.message || 'Install failed', 'error');
    btnEl.textContent = origLabel;
  } finally {
    state.busy = false;
    btnEl.disabled = false;
    hideGlobalProgressSoon(1400);
    renderAll();
  }
}

async function handleSelectPack(packId) {
  const res = await api.setActivePack(packId);
  state.packsState = res.packs;
  state.activePackContents = res.activePackContents;
  state.installed = res.installedState;
  renderAll();
}

// ---- Neon Client Releases List ----
function renderVersionsList() {
  const list = $('versions-list');
  list.textContent = '';
  $('versions-count-meta').textContent = `${state.releases.length} releases`;

  if (state.releases.length === 0) {
    const empty = document.createElement('div');
    empty.className = 'empty-state';
    empty.textContent = 'No releases loaded yet. Click Refresh.';
    list.appendChild(empty);
    return;
  }

  const installedTag = state.installed?.installedTag;
  const latestTag = state.latestRelease?.tag;

  for (const rel of state.releases) {
    const isInstalled = installedTag && installedTag === rel.tag;
    const card = document.createElement('div');
    card.className = `version-card${isInstalled ? ' installed' : ''}`;

    const info = document.createElement('div');
    info.className = 'version-card-info';

    const tagRow = document.createElement('div');
    tagRow.className = 'version-tag-row';

    const tagEl = document.createElement('span');
    tagEl.className = 'version-tag';
    tagEl.textContent = rel.name || rel.tag;
    tagRow.appendChild(tagEl);

    if (rel.tag === latestTag) {
      const badge = document.createElement('span');
      badge.className = 'pill-tag crimson';
      badge.textContent = 'LATEST';
      tagRow.appendChild(badge);
    }
    if (isInstalled) {
      const badge = document.createElement('span');
      badge.className = 'pill-tag emerald';
      badge.textContent = 'INSTALLED';
      tagRow.appendChild(badge);
    }

    const sub = document.createElement('div');
    sub.className = 'version-sub';
    const sizeMb = rel.jarAsset ? `${(rel.jarAsset.size / (1024 * 1024)).toFixed(2)} MB` : 'JAR pending';
    sub.textContent = `${rel.tag} · ${sizeMb} · MC 1.21.11`;

    info.append(tagRow, sub);

    const btn = document.createElement('button');
    btn.className = `glass-pill-btn glass-pill-sm${isInstalled ? '' : ' glass-pill-emerald'}`;
    btn.textContent = isInstalled ? 'Reinstall' : 'Install';
    btn.disabled = state.busy || !rel.jarAsset;
    btn.addEventListener('click', () => handleInstallVersion(rel.tag));

    card.append(info, btn);
    list.appendChild(card);
  }
}

// ---- Accounts & Skin Studio ----
function renderAccountsAndSkinPanel() {
  const accounts = state.auth?.accounts || [];
  const active = getActiveAccount();

  $('auth-active-meta').textContent = active
    ? `${active.username} (${active.type.toUpperCase()})`
    : 'No active account';

  const list = $('accounts-list');
  list.textContent = '';
  if (accounts.length === 0) {
    const empty = document.createElement('div');
    empty.className = 'empty-state';
    empty.textContent = 'Sign in with Microsoft, paste a User Token, or add an offline test account.';
    list.appendChild(empty);
  } else {
    for (const acc of accounts) {
      const isActive = active && active.id === acc.id;
      const row = document.createElement('div');
      row.className = `account-row${isActive ? ' active' : ''}`;

      const left = document.createElement('div');
      left.className = 'account-row-left';

      const nameCol = document.createElement('div');
      nameCol.className = 'account-name-col';

      const uname = document.createElement('span');
      uname.className = 'account-username';
      uname.textContent = acc.username;

      const meta = document.createElement('span');
      meta.className = 'account-meta-sub';
      meta.textContent =
        acc.type === 'microsoft'
          ? 'Microsoft Account · Auto-Refresh'
          : acc.type === 'token'
          ? `User Token (${acc.tokenPreview || 'saved'})${acc.verifiedMojang ? ' · Verified' : ''}`
          : 'Offline / Local Test Account';

      nameCol.append(uname, meta);
      left.appendChild(nameCol);

      const actions = document.createElement('div');
      actions.className = 'account-row-actions';

      const useBtn = document.createElement('button');
      useBtn.className = `glass-pill-btn glass-pill-sm${isActive ? ' glass-pill-emerald' : ''}`;
      useBtn.textContent = isActive ? 'Active' : 'Use';
      useBtn.disabled = isActive;
      useBtn.addEventListener('click', async () => {
        const res = await api.setActiveAccount(acc.id);
        state.auth = res.state;
        state.boot.config = res.config;
        state.stagedSkinFilePath = null;
        state.stagedSkinDataUri = null;
        await loadActiveAccountSkin();
        renderAll();
      });

      const delBtn = document.createElement('button');
      delBtn.className = 'glass-pill-btn glass-pill-sm';
      delBtn.textContent = '×';
      delBtn.title = 'Remove account';
      delBtn.addEventListener('click', async () => {
        const res = await api.removeAccount(acc.id);
        state.auth = res.state;
        await loadActiveAccountSkin();
        renderAll();
      });

      actions.append(useBtn, delBtn);
      row.append(left, actions);
      list.appendChild(row);
    }
  }

  const variant = state.stagedSkinVariant || active?.skinVariant || 'classic';
  $('btn-variant-classic').classList.toggle('active-variant', variant === 'classic');
  $('btn-variant-slim').classList.toggle('active-variant', variant === 'slim');
  $('skin-status-meta').textContent = variant === 'slim' ? 'Slim (Alex) Model' : 'Classic (Steve) Model';

  const canUpload = Boolean(active && active.canEditMojangSkin);
  $('btn-apply-skin').textContent = canUpload ? 'Upload Skin to Mojang' : 'Save Local Skin Preview';
  $('skin-upload-hint').textContent = canUpload
    ? `Signed in as ${active.username} — clicking Apply uploads your PNG & model variant directly to Mojang.`
    : 'Sign in with Microsoft or a verified Mojang User Token to sync skin changes directly to Mojang.';

  const capesSection = $('capes-section');
  const capesList = $('capes-list');
  const capes = active?.capes || [];
  if (canUpload && capes.length > 0) {
    capesSection.hidden = false;
    capesList.textContent = '';

    const noneBtn = document.createElement('button');
    noneBtn.className = `glass-pill-btn glass-pill-sm${!active.activeCapeId ? ' glass-pill-emerald' : ''}`;
    noneBtn.textContent = 'No Cape';
    noneBtn.addEventListener('click', () => handleSetCape(null));
    capesList.appendChild(noneBtn);

    for (const cape of capes) {
      const btn = document.createElement('button');
      btn.className = `glass-pill-btn glass-pill-sm${cape.active ? ' glass-pill-emerald' : ''}`;
      btn.textContent = cape.alias || 'Cape';
      btn.addEventListener('click', () => handleSetCape(cape.id));
      capesList.appendChild(btn);
    }
  } else {
    capesSection.hidden = true;
  }

  renderSkinCanvases(state.stagedSkinDataUri || state.activeSkinDataUri, variant);
}

async function loadActiveAccountSkin() {
  try {
    const tex = await api.getActiveSkinTexture();
    state.activeSkinDataUri = tex?.dataUri || null;
    if (!state.stagedSkinDataUri) {
      state.stagedSkinVariant = tex?.variant || 'classic';
    }
  } catch {
    state.activeSkinDataUri = null;
  }
}

// ---- Actions ----
async function refreshModReleases(quiet = false) {
  const res = await api.checkModReleases();
  state.releases = res.releases || [];
  state.latestRelease = res.latest || null;
  state.installed = res.installed || state.installed;
  renderAll();
  if (!quiet) {
    if (res.error) showToast(`Release check failed: ${res.error}`, 'error');
    else if (res.updateAvailable) showToast(`Neon-Client ${res.latest.tag} is available!`, 'success');
    else showToast('Neon-Client is up to date.', 'success');
  }
}

async function checkLauncherUpdates(quiet = false) {
  const info = await api.checkLauncherUpdate();
  state.launcherUpdate = info;
  const banner = $('launcher-update-banner');

  if (info && info.updateAvailable) {
    $('launcher-update-text').textContent = `Launcher v${info.latestVersion} is available (you have v${info.currentVersion})`;
    $('btn-launcher-update-action').textContent = state.launcherUpdateReady ? 'Install & Restart' : 'Download Update';
    banner.hidden = false;
  } else {
    banner.hidden = true;
    if (!quiet) {
      showToast(info?.error ? `Launcher check failed: ${info.error}` : 'Launcher is up to date.', info?.error ? 'error' : 'success');
    }
  }
}

async function handleInstallVersion(tag) {
  if (state.busy) return;
  state.busy = true;
  showGlobalProgress(`Installing Neon-Client ${tag}...`, 8);
  renderAll();
  try {
    const res = await api.installMod(tag);
    state.installed = res.installed;
    if (res.packs) state.packsState = res.packs;
    if (res.activePackContents) state.activePackContents = res.activePackContents;
    showToast(`Installed Neon-Client ${res.release.tag}`, 'success');
  } catch (err) {
    showToast(err.message || 'Install failed', 'error');
  } finally {
    state.busy = false;
    hideGlobalProgressSoon(1200);
    renderAll();
  }
}

async function handleSyncPerformancePack() {
  if (state.busy) return;
  state.busy = true;
  showGlobalProgress('Syncing Neon Performance Pack...', 10);
  renderAll();
  try {
    const res = await api.syncPerformancePack();
    state.installed = res.installed;
    if (res.packs) state.packsState = res.packs;
    if (res.activePackContents) state.activePackContents = res.activePackContents;
    showToast('Neon Performance Pack synced!', 'success');
  } catch (err) {
    showToast(err.message || 'Failed to sync Performance Pack', 'error');
  } finally {
    state.busy = false;
    hideGlobalProgressSoon(1200);
    renderAll();
  }
}

async function handleSetCape(capeId) {
  try {
    const res = await api.setCape(capeId);
    state.auth = res.auth;
    showToast(capeId ? 'Mojang cape equipped!' : 'Mojang cape hidden.', 'success');
    renderAll();
  } catch (err) {
    showToast(err.message || 'Cape change failed', 'error');
  }
}

async function handleLaunch(serverId, quickPlayAddress, extraOpts = {}) {
  const resolvedServerId = typeof serverId === 'string' && serverId ? serverId : null;
  if (state.busy || state.gameRunning) return;
  state.busy = true;
  showGlobalProgress('Preparing Neon Client & Modpack...', 5);
  renderAll();

  let retryForce = false;
  try {
    const payload = {
      ...(quickPlayAddress ? { quickPlayAddress } : (resolvedServerId ? { serverId: resolvedServerId } : {})),
      ...(extraOpts && typeof extraOpts === 'object' ? extraOpts : {}),
    };
    const res = await api.launchGame(payload);
    if (res?.blockedByMissingDeps) {
      const missingText = (res.missing || []).slice(0, 6).map((m) => `• ${m.message}`).join('\n');
      showToast(`Pre-launch check found ${res.missing.length} missing mod dependency/dependencies.`, 'error');
      if (confirm(`Pre-launch dependency check flagged missing mod requirement(s):\n\n${missingText}\n\nLaunch anyway?`)) {
        retryForce = true;
      }
      return;
    }
    if (res.installed) state.installed = res.installed;
    if (res.packs) state.packsState = res.packs;
    if (res.activePackContents) state.activePackContents = res.activePackContents;
    if (res.auth) state.auth = res.auth;
    if (res.mode === 'official') {
      showToast(`Synced modpack! Opened ${res.launcher || 'Minecraft Launcher'}.`, 'success');
    } else {
      state.gameRunning = true;
      showToast('Minecraft launched with Neon Client!', 'success');
    }
  } catch (err) {
    showToast(err.message || 'Launch failed', 'error');
    appendLog({ ts: new Date().toLocaleTimeString('en-GB', { hour12: false }), level: 'error', message: err.message });
  } finally {
    state.busy = false;
    hideGlobalProgressSoon(1600);
    renderAll();
  }
  if (retryForce) {
    await handleLaunch(resolvedServerId, quickPlayAddress, { skipDependencyCheck: true, forceLaunch: true });
  }
}

async function patchConfig(patch) {
  const res = await api.updateConfig(patch);
  state.boot.config = res.config;
  state.installed = res.installedState;
  if (res.packs) state.packsState = res.packs;
  if (res.activePackContents) state.activePackContents = res.activePackContents;
  if (res.javaRuntimes) state.javaRuntimes = res.javaRuntimes;
  renderAll();
}

function renderModUpdatesBanner() {
  const box = $('mod-updates-banner');
  if (!box) return;
  const list = state.pendingModUpdates || [];
  if (!list.length) {
    box.hidden = true;
    box.textContent = '';
    return;
  }
  box.hidden = false;
  box.textContent = '';
  const hdr = document.createElement('div');
  hdr.className = 'inline-btn-group';
  hdr.style.justifyContent = 'space-between';
  hdr.style.flexWrap = 'wrap';
  const msg = document.createElement('strong');
  msg.textContent = `${list.length} Modrinth mod update(s) available`;
  const btn = document.createElement('button');
  btn.className = 'glass-pill-btn glass-pill-sm glass-pill-emerald';
  btn.textContent = `Update All (${list.length})`;
  btn.disabled = state.busy;
  btn.addEventListener('click', async () => {
    if (state.busy) return;
    state.busy = true;
    showGlobalProgress(`Updating ${list.length} mod(s)...`, 15);
    renderAll();
    try {
      const res = await api.applyModUpdates({ updates: list, createBackup: true });
      state.packsState = res.packs;
      state.activePackContents = res.activePackContents;
      state.installed = res.installedState;
      state.pendingModUpdates = [];
      showToast(`Updated ${res.updated.length} mod(s)${res.failed.length ? ` (${res.failed.length} failed)` : ''}!`, res.failed.length ? 'error' : 'success');
    } catch (err) {
      showToast(err.message || 'Mod update failed', 'error');
    } finally {
      state.busy = false;
      hideGlobalProgressSoon(1400);
      renderAll();
    }
  });
  hdr.append(msg, btn);
  const sub = document.createElement('div');
  sub.className = 'tool-item-sub';
  sub.style.marginTop = '4px';
  sub.textContent = list.slice(0, 6).map((u) => `${u.modName} (${u.currentVersion} → ${u.latestVersionNumber})`).join(' · ');
  box.append(hdr, sub);
}

async function checkActiveModUpdates() {
  if (state.busy) return;
  state.busy = true;
  showGlobalProgress('Checking Modrinth mod hashes...', 20);
  renderAll();
  try {
    const res = await api.checkModUpdates();
    state.pendingModUpdates = res.updates || [];
    if (!state.pendingModUpdates.length) {
      showToast(`All ${res.checked} Modrinth mod(s) are up to date!`, 'success');
    } else {
      showToast(`Found ${state.pendingModUpdates.length} mod update(s).`, 'info');
    }
  } catch (err) {
    showToast(err.message || 'Mod update check failed', 'error');
  } finally {
    state.busy = false;
    hideGlobalProgressSoon(1200);
    renderAll();
  }
}

// ---- Wire Events ----
function bindEvents() {
  $('btn-minimize').addEventListener('click', () => api.window.minimize());
  $('btn-maximize').addEventListener('click', () => api.window.maximize());
  $('btn-close').addEventListener('click', () => api.window.close());

  // Left vertical sidebar rail navigation
  $('rail-brand-home').addEventListener('click', () => switchTab('play'));
  $('rail-create-pack').addEventListener('click', openCreatePackDialog);
  $('rail-account-btn').addEventListener('click', () => switchTab('account'));

  document.querySelectorAll('.rail-btn[data-tab]').forEach((btn) => {
    btn.addEventListener('click', () => switchTab(btn.dataset.tab));
  });
  document.querySelectorAll('.subtab-btn').forEach((btn) => {
    btn.addEventListener('click', () => switchSubtab(btn.dataset.subtab));
  });

  // Home view
  $('play-account-chip').addEventListener('click', () => switchTab('account'));
  $('play-java-chip').addEventListener('click', () => switchTab('java'));
  $('play-pack-select').addEventListener('change', (e) => handleSelectPack(e.target.value));
  $('btn-home-discover').addEventListener('click', () => switchTab('discover'));
  $('btn-home-new-pack').addEventListener('click', openCreatePackDialog);

  $('btn-launch').addEventListener('click', () => handleLaunch());
  $('btn-kill-game').addEventListener('click', () => api.killGame());
  $('btn-check-updates-quick').addEventListener('click', async () => {
    await refreshModReleases(false);
    await checkLauncherUpdates(true);
  });

  $('play-version-select').addEventListener('change', (e) => {
    patchConfig({ selectedVersion: e.target.value });
  });

  $('btn-open-release-url').addEventListener('click', () => {
    const url = state.latestRelease?.htmlUrl || 'https://github.com/LoyalEurofighter/Neon-Client/releases';
    api.openExternal(url);
  });
  $('btn-open-mods-folder').addEventListener('click', () => api.openFolder('mods'));
  $('btn-open-shaders-folder').addEventListener('click', () => api.openFolder('shaderpacks'));
  $('btn-open-rp-folder').addEventListener('click', () => api.openFolder('resourcepacks'));
  $('btn-open-profiles-folder').addEventListener('click', () => api.openFolder('profiles'));

  // Java Runtimes view
  $('btn-java-reset-auto').addEventListener('click', async () => {
    await patchConfig({ javaPath: '' });
    showToast('Switched back to system auto-detected Java.', 'info');
  });
  $('btn-detect-system-java')?.addEventListener('click', async () => {
    try {
      state.systemJavas = await api.detectSystemJavas();
      showToast(`Detected ${state.systemJavas.length} system Java runtime(s).`, 'info');
      renderJavaView();
    } catch (err) {
      showToast(err.message || 'System Java scan failed', 'error');
    }
  });
  $('btn-auto-tune-jvm')?.addEventListener('click', async () => {
    try {
      const res = await api.autoTuneJvm({ apply: true });
      state.boot.config = res.config;
      showToast(`Auto-tuned RAM to ${res.tuned.recommendedRamGb} GB (${res.tuned.presetName})!`, 'success');
      renderAll();
    } catch (err) {
      showToast(err.message || 'JVM Auto-Tune failed', 'error');
    }
  });

  // My Modpacks & Inspector
  $('btn-toggle-create-pack').addEventListener('click', () => {
    const box = $('create-pack-box');
    box.hidden = !box.hidden;
    if (!box.hidden) $('input-new-pack-name').focus();
  });
  $('btn-confirm-create-pack').addEventListener('click', async () => {
    const name = $('input-new-pack-name').value.trim();
    const description = $('input-new-pack-desc').value.trim();
    const includeNeonClient = $('chk-new-pack-neon').checked;
    const usePerformanceBase = $('chk-new-pack-perf').checked;
    if (!name) {
      showToast('Enter a name for your new modpack.', 'error');
      return;
    }
    try {
      const res = await api.createPack({ name, description, includeNeonClient, usePerformanceBase });
      state.packsState = res.state;
      state.activePackContents = res.activePackContents;
      state.installed = res.installedState;
      $('input-new-pack-name').value = '';
      $('input-new-pack-desc').value = '';
      $('create-pack-box').hidden = true;
      showToast(`Created modpack "${res.pack.name}"!`, 'success');
      renderAll();
    } catch (err) {
      showToast(err.message || 'Could not create modpack', 'error');
    }
  });

  $('btn-import-archive').addEventListener('click', async () => {
    if (state.busy) return;
    state.busy = true;
    showGlobalProgress('Importing modpack archive...', 8);
    try {
      const res = await api.importLocalModpack({ includeNeonClient: true });
      if (!res) return;
      state.packsState = res.packs;
      state.activePackContents = res.activePackContents;
      state.installed = res.installedState;
      showToast(`Imported modpack "${res.pack.name}"!`, 'success');
    } catch (err) {
      showToast(err.message || 'Modpack import failed', 'error');
    } finally {
      state.busy = false;
      hideGlobalProgressSoon(1400);
      renderAll();
    }
  });

  $('btn-sync-pack-now').addEventListener('click', handleSyncPerformancePack);
  $('btn-check-mod-updates')?.addEventListener('click', checkActiveModUpdates);
  $('btn-pack-add-file')?.addEventListener('click', async () => {
    const subDir = state.inspectorFolder === 'perf' ? 'mods' : state.inspectorFolder;
    try {
      const res = await api.addLocalPackFile(subDir);
      if (!res || res.canceled) return;
      state.packsState = res.packs;
      state.activePackContents = res.activePackContents;
      state.installed = res.installedState;
      showToast(`Imported ${res.added} file(s) into ${subDir}/.`, 'success');
      renderAll();
    } catch (err) {
      showToast(err.message || 'Import file failed', 'error');
    }
  });
  $('btn-export-mrpack')?.addEventListener('click', async () => {
    if (state.busy) return;
    state.busy = true;
    showGlobalProgress('Exporting .mrpack...', 20);
    renderAll();
    try {
      const res = await api.exportModrinthModpack({});
      if (!res || res.canceled) return;
      showToast(`Exported "${res.packName}" (.mrpack)!`, 'success');
    } catch (err) {
      showToast(err.message || 'Modpack export failed', 'error');
    } finally {
      state.busy = false;
      hideGlobalProgressSoon(1400);
      renderAll();
    }
  });
  $('btn-pack-enable-all')?.addEventListener('click', async () => {
    if (state.inspectorFolder === 'perf') return;
    const res = await api.setAllPackFilesEnabled(state.inspectorFolder, true);
    state.packsState = res.packs;
    state.activePackContents = res.activePackContents;
    state.installed = res.installedState;
    showToast(`Enabled all ${state.inspectorFolder} items.`, 'success');
    renderAll();
  });
  $('btn-pack-disable-all')?.addEventListener('click', async () => {
    if (state.inspectorFolder === 'perf') return;
    const res = await api.setAllPackFilesEnabled(state.inspectorFolder, false);
    state.packsState = res.packs;
    state.activePackContents = res.activePackContents;
    state.installed = res.installedState;
    showToast(`Disabled all ${state.inspectorFolder} items.`, 'info');
    renderAll();
  });
  $('btn-inspector-browse').addEventListener('click', () => switchTab('discover'));
  document.querySelectorAll('[data-folder]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.inspectorFolder = btn.dataset.folder;
      renderMyPacksAndInspector();
    });
  });

  // Discover (Modrinth & CurseForge)
  document.querySelectorAll('.source-btn').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.discoverSource = btn.dataset.source;
      runDiscoverSearch();
    });
  });
  document.querySelectorAll('[data-ctype]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.discoverType = btn.dataset.ctype;
      runDiscoverSearch();
    });
  });
  $('btn-discover-search').addEventListener('click', runDiscoverSearch);
  $('input-discover-query').addEventListener('keydown', (e) => {
    if (e.key === 'Enter') runDiscoverSearch();
  });
  $('btn-save-cf-key-inline').addEventListener('click', async () => {
    const key = $('input-cf-key-inline').value.trim();
    if (!key) return;
    await patchConfig({ curseforgeApiKey: key });
    $('input-cf-key-inline').value = '';
    showToast('Saved CurseForge API key!', 'success');
    runDiscoverSearch();
  });
  $('btn-open-cf-console').addEventListener('click', () =>
    api.openExternal('https://console.curseforge.com/#/api-keys')
  );
  $('btn-settings-cf-console').addEventListener('click', () =>
    api.openExternal('https://console.curseforge.com/#/api-keys')
  );

  // Releases subtab
  $('btn-refresh-releases').addEventListener('click', () => refreshModReleases(false));

  // Account & Auth tab
  $('btn-login-microsoft').addEventListener('click', async () => {
    const btn = $('btn-login-microsoft');
    btn.disabled = true;
    try {
      const res = await api.loginMicrosoft();
      state.auth = res.state;
      state.boot.config = res.config;
      state.stagedSkinFilePath = null;
      state.stagedSkinDataUri = null;
      await loadActiveAccountSkin();
      showToast(`Signed in with Microsoft as ${res.account.username}!`, 'success');
      renderAll();
    } catch (err) {
      showToast(err.message || 'Microsoft sign-in failed', 'error');
    } finally {
      btn.disabled = false;
    }
  });

  $('btn-login-token').addEventListener('click', async () => {
    const token = $('input-user-token').value.trim();
    const fallbackUsername = $('input-token-username').value.trim();
    if (!token) {
      showToast('Paste a Minecraft user access token first.', 'error');
      return;
    }
    const btn = $('btn-login-token');
    btn.disabled = true;
    try {
      const res = await api.loginToken({ token, fallbackUsername });
      state.auth = res.state;
      state.boot.config = res.config;
      $('input-user-token').value = '';
      $('input-token-username').value = '';
      state.stagedSkinFilePath = null;
      state.stagedSkinDataUri = null;
      await loadActiveAccountSkin();
      showToast(`Signed in with token as ${res.account.username}!`, 'success');
      renderAll();
    } catch (err) {
      showToast(err.message || 'Token login failed', 'error');
    } finally {
      btn.disabled = false;
    }
  });

  $('btn-add-offline').addEventListener('click', async () => {
    const username = $('input-offline-username').value.trim();
    if (!username) return;
    try {
      const res = await api.addOfflineAccount(username);
      state.auth = res.state;
      state.boot.config = res.config;
      $('input-offline-username').value = '';
      await loadActiveAccountSkin();
      showToast(`Added offline account ${res.account.username}`, 'success');
      renderAll();
    } catch (err) {
      showToast(err.message || 'Invalid username', 'error');
    }
  });

  // Skin Studio
  $('btn-variant-classic').addEventListener('click', () => {
    state.stagedSkinVariant = 'classic';
    renderAccountsAndSkinPanel();
  });
  $('btn-variant-slim').addEventListener('click', () => {
    state.stagedSkinVariant = 'slim';
    renderAccountsAndSkinPanel();
  });

  $('btn-pick-skin').addEventListener('click', async () => {
    try {
      const picked = await api.pickSkinFile();
      if (!picked) return;
      state.stagedSkinFilePath = picked.filePath;
      state.stagedSkinDataUri = picked.dataUri;
      const parts = picked.filePath.split(/[/\\]/);
      $('skin-file-label').value = `${parts[parts.length - 1]} (${picked.width}x${picked.height})`;
      renderAccountsAndSkinPanel();
      showToast('Loaded skin PNG — click Apply to save/upload!', 'success');
    } catch (err) {
      showToast(err.message || 'Invalid PNG skin file', 'error');
    }
  });

  $('btn-import-skin').addEventListener('click', async () => {
    const uname = $('input-skin-username').value.trim();
    if (!uname) return;
    const btn = $('btn-import-skin');
    btn.disabled = true;
    try {
      const imported = await api.importSkinByUsername(uname);
      state.stagedSkinFilePath = imported.filePath;
      state.stagedSkinDataUri = imported.dataUri;
      state.stagedSkinVariant = imported.variant || 'classic';
      $('skin-file-label').value = `Imported: ${imported.username}`;
      renderAccountsAndSkinPanel();
      showToast(`Imported ${imported.username}'s skin (${imported.variant})!`, 'success');
    } catch (err) {
      showToast(err.message || 'Could not import player skin', 'error');
    } finally {
      btn.disabled = false;
    }
  });

  $('btn-apply-skin').addEventListener('click', async () => {
    if (!state.stagedSkinFilePath) {
      showToast('Browse a PNG file or import a username skin first.', 'error');
      return;
    }
    const btn = $('btn-apply-skin');
    btn.disabled = true;
    try {
      const res = await api.applySkin({
        filePath: state.stagedSkinFilePath,
        variant: state.stagedSkinVariant || 'classic',
      });
      state.auth = res.auth;
      state.activeSkinDataUri = res.dataUri;
      state.stagedSkinDataUri = null;
      showToast(
        res.uploadedToMojang ? 'Skin uploaded to Mojang successfully!' : 'Saved local skin preview.',
        'success'
      );
      renderAll();
    } catch (err) {
      showToast(err.message || 'Skin upload failed', 'error');
    } finally {
      btn.disabled = false;
    }
  });

  // Launcher self-update banner
  $('btn-launcher-update-dismiss').addEventListener('click', () => {
    $('launcher-update-banner').hidden = true;
  });
  $('btn-launcher-update-action').addEventListener('click', async () => {
    const btn = $('btn-launcher-update-action');
    if (!state.launcherUpdateReady) {
      btn.disabled = true;
      btn.textContent = 'Downloading...';
      showGlobalProgress('Downloading Launcher update...', 5);
      try {
        await api.downloadLauncherUpdate();
        state.launcherUpdateReady = true;
        btn.disabled = false;
        btn.textContent = 'Install & Restart';
        showToast('Launcher update downloaded — click Install & Restart!', 'success');
      } catch (err) {
        btn.disabled = false;
        btn.textContent = 'Retry Download';
        showToast(err.message || 'Update download failed', 'error');
      } finally {
        hideGlobalProgressSoon(1400);
      }
    } else {
      btn.disabled = true;
      btn.textContent = 'Applying...';
      try {
        const res = await api.applyLauncherUpdate();
        if (!res.applied) {
          showToast('Update package opened in file manager.', 'success');
          btn.disabled = false;
          btn.textContent = 'Open Installer';
        }
      } catch (err) {
        btn.disabled = false;
        showToast(err.message || 'Failed to apply update', 'error');
      }
    }
  });

  // Settings tab
  $('btn-check-all-updates').addEventListener('click', async () => {
    await refreshModReleases(false);
    await checkLauncherUpdates(false);
  });
  $('setting-launch-mode').addEventListener('change', (e) => patchConfig({ launchMode: e.target.value }));
  $('setting-username').addEventListener('change', (e) => patchConfig({ username: e.target.value.trim() || 'NeonPlayer' }));
  $('setting-cf-key').addEventListener('change', (e) => {
    patchConfig({ curseforgeApiKey: e.target.value.trim() });
    showToast('Saved CurseForge API key.', 'success');
  });
  $('setting-detected-installs').addEventListener('change', (e) => {
    if (e.target.value) patchConfig({ minecraftDir: e.target.value });
  });
  $('btn-pick-mc-dir').addEventListener('click', async () => {
    const res = await api.pickMinecraftDir();
    if (res) {
      state.boot.config = res.config;
      state.installed = res.installedState;
      if (res.packs) state.packsState = res.packs;
      if (res.activePackContents) state.activePackContents = res.activePackContents;
      renderAll();
    }
  });
  $('btn-settings-auto-tune')?.addEventListener('click', async () => {
    try {
      const res = await api.autoTuneJvm({ apply: true });
      state.boot.config = res.config;
      showToast(`Auto-tuned RAM to ${res.tuned.recommendedRamGb} GB & ${res.tuned.presetName}!`, 'success');
      renderAll();
    } catch (err) {
      showToast(err.message || 'Auto-tune failed', 'error');
    }
  });
  $('setting-ram-slider').addEventListener('input', (e) => {
    $('setting-ram-value').textContent = `${e.target.value} GB`;
  });
  $('setting-ram-slider').addEventListener('change', (e) => {
    patchConfig({ ramGb: Number.parseInt(e.target.value, 10) });
  });
  $('setting-jvm-args').addEventListener('change', (e) => patchConfig({ jvmArgs: e.target.value }));
  $('btn-pick-java').addEventListener('click', async () => {
    const res = await api.pickJavaPath();
    if (res) {
      state.boot.config = res.config;
      if (res.javaRuntimes) state.javaRuntimes = res.javaRuntimes;
      renderAll();
    }
  });
  $('toggle-auto-update-mod').addEventListener('change', (e) => patchConfig({ autoUpdateMod: e.target.checked }));
  $('toggle-auto-update-pack-mods')?.addEventListener('change', (e) => patchConfig({ autoUpdatePackMods: e.target.checked }));
  $('toggle-auto-check-launcher').addEventListener('change', (e) =>
    patchConfig({ autoCheckLauncherUpdates: e.target.checked })
  );
  $('toggle-close-on-launch').addEventListener('change', (e) => patchConfig({ closeOnLaunch: e.target.checked }));

  // Console tab
  $('btn-copy-console').addEventListener('click', async () => {
    await navigator.clipboard.writeText(state.logs.join('\n'));
    showToast('Console log copied to clipboard.', 'success');
  });
  $('btn-clear-console').addEventListener('click', () => {
    state.logs = [];
    $('console-output').textContent = '';
  });

  // Live IPC Streams
  api.onLog(appendLog);
  api.onProgress((p) => {
    showGlobalProgress(p.label || 'Working...', p.percent || 0);
  });
  api.onGameState((s) => {
    state.gameRunning = Boolean(s.running);
    renderAll();
  });
}

// ---- Boot ----
// ---- Quick-join servers ----
function isLocalhostAddrClient(addr = '') {
  const s = String(addr || '').trim().toLowerCase();
  const host = s.startsWith('[') ? s.slice(1, Math.max(1, s.indexOf(']'))) : s.split(':')[0];
  return host === 'localhost' || host === '127.0.0.1' || host === '::1' || host === '0.0.0.0';
}

function populateServerProfileSelect() {
  const sel = $('server-profile-select');
  if (!sel) return;
  const cur = sel.value;
  sel.textContent = '';
  const defOpt = document.createElement('option');
  defOpt.value = '';
  defOpt.textContent = 'Active Profile';
  sel.appendChild(defOpt);
  for (const pr of state.neonProfiles || []) {
    const opt = document.createElement('option');
    opt.value = pr.id;
    opt.textContent = `Profile: ${pr.name}`;
    sel.appendChild(opt);
  }
  if (cur) sel.value = cur;
}

function renderServers() {
  const grid = $('home-servers-grid');
  if (!grid) return;
  populateServerProfileSelect();
  const servers = state.boot.config.servers || [];
  grid.textContent = '';
  if (!servers.length) {
    const p = document.createElement('p');
    p.className = 'section-desc';
    p.textContent = 'No servers yet. Add one above to join it straight from the launcher.';
    grid.appendChild(p);
    return;
  }
  for (const srv of servers) {
    const card = document.createElement('div');
    card.className = 'instance-card';
    const titleRow = document.createElement('div');
    titleRow.className = 'inline-btn-group';
    titleRow.style.flexWrap = 'wrap';
    const title = document.createElement('strong');
    title.textContent = srv.name;
    titleRow.appendChild(title);
    if (srv.neonProfile) {
      const pBadge = document.createElement('span');
      pBadge.className = 'pill-tag crimson';
      pBadge.textContent = srv.neonProfile;
      titleRow.appendChild(pBadge);
    }
    if (isLocalhostAddrClient(srv.address)) {
      const lBadge = document.createElement('span');
      lBadge.className = 'pill-tag emerald';
      lBadge.textContent = 'LOCAL FAST';
      titleRow.appendChild(lBadge);
    }
    const addr = document.createElement('div');
    addr.className = 'section-desc';
    addr.textContent = srv.address;
    const row = document.createElement('div');
    row.className = 'inline-btn-group';
    const join = document.createElement('button');
    join.className = 'glass-pill-btn glass-pill-sm';
    join.textContent = 'Join';
    join.disabled = state.busy || state.gameRunning;
    join.addEventListener('click', () => handleLaunch(srv.id));
    const del = document.createElement('button');
    del.className = 'glass-pill-btn glass-pill-sm';
    del.textContent = 'Remove';
    del.addEventListener('click', async () => {
      state.boot.config.servers = await api.removeServer(srv.id);
      renderServers();
    });
    row.append(join, del);
    card.append(titleRow, addr, row);
    grid.appendChild(card);
  }
}

// ---- Screenshot library ----
const shots = { list: [], current: null };

function updateScreenshotTagDropdown() {
  const sel = $('shots-tag-filter');
  if (!sel) return;
  const cur = sel.value;
  const tagSet = new Set();
  for (const s of shots.list) {
    for (const t of s.tags || []) tagSet.add(t);
  }
  sel.textContent = '';
  const allOpt = document.createElement('option');
  allOpt.value = '';
  allOpt.textContent = 'All Tags';
  sel.appendChild(allOpt);
  for (const tag of [...tagSet].sort()) {
    const opt = document.createElement('option');
    opt.value = tag;
    opt.textContent = `#${tag}`;
    sel.appendChild(opt);
  }
  sel.value = tagSet.has(cur) ? cur : '';
  state.shotsTagFilter = sel.value;
}

function renderScreenshotsGrid() {
  const grid = $('shots-grid');
  if (!grid) return;
  grid.textContent = '';

  const q = String(state.shotsQuery || '').trim().toLowerCase();
  const tag = String(state.shotsTagFilter || '').trim().toLowerCase();
  const filtered = shots.list.filter((item) => {
    const itemTags = item.tags || [];
    if (tag && !itemTags.includes(tag)) return false;
    if (!q) return true;
    const haystack = `${item.name || ''} ${item.packName || ''} ${itemTags.join(' ')}`.toLowerCase();
    return haystack.includes(q);
  });

  $('shots-count').textContent = shots.list.length
    ? `Showing ${filtered.length} of ${shots.list.length} screenshot${shots.list.length === 1 ? '' : 's'} across all modpacks.`
    : 'No screenshots yet. Press F2 in game and they will show up here.';

  const io = new IntersectionObserver((entries) => {
    for (const e of entries) {
      if (!e.isIntersecting) continue;
      io.unobserve(e.target);
      api.screenshotThumb(e.target.dataset.path).then((url) => { if (url) e.target.src = url; });
    }
  }, { rootMargin: '200px' });

  for (const item of filtered) {
    const fig = document.createElement('figure');
    fig.className = 'shot-card';
    const img = document.createElement('img');
    img.dataset.path = item.path;
    img.alt = item.name;
    img.loading = 'lazy';
    const cap = document.createElement('figcaption');
    const tagStr = (item.tags || []).length ? ` · ${(item.tags || []).map((t) => `#${t}`).join(' ')}` : '';
    cap.textContent = `${item.packName} · ${new Date(item.mtime).toLocaleDateString()}${tagStr}`;
    fig.append(img, cap);
    fig.addEventListener('click', () => openShot(item));
    grid.appendChild(fig);
    io.observe(img);
  }
}

async function loadScreenshots() {
  shots.list = await api.listScreenshots();
  updateScreenshotTagDropdown();
  renderScreenshotsGrid();
}

async function openShot(item) {
  shots.current = item;
  $('shots-lightbox-name').textContent = item.name;
  const tagInput = $('shots-tags-input');
  if (tagInput) tagInput.value = (item.tags || []).join(', ');
  $('shots-lightbox-img').src = await api.screenshotFull(item.path);
  $('shots-lightbox').hidden = false;
}

function bindExtras() {
  $('server-add-form').addEventListener('submit', async (ev) => {
    ev.preventDefault();
    try {
      state.boot.config.servers = await api.addServer({
        name: $('server-name').value,
        address: $('server-address').value,
        neonProfile: $('server-profile-select')?.value || '',
      });
      $('server-name').value = '';
      $('server-address').value = '';
      renderServers();
    } catch (err) {
      showToast(err.message || 'Could not add server', 'error');
    }
  });
  $('shots-search')?.addEventListener('input', (e) => {
    state.shotsQuery = e.target.value;
    renderScreenshotsGrid();
  });
  $('shots-tag-filter')?.addEventListener('change', (e) => {
    state.shotsTagFilter = e.target.value;
    renderScreenshotsGrid();
  });
  $('shots-save-tags')?.addEventListener('click', async () => {
    if (!shots.current) return;
    try {
      const rawTags = $('shots-tags-input')?.value || '';
      const res = await api.setScreenshotTags({ file: shots.current.path, tags: rawTags });
      shots.list = res.shots || [];
      shots.current = shots.list.find((s) => s.path === shots.current.path) || shots.current;
      updateScreenshotTagDropdown();
      renderScreenshotsGrid();
      showToast('Saved screenshot tags!', 'success');
    } catch (err) {
      showToast(err.message || 'Could not save tags', 'error');
    }
  });
  $('btn-shots-refresh').addEventListener('click', loadScreenshots);
  $('shots-close').addEventListener('click', () => { $('shots-lightbox').hidden = true; });
  $('shots-copy').addEventListener('click', async () => { if (await api.copyScreenshot(shots.current.path)) showToast('Copied to clipboard', 'success'); });
  $('shots-reveal').addEventListener('click', () => api.revealScreenshot(shots.current.path));
  $('shots-delete').addEventListener('click', async () => {
    if (await api.deleteScreenshot(shots.current.path)) {
      $('shots-lightbox').hidden = true;
      loadScreenshots();
    }
  });
  document.addEventListener('keydown', (e) => { if (e.key === 'Escape') $('shots-lightbox').hidden = true; });
}


// ============================================================================
// Phase 2, 3 & 4: Appearance, Themes, Scaling, Power Tools, Importers & Gamepad
// ============================================================================
function applyAppearanceFromConfig() {
  const cfg = state.boot?.config;
  if (!cfg) return;
  const theme = cfg.theme || 'neon-crimson';
  document.documentElement.dataset.theme = theme;
  const scale = Number(cfg.uiScale || 100);
  document.documentElement.style.zoom = `${scale}%`;
  document.body.classList.toggle('handheld-mode', Boolean(cfg.handheldMode));

  const scaleSlider = $('setting-ui-scale');
  if (scaleSlider) scaleSlider.value = String(scale);
  const scaleVal = $('setting-ui-scale-value');
  if (scaleVal) scaleVal.textContent = `${scale}%`;
  const autoJava = $('toggle-auto-java');
  if (autoJava) autoJava.checked = cfg.autoJava !== false;
  const autoPackMods = $('toggle-auto-update-pack-mods');
  if (autoPackMods) autoPackMods.checked = cfg.autoUpdatePackMods !== false;
  const fastLocal = $('toggle-fast-localhost');
  if (fastLocal) fastLocal.checked = cfg.fastLaunchLocalhost !== false;
  const offlineMode = $('toggle-offline-mode');
  if (offlineMode) offlineMode.checked = Boolean(cfg.offlineMode);
  const handheld = $('toggle-handheld-mode');
  if (handheld) handheld.checked = Boolean(cfg.handheldMode);

  const syncEn = $('toggle-sync-enabled');
  if (syncEn) syncEn.checked = Boolean(cfg.syncSettings?.enabled);
  const syncOpt = $('chk-sync-options');
  if (syncOpt) syncOpt.checked = cfg.syncSettings?.optionsTxt !== false;
  const syncSrv = $('chk-sync-servers');
  if (syncSrv) syncSrv.checked = cfg.syncSettings?.serversDat !== false;
  const syncHot = $('chk-sync-hotbar');
  if (syncHot) syncHot.checked = cfg.syncSettings?.hotbarNbt !== false;
  const syncNeon = $('chk-sync-neon');
  if (syncNeon) syncNeon.checked = cfg.syncSettings?.neonClientConfig !== false;

  document.querySelectorAll('.theme-swatch').forEach((btn) => {
    btn.classList.toggle('active', btn.dataset.themeId === theme);
  });
}

async function loadToolsView() {
  renderStarterPresets();
  await Promise.all([
    loadExternalImporters(),
    loadSnapshotsList(),
    runConflictCheck(),
    runCrashAnalysis(true),
    loadNeonExportsList(),
    loadWorldsTools(),
  ]);
}

function renderStarterPresets() {
  const list = $('presets-list');
  if (!list) return;
  const presets = state.boot?.instancePresets || [];
  list.textContent = '';
  for (const pr of presets) {
    const row = document.createElement('div');
    row.className = 'tool-item';
    const info = document.createElement('div');
    const title = document.createElement('div');
    title.className = 'tool-item-title';
    title.textContent = pr.name;
    const sub = document.createElement('div');
    sub.className = 'tool-item-sub';
    sub.textContent = pr.summary;
    info.append(title, sub);
    const actions = document.createElement('div');
    actions.className = 'inline-btn-group';
    const applyBtn = document.createElement('button');
    applyBtn.className = 'glass-pill-btn glass-pill-sm';
    applyBtn.textContent = 'Apply';
    applyBtn.addEventListener('click', async () => {
      const res = await api.applyStarterPreset({ presetId: pr.id, createNewPack: false });
      state.boot.config = res.config;
      state.packsState = res.packs;
      state.activePackContents = res.activePackContents;
      showToast(`Applied "${pr.name}" preset!`, 'success');
      renderAll();
    });
    const newBtn = document.createElement('button');
    newBtn.className = 'glass-pill-btn glass-pill-sm glass-pill-emerald';
    newBtn.textContent = '+ New Pack';
    newBtn.addEventListener('click', async () => {
      const res = await api.applyStarterPreset({ presetId: pr.id, createNewPack: true, packName: pr.name });
      state.boot.config = res.config;
      state.packsState = res.packs;
      state.activePackContents = res.activePackContents;
      showToast(`Created isolated pack "${pr.name}"!`, 'success');
      renderAll();
    });
    actions.append(applyBtn, newBtn);
    row.append(info, actions);
    list.appendChild(row);
  }
}

async function loadExternalImporters() {
  const list = $('importers-list');
  if (!list) return;
  const items = await api.discoverExternalInstances();
  list.textContent = '';
  if (!items.length) {
    const p = document.createElement('p');
    p.className = 'section-desc';
    p.textContent = 'No Prism, Modrinth App, ATLauncher, or CurseForge instances detected automatically. Use "Browse Folder..." to import any instance directory.';
    list.appendChild(p);
    return;
  }
  for (const inst of items) {
    const row = document.createElement('div');
    row.className = 'tool-item';
    const info = document.createElement('div');
    const title = document.createElement('div');
    title.className = 'tool-item-title';
    title.textContent = `${inst.name} (${inst.launcher})`;
    const sub = document.createElement('div');
    sub.className = 'tool-item-sub';
    sub.textContent = `MC ${inst.mcVersion} · ${inst.modCount} mods`;
    info.append(title, sub);
    const btn = document.createElement('button');
    btn.className = 'glass-pill-btn glass-pill-sm glass-pill-emerald';
    btn.textContent = 'Import';
    btn.addEventListener('click', async () => {
      try {
        const res = await api.importExternalInstance({
          sourceDir: inst.instanceDir,
          name: inst.name,
          launcher: inst.launcher,
          mcVersion: inst.mcVersion,
        });
        if (!res.canceled) {
          state.packsState = res.packs;
          state.activePackContents = res.activePackContents;
          showToast(`Imported "${res.pack.name}" read-only!`, 'success');
          renderAll();
        }
      } catch (err) {
        showToast(err.message || 'Import failed', 'error');
      }
    });
    row.append(info, btn);
    list.appendChild(row);
  }
}

async function loadSnapshotsList() {
  const list = $('snapshots-list');
  if (!list) return;
  const snaps = await api.listSnapshots();
  list.textContent = '';
  if (!snaps.length) {
    const p = document.createElement('p');
    p.className = 'section-desc';
    p.textContent = 'No snapshots yet. Click "+ Create Snapshot" or sync the performance pack to auto-snapshot.';
    list.appendChild(p);
    return;
  }
  for (const snap of snaps) {
    const row = document.createElement('div');
    row.className = 'tool-item';
    const info = document.createElement('div');
    const title = document.createElement('div');
    title.className = 'tool-item-title';
    title.textContent = `${snap.label} · ${new Date(snap.createdAt).toLocaleString()}`;
    const sub = document.createElement('div');
    sub.className = 'tool-item-sub';
    sub.textContent = `${snap.modsCount} mods · ${snap.configCount} config files`;
    info.append(title, sub);
    const btn = document.createElement('button');
    btn.className = 'glass-pill-btn glass-pill-sm';
    btn.textContent = 'Rollback';
    btn.addEventListener('click', async () => {
      try {
        const res = await api.restoreSnapshot(snap.id);
        state.packsState = res.packs;
        state.activePackContents = res.activePackContents;
        showToast(`Rolled back to snapshot "${snap.label}"!`, 'success');
        renderAll();
      } catch (err) {
        showToast(err.message || 'Rollback failed', 'error');
      }
    });
    row.append(info, btn);
    list.appendChild(row);
  }
}

async function runConflictCheck() {
  const list = $('conflicts-list');
  if (!list) return;
  const res = await api.analyzeModConflicts();
  list.textContent = '';
  if (!res.issues.length) {
    const p = document.createElement('p');
    p.className = 'section-desc';
    p.textContent = `Scanned ${res.scanned} mod JAR(s) — zero duplicates or declared conflicts found.`;
    list.appendChild(p);
    return;
  }
  for (const iss of res.issues) {
    const div = document.createElement('div');
    div.className = `issue-pill ${iss.severity === 'error' ? 'error' : ''}`;
    div.textContent = iss.message;
    list.appendChild(div);
  }
}

async function handleCrashFixAction(action) {
  try {
    if (action === 'auto-tune-ram') {
      const res = await api.autoTuneJvm({ apply: true });
      state.boot.config = res.config;
      showToast(`Auto-tuned RAM to ${res.tuned.recommendedRamGb} GB & ${res.tuned.presetName}.`, 'success');
      renderAll();
    } else if (action === 'auto-select-java') {
      await patchConfig({ autoJava: true, javaPath: '' });
      showToast('Enabled Auto-Java selection.', 'success');
    } else if (action === 'open-java') {
      switchTab('java');
    } else if (action === 'scan-mods') {
      await runConflictCheck();
      showToast('Scanned mod dependencies & conflicts.', 'info');
    } else if (action === 'update-mods') {
      switchTab('versions');
      await checkActiveModUpdates();
    } else if (action === 'disable-duplicates') {
      const res = await api.disableDuplicateMods();
      state.packsState = res.packs;
      state.activePackContents = res.activePackContents;
      await runConflictCheck();
      showToast(`Disabled ${res.disabled.length} duplicate mod(s).`, 'success');
      renderAll();
    } else if (action === 'open-shaders') {
      state.inspectorFolder = 'shaderpacks';
      switchTab('versions');
      renderMyPacksAndInspector();
    }
  } catch (err) {
    showToast(err.message || 'Crash fix action failed', 'error');
  }
}

function renderCrashAnalysis(data) {
  const box = $('crash-analysis-box');
  if (!box) return;
  box.textContent = '';
  if (!data) {
    const p = document.createElement('p');
    p.className = 'section-desc';
    p.textContent = 'No crash reports found for this instance.';
    box.appendChild(p);
    return;
  }
  const h = document.createElement('strong');
  h.textContent = `${data.title} (${data.source})`;
  const rec = document.createElement('div');
  rec.className = 'tool-item-sub';
  rec.style.marginTop = '4px';
  rec.textContent = data.recommendation;
  box.append(h, rec);
  if (data.culprits && data.culprits.length) {
    const c = document.createElement('div');
    c.style.marginTop = '6px';
    c.textContent = `Suspected culprit mod(s): ${data.culprits.join(', ')}`;
    box.appendChild(c);
  }
  if (Array.isArray(data.fixes) && data.fixes.length) {
    const fixRow = document.createElement('div');
    fixRow.className = 'inline-btn-group';
    fixRow.style.marginTop = '8px';
    fixRow.style.flexWrap = 'wrap';
    for (const fix of data.fixes) {
      const b = document.createElement('button');
      b.className = 'glass-pill-btn glass-pill-sm glass-pill-emerald';
      b.textContent = fix.label;
      b.addEventListener('click', () => handleCrashFixAction(fix.action));
      fixRow.appendChild(b);
    }
    box.appendChild(fixRow);
  }
  if (data.excerpt) {
    const pre = document.createElement('pre');
    pre.textContent = data.excerpt;
    box.appendChild(pre);
  }
}

async function runCrashAnalysis(silent = false) {
  const data = await api.analyzeLatestCrash();
  renderCrashAnalysis(data);
  if (!silent && !data) showToast('No crash reports found for active instance.', 'info');
}

async function loadNeonExportsList() {
  const listEl = $('exports-list');
  if (!listEl) return;
  const exportsList = await api.listNeonExports();
  listEl.textContent = '';
  if (!exportsList.length) {
    const p = document.createElement('p');
    p.className = 'section-desc';
    p.textContent = 'No Neon waypoints, stashes, or packet logs found yet for the active instance.';
    listEl.appendChild(p);
    return;
  }
  for (const exp of exportsList.slice(0, 20)) {
    const row = document.createElement('div');
    row.className = 'tool-item';
    const info = document.createElement('div');
    const title = document.createElement('div');
    title.className = 'tool-item-title';
    title.textContent = exp.name;
    const sub = document.createElement('div');
    sub.className = 'tool-item-sub';
    sub.textContent = `${exp.kind.toUpperCase()} · ${(exp.size / 1024).toFixed(1)} KB`;
    info.append(title, sub);
    const btn = document.createElement('button');
    btn.className = 'glass-pill-btn glass-pill-sm';
    btn.textContent = 'View';
    btn.addEventListener('click', async () => {
      try {
        const res = await api.readNeonExport(exp.path);
        const wrap = $('export-viewer-wrap');
        $('export-viewer-name').textContent = res.name + (res.truncated ? ' (tail 256 KB)' : '');
        $('export-viewer-pre').textContent = res.parsed ? JSON.stringify(res.parsed, null, 2) : (res.text || '');
        if (wrap) wrap.hidden = false;
      } catch (err) {
        showToast(err.message || 'Could not read export file', 'error');
      }
    });
    row.append(info, btn);
    listEl.appendChild(row);
  }
}

async function loadWorldsTools() {
  const listEl = $('worlds-list');
  const backupsEl = $('world-backups-list');
  const targetSel = $('world-migrate-target');
  if (!listEl || !backupsEl || !targetSel) return;

  const data = await api.listWorlds({});
  state.selectedWorldName = state.selectedWorldName || data.worlds?.[0]?.name || '';

  const packs = (state.packsState?.packs || []).filter((p) => p.id !== state.packsState?.activePackId);
  targetSel.textContent = '';
  if (!packs.length) {
    const opt = document.createElement('option');
    opt.value = '';
    opt.textContent = 'Create another pack to migrate';
    targetSel.appendChild(opt);
  } else {
    for (const p of packs) {
      const opt = document.createElement('option');
      opt.value = p.id;
      opt.textContent = `Migrate to: ${p.name}`;
      targetSel.appendChild(opt);
    }
  }

  listEl.textContent = '';
  if (!data.worlds?.length) {
    const p = document.createElement('p');
    p.className = 'section-desc';
    p.textContent = 'No singleplayer saves in this instance yet.';
    listEl.appendChild(p);
  } else {
    for (const w of data.worlds) {
      const row = document.createElement('div');
      row.className = `tool-item${state.selectedWorldName === w.name ? ' active' : ''}`;
      const info = document.createElement('div');
      const title = document.createElement('div');
      title.className = 'tool-item-title';
      title.textContent = w.name;
      const sub = document.createElement('div');
      sub.className = 'tool-item-sub';
      sub.textContent = `${(w.size / (1024 * 1024)).toFixed(2)} MB · ${new Date(w.mtimeMs || Date.now()).toLocaleDateString()}`;
      info.append(title, sub);
      const btns = document.createElement('div');
      btns.className = 'inline-btn-group';
      const selBtn = document.createElement('button');
      selBtn.className = `glass-pill-btn glass-pill-sm${state.selectedWorldName === w.name ? ' glass-pill-emerald' : ''}`;
      selBtn.textContent = state.selectedWorldName === w.name ? 'Selected' : 'Select';
      selBtn.addEventListener('click', () => {
        state.selectedWorldName = w.name;
        loadWorldsTools();
      });
      const bkBtn = document.createElement('button');
      bkBtn.className = 'glass-pill-btn glass-pill-sm';
      bkBtn.textContent = 'Backup';
      bkBtn.addEventListener('click', async () => {
        try {
          const res = await api.backupWorld({ worldName: w.name });
          showToast(`Backed up "${res.backup.worldName}" -> ${res.backup.archiveName}`, 'success');
          loadWorldsTools();
        } catch (err) {
          showToast(err.message || 'World backup failed', 'error');
        }
      });
      btns.append(selBtn, bkBtn);
      row.append(info, btns);
      listEl.appendChild(row);
    }
  }

  backupsEl.textContent = '';
  for (const bk of (data.backups || []).slice(0, 6)) {
    const row = document.createElement('div');
    row.className = 'tool-item-sub';
    row.textContent = `Archive: ${bk.archiveName} (${(bk.size / 1024).toFixed(1)} KB)`;
    backupsEl.appendChild(row);
  }
}

// Gamepad & Handheld Controller Navigation Loop
const GAMEPAD_TABS = ['play', 'discover', 'versions', 'screenshots', 'tools', 'java', 'account', 'console', 'settings'];
let gamepadState = { lastMove: 0, prevButtons: [] };
function startGamepadLoop() {
  const step = () => {
    const pads = navigator.getGamepads ? navigator.getGamepads() : [];
    const pad = pads && Array.from(pads).find((p) => p && p.connected);
    if (pad) {
      const now = performance.now();
      const pressed = (idx) => Boolean(pad.buttons[idx]?.pressed);
      const justPressed = (idx) => pressed(idx) && !gamepadState.prevButtons[idx];

      // LB (4) / RB (5): switch sidebar tabs
      if (justPressed(4) || justPressed(5)) {
        const activeBtn = document.querySelector('.rail-btn.active');
        const curIdx = Math.max(0, GAMEPAD_TABS.indexOf(activeBtn?.dataset.tab || 'play'));
        const nextIdx = (curIdx + (justPressed(5) ? 1 : -1) + GAMEPAD_TABS.length) % GAMEPAD_TABS.length;
        switchTab(GAMEPAD_TABS[nextIdx]);
      }

      // D-pad / left stick navigation
      const dy = (pressed(13) || pad.axes[1] > 0.6) ? 1 : ((pressed(12) || pad.axes[1] < -0.6) ? -1 : 0);
      const dx = (pressed(15) || pad.axes[0] > 0.6) ? 1 : ((pressed(14) || pad.axes[0] < -0.6) ? -1 : 0);
      if ((dy !== 0 || dx !== 0) && now - gamepadState.lastMove > 180) {
        gamepadState.lastMove = now;
        const focusables = Array.from(document.querySelectorAll('.view.active button:not([disabled]), .view.active input:not([disabled]), .view.active [tabindex]'))
          .filter((el) => el.offsetParent !== null);
        if (focusables.length) {
          const cur = focusables.indexOf(document.activeElement);
          const next = (cur + (dy || dx) + focusables.length) % focusables.length;
          document.querySelectorAll('.gamepad-focus').forEach((el) => el.classList.remove('gamepad-focus'));
          focusables[next].classList.add('gamepad-focus');
          focusables[next].focus();
          focusables[next].scrollIntoView({ block: 'nearest', behavior: 'smooth' });
        }
      }

      // A (0): activate focused element
      if (justPressed(0) && document.activeElement) {
        document.activeElement.click();
      }
      // B (1): close lightbox or go home
      if (justPressed(1)) {
        const lb = $('shots-lightbox');
        if (lb && !lb.hidden) lb.hidden = true;
        else switchTab('play');
      }

      gamepadState.prevButtons = pad.buttons.map((b) => Boolean(b?.pressed));
    }
    requestAnimationFrame(step);
  };
  requestAnimationFrame(step);
}

function bindPowerToolsAndAppearance() {
  $('btn-tools-refresh')?.addEventListener('click', loadToolsView);
  $('btn-exports-refresh')?.addEventListener('click', loadNeonExportsList);
  $('btn-worlds-refresh')?.addEventListener('click', loadWorldsTools);
  $('btn-world-migrate')?.addEventListener('click', async () => {
    const worldName = state.selectedWorldName;
    const targetPackId = $('world-migrate-target')?.value;
    if (!worldName || !targetPackId) {
      showToast('Select a world and a target modpack first.', 'error');
      return;
    }
    try {
      const res = await api.migrateWorld({
        sourcePackId: state.packsState?.activePackId,
        targetPackId,
        worldName,
      });
      showToast(`Migrated world "${res.worldName}" into target pack!`, 'success');
    } catch (err) {
      if (String(err.message || '').includes('already has a world') && confirm(`${err.message}\n\nOverwrite with automatic backup?`)) {
        const res = await api.migrateWorld({
          sourcePackId: state.packsState?.activePackId,
          targetPackId,
          worldName,
          overwrite: true,
        });
        showToast(`Migrated "${res.worldName}" (existing destination backed up).`, 'success');
      } else {
        showToast(err.message || 'World migration failed', 'error');
      }
    }
  });
  $('btn-import-browse')?.addEventListener('click', async () => {
    try {
      const res = await api.importExternalInstance({ sourceDir: '__pick__' });
      if (!res.canceled) {
        state.packsState = res.packs;
        state.activePackContents = res.activePackContents;
        showToast(`Imported "${res.pack.name}" read-only!`, 'success');
        renderAll();
      }
    } catch (err) {
      showToast(err.message || 'Import failed', 'error');
    }
  });
  $('btn-snapshot-create')?.addEventListener('click', async () => {
    const res = await api.createSnapshot('manual');
    showToast(`Snapshot created (${res.snapshot.modsCount} mods).`, 'success');
    loadSnapshotsList();
  });
  $('btn-check-conflicts')?.addEventListener('click', async () => {
    await runConflictCheck();
    showToast('Mod conflict & dependency scan complete.', 'info');
  });
  $('btn-disable-duplicates')?.addEventListener('click', async () => {
    const res = await api.disableDuplicateMods();
    state.packsState = res.packs;
    state.activePackContents = res.activePackContents;
    await runConflictCheck();
    showToast(`Disabled ${res.disabled.length} duplicate mod JAR(s).`, 'success');
    renderAll();
  });
  $('btn-analyze-crash')?.addEventListener('click', () => runCrashAnalysis(false));

  // Cross-Instance Sync toggles & actions
  const updateSyncCfg = async () => {
    const res = await api.updateConfig({
      syncSettings: {
        enabled: $('toggle-sync-enabled').checked,
        optionsTxt: $('chk-sync-options').checked,
        serversDat: $('chk-sync-servers').checked,
        hotbarNbt: $('chk-sync-hotbar').checked,
        neonClientConfig: $('chk-sync-neon')?.checked !== false,
      },
    });
    state.boot.config = res.config;
  };
  ['toggle-sync-enabled', 'chk-sync-options', 'chk-sync-servers', 'chk-sync-hotbar', 'chk-sync-neon'].forEach((id) => {
    $(id)?.addEventListener('change', updateSyncCfg);
  });
  $('btn-sync-capture')?.addEventListener('click', async () => {
    const res = await api.syncSettingsNow('capture');
    showToast(`Captured ${res.captured.length} settings file(s).`, 'success');
  });
  $('btn-sync-push')?.addEventListener('click', async () => {
    const res = await api.syncSettingsNow('push');
    showToast(`Synced ${res.count} file(s) across all instances.`, 'success');
  });

  // Storage Deduplication & Desktop Shortcuts
  $('btn-dedupe-run')?.addEventListener('click', async () => {
    const res = await api.deduplicateStorage();
    const mb = (res.bytesSaved / (1024 * 1024)).toFixed(2);
    $('dedupe-result-text').textContent = `Scanned ${res.filesScanned} JARs · Deduplicated ${res.filesDeduplicated} · Saved ${mb} MB.`;
    showToast(`Deduplication complete (${mb} MB saved).`, 'success');
  });
  $('btn-shortcut-pack')?.addEventListener('click', async () => {
    const res = await api.createDesktopShortcut({});
    showToast(`Desktop shortcut created: ${res.filePath}`, 'success');
  });

  // Phase 4 Settings: Theme, UI Scale, Auto-Java, Handheld Mode
  document.querySelectorAll('.theme-swatch').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const res = await api.updateConfig({ theme: btn.dataset.themeId });
      state.boot.config = res.config;
      applyAppearanceFromConfig();
    });
  });
  $('setting-ui-scale')?.addEventListener('input', (e) => {
    const v = Number(e.target.value);
    $('setting-ui-scale-value').textContent = `${v}%`;
    document.documentElement.style.zoom = `${v}%`;
  });
  $('setting-ui-scale')?.addEventListener('change', async (e) => {
    const res = await api.updateConfig({ uiScale: Number(e.target.value) });
    state.boot.config = res.config;
  });
  $('toggle-auto-java')?.addEventListener('change', async (e) => {
    const res = await api.updateConfig({ autoJava: e.target.checked });
    state.boot.config = res.config;
  });
  $('toggle-handheld-mode')?.addEventListener('change', async (e) => {
    const res = await api.updateConfig({ handheldMode: e.target.checked });
    state.boot.config = res.config;
    applyAppearanceFromConfig();
  });
  $('toggle-fast-localhost')?.addEventListener('change', async (e) => {
    const res = await api.updateConfig({ fastLaunchLocalhost: e.target.checked });
    state.boot.config = res.config;
  });
  $('toggle-offline-mode')?.addEventListener('change', async (e) => {
    const res = await api.updateConfig({ offlineMode: e.target.checked });
    state.boot.config = res.config;
  });

  api.onGameCrash?.((analysis) => {
    renderCrashAnalysis(analysis);
    showToast(`Crash detected: ${analysis.title} — open Power Tools to view culprit.`, 'error');
  });

  startGamepadLoop();
}

async function init() {
  bindEvents();
  bindExtras();
  bindPowerToolsAndAppearance();

  state.boot = await api.bootstrap();
  state.installed = state.boot.installedState;
  state.auth = state.boot.auth || { activeAccountId: null, accounts: [] };
  state.packsState = state.boot.packs || { activePackId: 'neon-performance', packs: [] };
  state.activePackContents = state.boot.activePackContents || { mods: [], shaderpacks: [], resourcepacks: [], datapacks: [] };
  state.javaRuntimes = state.boot.javaRuntimes || [];
  state.jvmPresets = state.boot.jvmPresets || [];
  state.systemJavas = state.boot.systemJavas || [];
  state.neonProfiles = state.boot.neonProfiles || [];
  state.gameRunning = state.boot.isGameRunning;
  populateServerProfileSelect();
  await loadActiveAccountSkin();
  renderAll();

  appendLog({
    ts: new Date().toLocaleTimeString('en-GB', { hour12: false }),
    level: 'success',
    message: `Neon Client Launcher v${state.boot.launcherVersion} ready (${state.boot.platform}/${state.boot.arch}).`,
  });

  if (state.boot.pendingCliLaunch) {
    const cli = state.boot.pendingCliLaunch;
    await api.clearCliLaunch();
    if (cli.packId && cli.packId !== state.packsState.activePackId) {
      try {
        const res = await api.setActivePack(cli.packId);
        state.packsState = res.packs;
        state.activePackContents = res.activePackContents;
        renderAll();
      } catch { /* ignore */ }
    }
    handleLaunch(null, cli.quickPlay || '');
  }

  if (!state.boot.config?.offlineMode) {
    await refreshModReleases(true);
    if (state.boot.config.autoCheckLauncherUpdates) {
      await checkLauncherUpdates(true);
    }
  }
}

init().catch((err) => {
  console.error(err);
  showToast(err.message || 'Launcher failed to initialize', 'error');
});
