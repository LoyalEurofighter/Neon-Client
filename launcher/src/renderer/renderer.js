/* ============================================================================
   Neon Client Launcher — Renderer Logic
   ============================================================================ */

const api = window.neonLauncher;

const state = {
  boot: null,
  releases: [],
  latestRelease: null,
  installed: null,
  launcherUpdate: null,
  launcherUpdateReady: false,
  busy: false,
  gameRunning: false,
  logs: [],
};

const $ = (id) => document.getElementById(id);

// ---- Navigation Pill Indicator ----
function positionNavIndicator(activeBtn) {
  const indicator = $('nav-indicator');
  if (!indicator || !activeBtn) return;
  const bar = activeBtn.parentElement;
  const barRect = bar.getBoundingClientRect();
  const btnRect = activeBtn.getBoundingClientRect();
  indicator.style.width = `${btnRect.width}px`;
  indicator.style.transform = `translate3d(${btnRect.left - barRect.left - 3}px, 0, 0)`;
}

function switchTab(tabName) {
  document.querySelectorAll('.nav-tab').forEach((btn) => {
    const isActive = btn.dataset.tab === tabName;
    btn.classList.toggle('active', isActive);
    btn.setAttribute('aria-selected', String(isActive));
    if (isActive) positionNavIndicator(btn);
  });

  document.querySelectorAll('.view').forEach((view) => {
    view.classList.toggle('active', view.id === `view-${tabName}`);
  });

  if (tabName === 'console') {
    $('console-dot').hidden = true;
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
  }, 3200);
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

// ---- Safe Markdown-Lite Release Notes Renderer ----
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
  // Parse **bold** and `code` safely via DOM nodes (zero innerHTML XSS)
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

