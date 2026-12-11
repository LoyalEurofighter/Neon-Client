const test = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');

const { compareVersions, parseVersion, getDefaultMinecraftDir } = require('../src/main/utils');
const { parseModReleases } = require('../src/main/modUpdater');
const { pickLauncherUpdate } = require('../src/main/selfUpdater');
const { ruleMatches, mavenCoordinateToPath } = require('../src/main/minecraft');

test('parseVersion and compareVersions handle v-prefixed and launcher-v tags', () => {
  assert.deepEqual(parseVersion('v0.11.0'), [0, 11, 0]);
  assert.deepEqual(parseVersion('launcher-v1.2.3'), [1, 2, 3]);
  assert.ok(compareVersions('v0.11.0', 'v0.10.9') > 0);
  assert.ok(compareVersions('launcher-v1.0.1', '1.0.0') > 0);
  assert.equal(compareVersions('v1.0.0', '1.0.0'), 0);
});

test('parseModReleases excludes launcher-v tags and -sources.jar assets', () => {
  const raw = [
    {
      tag_name: 'launcher-v1.0.0',
      name: 'Launcher v1.0.0',
      assets: [{ name: 'Neon-Client-Launcher-1.0.0-linux-x64.AppImage', browser_download_url: 'https://example/app' }],
    },
    {
      tag_name: 'v0.10.0',
      name: 'Neon-Client v0.10.0',
      assets: [
        { name: 'neon-client-v0.10.0-mc1.21.11-sources.jar', browser_download_url: 'https://example/src.jar' },
        { name: 'neon-client-v0.10.0-mc1.21.11.jar', browser_download_url: 'https://example/010.jar', size: 420000 },
      ],
    },
    {
      tag_name: 'v0.11.0',
      name: 'Neon-Client v0.11.0',
      assets: [
        { name: 'neon-client-v0.11.0-mc1.21.11.jar', browser_download_url: 'https://example/011.jar', size: 510000 },
      ],
    },
  ];

  const parsed = parseModReleases(raw);
  assert.equal(parsed.length, 2);
  assert.equal(parsed[0].tag, 'v0.11.0');
  assert.equal(parsed[0].jarAsset.name, 'neon-client-v0.11.0-mc1.21.11.jar');
  assert.equal(parsed[1].tag, 'v0.10.0');
  assert.equal(parsed[1].jarAsset.name, 'neon-client-v0.10.0-mc1.21.11.jar');
});

test('pickLauncherUpdate selects right Windows and Linux assets and ignores mod releases', () => {
  const raw = [
    {
      tag_name: 'v0.11.0',
      assets: [{ name: 'neon-client-v0.11.0-mc1.21.11.jar', browser_download_url: 'https://example/mod.jar' }],
    },
    {
      tag_name: 'launcher-v1.1.0',
      body: 'Faster glass blur',
      assets: [
        { name: 'Neon-Client-Launcher-1.1.0-linux-x64.AppImage', browser_download_url: 'https://example/linux.AppImage' },
        { name: 'Neon-Client-Launcher-1.1.0-linux-x64.deb', browser_download_url: 'https://example/linux.deb' },
        { name: 'Neon-Client-Launcher-Setup-1.1.0-win-x64.exe', browser_download_url: 'https://example/win-setup.exe' },
        { name: 'Neon-Client-Launcher-Portable-1.1.0-win-x64.exe', browser_download_url: 'https://example/win-portable.exe' },
      ],
    },
  ];

  const linuxUpdate = pickLauncherUpdate(raw, '1.0.0', 'linux', { APPIMAGE: '/home/user/Neon.AppImage' });
  assert.equal(linuxUpdate.updateAvailable, true);
  assert.equal(linuxUpdate.asset.name, 'Neon-Client-Launcher-1.1.0-linux-x64.AppImage');

  const winSetup = pickLauncherUpdate(raw, '1.0.0', 'win32', {});
  assert.equal(winSetup.updateAvailable, true);
  assert.equal(winSetup.asset.name, 'Neon-Client-Launcher-Setup-1.1.0-win-x64.exe');

  const winPortable = pickLauncherUpdate(raw, '1.0.0', 'win32', { PORTABLE_EXECUTABLE_FILE: 'C:\\Neon.exe' });
  assert.equal(winPortable.asset.name, 'Neon-Client-Launcher-Portable-1.1.0-win-x64.exe');

  const upToDate = pickLauncherUpdate(raw, '1.1.0', 'linux', {});
  assert.equal(upToDate.updateAvailable, false);
});

test('OS defaults, Mojang rules, and Maven paths work cross-platform', () => {
  assert.equal(
    getDefaultMinecraftDir('win32', { APPDATA: 'C:\\Users\\Test\\AppData\\Roaming' }, 'C:\\Users\\Test'),
    path.join('C:\\Users\\Test\\AppData\\Roaming', '.minecraft')
  );
  assert.equal(getDefaultMinecraftDir('linux', {}, '/home/tester'), '/home/tester/.minecraft');

  assert.equal(ruleMatches([{ action: 'allow', os: { name: 'linux' } }], 'linux'), true);
  assert.equal(ruleMatches([{ action: 'allow', os: { name: 'osx' } }], 'win32'), false);
  assert.equal(
    mavenCoordinateToPath('net.fabricmc:fabric-loader:0.20.1'),
    'net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1.jar'
  );
});
