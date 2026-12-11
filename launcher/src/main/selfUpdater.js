const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const { spawn } = require('node:child_process');
const { fetchJson, downloadFile, compareVersions } = require('./utils');

const GITHUB_RELEASES_API = 'https://api.github.com/repos/LoyalEurofighter/Neon-Client/releases?per_page=30';

/**
 * Selects the newest launcher release (tag starting with "launcher-v")
 * and picks the matching installer/binary for the current OS & packaging format.
 */
function pickLauncherUpdate(rawReleases, currentVersion, platform = process.platform, env = process.env) {
  if (!Array.isArray(rawReleases)) return null;

  const launcherReleases = rawReleases
    .filter((r) => r && !r.draft && /^launcher-v/i.test(String(r.tag_name || '')))
    .sort((a, b) => compareVersions(b.tag_name, a.tag_name));

  if (launcherReleases.length === 0) return null;
  const latest = launcherReleases[0];
  const latestVersion = String(latest.tag_name).replace(/^launcher-v/i, '');

  if (compareVersions(latestVersion, currentVersion) <= 0) {
    return {
      updateAvailable: false,
      currentVersion,
      latestVersion,
      tag: latest.tag_name,
      htmlUrl: latest.html_url || '',
      notes: latest.body || '',
      asset: null,
    };
  }

  const assets = Array.isArray(latest.assets) ? latest.assets : [];
  let asset = null;

  if (platform === 'win32') {
    if (env.PORTABLE_EXECUTABLE_FILE) {
      asset = assets.find((a) => /portable.*\.exe$/i.test(a.name));
    }
    if (!asset) {
      asset =
        assets.find((a) => /setup.*\.exe$/i.test(a.name)) ||
        assets.find((a) => /\.exe$/i.test(a.name));
    }
  } else if (platform === 'linux') {
    if (env.FLATPAK_ID) {
      asset = assets.find((a) => /\.flatpak$/i.test(a.name));
    }
    if (!asset && env.APPIMAGE) {
      asset = assets.find((a) => /\.AppImage$/i.test(a.name));
    }
    if (!asset) {
      asset =
        assets.find((a) => /\.AppImage$/i.test(a.name)) ||
        assets.find((a) => /\.flatpak$/i.test(a.name)) ||
        assets.find((a) => /\.pacman$/i.test(a.name)) ||
        assets.find((a) => /\.deb$/i.test(a.name)) ||
        assets.find((a) => /\.tar\.gz$/i.test(a.name));
    }
  }

  return {
    updateAvailable: true,
    currentVersion,
    latestVersion,
    tag: latest.tag_name,
    htmlUrl: latest.html_url || '',
    notes: latest.body || '',
    asset: asset
      ? {
          name: asset.name,
          url: asset.browser_download_url,
          size: asset.size || 0,
        }
      : null,
  };
}

async function checkLauncherUpdate(currentVersion) {
  const raw = await fetchJson(GITHUB_RELEASES_API);
  return pickLauncherUpdate(raw, currentVersion);
}

/**
 * Downloads the launcher update and returns the path ready to apply.
 */
async function downloadLauncherUpdate(updateInfo, onProgress, log) {
  if (!updateInfo || !updateInfo.asset) {
    throw new Error('No downloadable launcher package found for your platform.');
  }

  const platform = process.platform;
  let destPath;

  if (platform === 'linux' && process.env.APPIMAGE && /\.AppImage$/i.test(updateInfo.asset.name)) {
    destPath = `${process.env.APPIMAGE}.update`;
  } else {
    const dir = path.join(os.tmpdir(), 'neon-client-launcher-updates');
    await fs.promises.mkdir(dir, { recursive: true });
    destPath = path.join(dir, updateInfo.asset.name);
  }

  if (log) log(`Downloading launcher update ${updateInfo.tag} (${updateInfo.asset.name})...`);
  await downloadFile(updateInfo.asset.url, destPath, (prog) => {
    if (onProgress) {
      onProgress({
        stage: 'launcher-update',
        label: `Downloading Launcher v${updateInfo.latestVersion}`,
        ...prog,
      });
    }
  });

  if (platform === 'linux') {
    await fs.promises.chmod(destPath, 0o755).catch(() => {});
  }

  if (log) log(`Launcher update downloaded: ${destPath}`);
  return destPath;
}

/**
 * Applies the downloaded launcher update and restarts/exits cleanly.
 */
async function applyLauncherUpdate(downloadedPath, app, shell, log) {
  const platform = process.platform;

  if (platform === 'linux' && process.env.APPIMAGE && downloadedPath.endsWith('.update')) {
    const target = process.env.APPIMAGE;
    if (log) log(`Swapping AppImage in-place and restarting...`);
    await fs.promises.rename(downloadedPath, target);
    spawn(target, [], { detached: true, stdio: 'ignore' }).unref();
    app.quit();
    return { applied: true, mode: 'appimage-swap' };
  }

  if (platform === 'win32' && /\.exe$/i.test(downloadedPath)) {
    if (process.env.PORTABLE_EXECUTABLE_FILE && /portable/i.test(downloadedPath)) {
      const targetExe = process.env.PORTABLE_EXECUTABLE_FILE;
      const scriptPath = path.join(os.tmpdir(), `neon-update-${Date.now()}.cmd`);
      const bat = [
        '@echo off',
        'timeout /t 2 /nobreak >nul',
        `move /y "${downloadedPath}" "${targetExe}" >nul`,
        `start "" "${targetExe}"`,
        'del "%~f0"',
      ].join('\r\n');
      await fs.promises.writeFile(scriptPath, bat, 'utf8');
      spawn('cmd.exe', ['/c', scriptPath], { detached: true, stdio: 'ignore', windowsHide: true }).unref();
      app.quit();
      return { applied: true, mode: 'win-portable-swap' };
    }

    // Standard NSIS installer
    if (log) log(`Launching Windows installer: ${downloadedPath}`);
    spawn(downloadedPath, [], { detached: true, stdio: 'ignore' }).unref();
    app.quit();
    return { applied: true, mode: 'win-installer' };
  }

  // Fallback for Linux .deb / unpackaged dev runs: reveal file in OS file manager
  shell.showItemInFolder(downloadedPath);
  return { applied: false, mode: 'revealed', path: downloadedPath };
}

module.exports = {
  pickLauncherUpdate,
  checkLauncherUpdate,
  downloadLauncherUpdate,
  applyLauncherUpdate,
};