// ---- Sync UI from State ----
function renderAll() {
  if (!state.boot) return;
  const { config, mcVersion, launcherVersion, platform, totalRamGb, javaInfo, installs } = state.boot;

  $('launcher-version-tag').textContent = `v${launcherVersion}`;
  $('platform-meta').textContent = `${platform === 'win32' ? 'Windows' : 'Linux'} · x64`;
  $('java-detected-meta').textContent = javaInfo ? `Detected Java ${javaInfo.major}` : 'Java 21 not detected';

  // Mode chip
  const isDirect = config.launchMode === 'direct';
  $('mc-mode-text').textContent = isDirect ? `Direct Launch (${config.username})` : 'Sync & Open Launcher';
  $('username-setting-block').style.display = isDirect ? 'flex' : 'none';

  // Installed state
  const installedTag = state.installed?.installedTag || null;
  $('installed-version-label').textContent = installedTag ? `Installed: ${installedTag}` : 'Not installed yet';

  // Status chip
  const led = $('mod-status-led');
  const statusText = $('mod-status-text');
  led.classList.remove('ok', 'update');

  if (state.latestRelease) {
    if (!installedTag) {
      led.classList.add('update');
      statusText.textContent = `Ready to install · ${state.latestRelease.tag}`;
    } else if (installedTag !== state.latestRelease.tag && config.selectedVersion === 'latest') {
      led.classList.add('update');
      statusText.textContent = `Update available: ${installedTag} → ${state.latestRelease.tag}`;
    } else {
      led.classList.add('ok');
      statusText.textContent = `Up to date · ${installedTag}`;
    }
  } else {
    statusText.textContent = installedTag ? `Installed · ${installedTag}` : 'Offline / checking releases...';
  }

  // Play version select
  const sel = $('play-version-select');
  sel.textContent = '';
  const latestOpt = document.createElement('option');
  latestOpt.value = 'latest';
  latestOpt.textContent = state.latestRelease
    ? `Latest Release (${state.latestRelease.tag} · Auto-Update)`
    : 'Latest Release (Auto-Update)';
  sel.appendChild(latestOpt);

  for (const rel of state.releases) {
    const opt = document.createElement('option');
    opt.value = rel.tag;
    opt.textContent = `${rel.tag}${rel.jarAsset ? '' : ' (building...)'}`;
    sel.appendChild(opt);
  }
  sel.value = config.selectedVersion || 'latest';

  // Companion toggles
  document.querySelectorAll('[data-companion]').forEach((chk) => {
    const key = chk.dataset.companion;
    chk.checked = Boolean(config.companions?.[key]);
  });

  // Launch button state
  const launchBtn = $('btn-launch');
  const killBtn = $('btn-kill-game');
  if (state.gameRunning) {
    launchBtn.disabled = true;
    $('btn-launch-label').textContent = 'MINECRAFT RUNNING';
    $('btn-launch-sub').textContent = 'Check Console tab for live output';
    killBtn.hidden = false;
  } else if (state.busy) {
    launchBtn.disabled = true;
    $('btn-launch-label').textContent = 'SYNCING...';
    $('btn-launch-sub').textContent = 'Updating mods & Fabric profile';
    killBtn.hidden = true;
  } else {
    launchBtn.disabled = false;
    $('btn-launch-label').textContent = installedTag ? 'LAUNCH NEON' : 'INSTALL & LAUNCH';
    $('btn-launch-sub').textContent = `MC ${mcVersion} · Fabric · ${config.ramGb} GB RAM`;
    killBtn.hidden = true;
  }

  // Settings form values
  $('setting-launch-mode').value = config.launchMode;
  $('setting-username').value = config.username || 'NeonPlayer';
  $('setting-mc-dir').value = config.minecraftDir || '';

  const installsSel = $('setting-detected-installs');
  installsSel.textContent = '';
  for (const inst of installs || []) {
    const opt = document.createElement('option');
    opt.value = inst.path;
    opt.textContent = `${inst.label}`;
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

  // Versions tab
  renderVersionsList();
  renderReleaseNotes(state.latestRelease);
}

function renderVersionsList() {
  const list = $('versions-list');
  list.textContent = '';
  $('versions-count-meta').textContent = `${state.releases.length} releases`;

  if (state.releases.length === 0) {
    const empty = document.createElement('div');
    empty.className = 'empty-state';
    empty.textContent = 'No releases loaded yet. Click Refresh List.';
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
    const dateStr = rel.publishedAt ? new Date(rel.publishedAt).toLocaleDateString() : '';
    const sizeMb = rel.jarAsset ? `${(rel.jarAsset.size / (1024 * 1024)).toFixed(2)} MB` : 'JAR pending CI';
    sub.textContent = `${rel.tag} · ${sizeMb}${dateStr ? ` · ${dateStr}` : ''}`;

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
  $('launch-progress').hidden = false;
  renderAll();
  try {
    const res = await api.installMod(tag);
    state.installed = res.installed;
    showToast(`Installed Neon-Client ${res.release.tag}`, 'success');
  } catch (err) {
    showToast(err.message || 'Install failed', 'error');
  } finally {
    state.busy = false;
    setTimeout(() => {
      if (!state.busy) $('launch-progress').hidden = true;
    }, 1200);
    renderAll();
  }
}

async function handleLaunch() {
  if (state.busy || state.gameRunning) return;
  state.busy = true;
  $('launch-progress').hidden = false;
  $('progress-label').textContent = 'Preparing Neon Client...';
  $('progress-percent').textContent = '0%';
  $('progress-fill').style.width = '5%';
  renderAll();

  try {
    const res = await api.launchGame();
    if (res.installed) state.installed = res.installed;
    if (res.mode === 'official') {
      showToast(`Neon Client synced! Opened ${res.launcher || 'Minecraft Launcher'}.`, 'success');
    } else {
      state.gameRunning = true;
      showToast('Minecraft 1.21.11 launched with Neon Client!', 'success');
    }
  } catch (err) {
    showToast(err.message || 'Launch failed', 'error');
    appendLog({ ts: new Date().toLocaleTimeString('en-GB', { hour12: false }), level: 'error', message: err.message });
  } finally {
    state.busy = false;
    setTimeout(() => {
      if (!state.busy) $('launch-progress').hidden = true;
    }, 1600);
    renderAll();
  }
}

async function patchConfig(patch) {
  const res = await api.updateConfig(patch);
  state.boot.config = res.config;
  state.installed = res.installedState;
  renderAll();
}

// ---- Wire Events ----
function bindEvents() {
  $('btn-minimize').addEventListener('click', () => api.window.minimize());
  $('btn-maximize').addEventListener('click', () => api.window.maximize());
  $('btn-close').addEventListener('click', () => api.window.close());

  document.querySelectorAll('.nav-tab').forEach((btn) => {
    btn.addEventListener('click', () => switchTab(btn.dataset.tab));
  });
  window.addEventListener('resize', () => {
    const active = document.querySelector('.nav-tab.active');
    if (active) positionNavIndicator(active);
  });

  // Play view
  $('btn-launch').addEventListener('click', handleLaunch);
  $('btn-kill-game').addEventListener('click', () => api.killGame());
  $('btn-check-updates-quick').addEventListener('click', async () => {
    await refreshModReleases(false);
    await checkLauncherUpdates(true);
  });

  $('play-version-select').addEventListener('change', (e) => {
    patchConfig({ selectedVersion: e.target.value });
  });

  document.querySelectorAll('[data-companion]').forEach((chk) => {
    chk.addEventListener('change', (e) => {
      patchConfig({ companions: { [e.target.dataset.companion]: e.target.checked } });
    });
  });

  $('btn-open-release-url').addEventListener('click', () => {
    const url = state.latestRelease?.htmlUrl || 'https://github.com/LoyalEurofighter/Neon-Client/releases';
    api.openExternal(url);
  });
  $('btn-open-mods-folder').addEventListener('click', () => api.openFolder('mods'));
  $('btn-open-profiles-folder').addEventListener('click', () => api.openFolder('profiles'));

  // Versions view
  $('btn-refresh-releases').addEventListener('click', () => refreshModReleases(false));
  $('btn-versions-open-mods').addEventListener('click', () => api.openFolder('mods'));

  // Launcher self-update banner
  $('btn-launcher-update-dismiss').addEventListener('click', () => {
    $('launcher-update-banner').hidden = true;
  });
  $('btn-launcher-update-action').addEventListener('click', async () => {
    const btn = $('btn-launcher-update-action');
    if (!state.launcherUpdateReady) {
      btn.disabled = true;
      btn.textContent = 'Downloading...';
      $('launch-progress').hidden = false;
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

  // Settings view
  $('btn-check-all-updates').addEventListener('click', async () => {
    await refreshModReleases(false);
    await checkLauncherUpdates(false);
  });
  $('setting-launch-mode').addEventListener('change', (e) => patchConfig({ launchMode: e.target.value }));
  $('setting-username').addEventListener('change', (e) => patchConfig({ username: e.target.value.trim() || 'NeonPlayer' }));
  $('setting-detected-installs').addEventListener('change', (e) => {
    if (e.target.value) patchConfig({ minecraftDir: e.target.value });
  });
  $('btn-pick-mc-dir').addEventListener('click', async () => {
    const res = await api.pickMinecraftDir();
    if (res) {
      state.boot.config = res.config;
      state.installed = res.installedState;
      renderAll();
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
      renderAll();
    }
  });
  $('toggle-auto-update-mod').addEventListener('change', (e) => patchConfig({ autoUpdateMod: e.target.checked }));
  $('toggle-auto-check-launcher').addEventListener('change', (e) =>
    patchConfig({ autoCheckLauncherUpdates: e.target.checked })
  );
  $('toggle-close-on-launch').addEventListener('change', (e) => patchConfig({ closeOnLaunch: e.target.checked }));

  // Console view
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
    $('launch-progress').hidden = false;
    $('progress-label').textContent = p.label || 'Working...';
    const pct = Math.max(0, Math.min(100, p.percent || 0));
    $('progress-percent').textContent = `${pct}%`;
    $('progress-fill').style.width = `${pct}%`;
  });
  api.onGameState((s) => {
    state.gameRunning = Boolean(s.running);
    renderAll();
  });
}

// ---- Boot ----
async function init() {
  bindEvents();
  requestAnimationFrame(() => {
    const active = document.querySelector('.nav-tab.active');
    if (active) positionNavIndicator(active);
  });

  state.boot = await api.bootstrap();
  state.installed = state.boot.installedState;
  state.gameRunning = state.boot.isGameRunning;
  renderAll();

  appendLog({
    ts: new Date().toLocaleTimeString('en-GB', { hour12: false }),
    level: 'success',
    message: `Neon Client Launcher v${state.boot.launcherVersion} ready (${state.boot.platform}/${state.boot.arch}).`,
  });

  await refreshModReleases(true);
  if (state.boot.config.autoCheckLauncherUpdates) {
    await checkLauncherUpdates(true);
  }
}

init();
