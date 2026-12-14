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
  assert.equal(getDefaultMinecraftDir('linux', {}, '/home/tester'), path.join('/home/tester', '.minecraft'));

  assert.equal(ruleMatches([{ action: 'allow', os: { name: 'linux' } }], 'linux'), true);
  assert.equal(ruleMatches([{ action: 'allow', os: { name: 'osx' } }], 'win32'), false);
  assert.equal(
    mavenCoordinateToPath('net.fabricmc:fabric-loader:0.20.1'),
    'net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1.jar'
  );
});

const fs = require('node:fs');
const os = require('node:os');
const { AuthManager, buildMicrosoftAuthUrl, cleanBearerToken, maskToken } = require('../src/main/authManager');
const { validateSkinPng } = require('../src/main/skinManager');
const { COMPANION_MODS, getPerformancePackDefaults } = require('../src/main/modUpdater');

test('Neon Performance Pack includes all verified MC 1.21.11 optimization & security mods', () => {
  const defaults = getPerformancePackDefaults();
  assert.equal(Object.keys(COMPANION_MODS).length, 17);
  assert.equal(defaults.fabricApi, true);
  assert.equal(defaults.sodium, true);
  assert.equal(defaults.lithium, true);
  assert.equal(defaults.ferriteCore, true);
  assert.equal(defaults.immediatelyFast, true);
  assert.equal(defaults.entityCulling, true);
  assert.equal(defaults.moreCulling, true);
  assert.equal(defaults.badOptimizations, true);
  assert.equal(defaults.dynamicFps, true);
  assert.equal(defaults.exploitPreventer, true);
  assert.equal(COMPANION_MODS.exploitPreventer.slug, 'exploitpreventer');
});

test('AuthManager builds valid Microsoft OAuth URL and persists offline/token accounts', async () => {
  const url = buildMicrosoftAuthUrl();
  assert.ok(url.startsWith('https://login.live.com/oauth20_authorize.srf?'));
  assert.ok(url.includes('00000000402b5328'));
  assert.equal(cleanBearerToken('Bearer eyJtest123'), 'eyJtest123');
  assert.equal(maskToken('eyJhbGciOiJIUzI1NiJ9.abcdef'), 'eyJhbG••••cdef');

  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'neon-auth-test-'));
  try {
    const auth = new AuthManager(tmpDir, null);
    const offline = auth.addOfflineAccount('NeonTester');
    assert.equal(offline.account.username, 'NeonTester');
    assert.equal(offline.account.type, 'offline');

    const restored = new AuthManager(tmpDir, null);
    assert.equal(restored.listPublic().accounts.length, 1);
    assert.equal(restored.getActivePublic().username, 'NeonTester');

    const creds = await restored.resolveLaunchCredentials();
    assert.equal(creds.username, 'NeonTester');
    assert.equal(creds.userType, 'legacy');
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('validateSkinPng accepts 64x64 & 64x32 PNG headers and rejects invalid sizes', () => {
  const makeFakePngHeader = (w, h) => {
    const buf = Buffer.alloc(32);
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]).copy(buf, 0);
    buf.writeUInt32BE(w, 16);
    buf.writeUInt32BE(h, 20);
    return buf;
  };

  assert.deepEqual(validateSkinPng(makeFakePngHeader(64, 64)), { width: 64, height: 64 });
  assert.deepEqual(validateSkinPng(makeFakePngHeader(64, 32)), { width: 64, height: 32 });
  assert.throws(() => validateSkinPng(makeFakePngHeader(128, 128)), /Invalid Minecraft skin dimensions/);
  assert.throws(() => validateSkinPng(Buffer.from('not-a-png')), /valid PNG/);
});

const zlib = require('node:zlib');
const { listZipEntries, readZipEntry, extractZipPrefix } = require('../src/main/zipUtils');
const { getTargetSubdir, buildModrinthFacets, buildCurseForgeFallbackCdnUrl } = require('../src/main/contentStore');
const { PackManager } = require('../src/main/packManager');

function buildTestZip(filesMap) {
  const localParts = [];
  const cdParts = [];
  let offset = 0;

  for (const [name, contentBuf] of Object.entries(filesMap)) {
    const nameBuf = Buffer.from(name, 'utf8');
    const compressed = zlib.deflateRawSync(contentBuf);

    const lfh = Buffer.alloc(30);
    lfh.writeUInt32LE(0x04034b50, 0);
    lfh.writeUInt16LE(20, 4);
    lfh.writeUInt16LE(8, 8); // deflate
    lfh.writeUInt32LE(compressed.length, 18);
    lfh.writeUInt32LE(contentBuf.length, 22);
    lfh.writeUInt16LE(nameBuf.length, 26);
    localParts.push(lfh, nameBuf, compressed);

    const cd = Buffer.alloc(46);
    cd.writeUInt32LE(0x02014b50, 0);
    cd.writeUInt16LE(20, 4);
    cd.writeUInt16LE(20, 6);
    cd.writeUInt16LE(8, 10);
    cd.writeUInt32LE(compressed.length, 20);
    cd.writeUInt32LE(contentBuf.length, 24);
    cd.writeUInt16LE(nameBuf.length, 28);
    cd.writeUInt32LE(offset, 42);
    cdParts.push(cd, nameBuf);

    offset += lfh.length + nameBuf.length + compressed.length;
  }

  const cdBuf = Buffer.concat(cdParts);
  const eocd = Buffer.alloc(22);
  eocd.writeUInt32LE(0x06054b50, 0);
  eocd.writeUInt16LE(Object.keys(filesMap).length, 8);
  eocd.writeUInt16LE(Object.keys(filesMap).length, 10);
  eocd.writeUInt32LE(cdBuf.length, 16);
  eocd.writeUInt32LE(offset, 16);

  return Buffer.concat([...localParts, cdBuf, eocd]);
}

test('zipUtils reads DEFLATE entries and safely extracts overrides with Zip-Slip guard', async () => {
  const zipBuf = buildTestZip({
    'modrinth.index.json': Buffer.from(JSON.stringify({ name: 'TestPack', files: [] })),
    'overrides/config/test.txt': Buffer.from('hello-neon'),
    'overrides/../../evil.txt': Buffer.from('blocked'),
  });

  const entries = listZipEntries(zipBuf);
  assert.ok(entries.has('modrinth.index.json'));
  const json = JSON.parse(readZipEntry(zipBuf, 'modrinth.index.json', entries).toString('utf8'));
  assert.equal(json.name, 'TestPack');

  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'neon-zip-test-'));
  try {
    const count = await extractZipPrefix(zipBuf, 'overrides', tmpDir);
    assert.equal(count, 1);
    assert.equal(fs.readFileSync(path.join(tmpDir, 'config', 'test.txt'), 'utf8'), 'hello-neon');
    assert.equal(fs.existsSync(path.resolve(tmpDir, '../../evil.txt')), false);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('contentStore maps folders, Modrinth facets, and CurseForge CDN URLs properly', () => {
  assert.equal(getTargetSubdir('mod'), 'mods');
  assert.equal(getTargetSubdir('shader'), 'shaderpacks');
  assert.equal(getTargetSubdir('resourcepack'), 'resourcepacks');
  assert.ok(buildModrinthFacets('shader', '1.21.11').includes('project_type:shader'));
  assert.equal(
    buildCurseForgeFallbackCdnUrl(5123456, 'cool-shader.zip'),
    'https://edge.forgecdn.net/files/5123/456/cool-shader.zip'
  );
});

test('PackManager creates custom modpacks, toggles/removes files, and imports .mrpack', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'neon-packs-test-'));
  const fakeMcDir = path.join(tmpDir, 'mc');
  try {
    const pm = new PackManager(tmpDir);
    assert.equal(pm.listWithCounts(fakeMcDir).packs.length, 1);

    const created = pm.createCustomPack({ name: 'Wind SMP Pack', includeNeonClient: true }, fakeMcDir);
    assert.equal(created.pack.name, 'Wind SMP Pack');
    assert.equal(created.state.packs.length, 2);

    // Add a fake shader zip and toggle disable/enable + remove
    const shaderPath = path.join(created.pack.gameDir, 'shaderpacks', 'bsl.zip');
    fs.writeFileSync(shaderPath, 'zip');
    let contents = pm.togglePackFile(created.pack.gameDir, 'shaderpacks', 'bsl.zip');
    assert.equal(contents.shaderpacks[0].enabled, false);
    assert.equal(contents.shaderpacks[0].filename, 'bsl.zip.disabled');

    contents = pm.removePackFile(created.pack.gameDir, 'shaderpacks', 'bsl.zip.disabled');
    assert.equal(contents.shaderpacks.length, 0);

    // Import synthetic .mrpack
    const mrpackBuf = buildTestZip({
      'modrinth.index.json': Buffer.from(
        JSON.stringify({ name: 'Pulled Pack', dependencies: { minecraft: '1.21.11' }, files: [] })
      ),
      'overrides/options.txt': Buffer.from('fov:90'),
    });
    const imported = await pm.importModrinthModpack({ mrpackBuffer: mrpackBuf, defaultMcDir: fakeMcDir });
    assert.equal(imported.pack.name, 'Pulled Pack');
    assert.equal(fs.readFileSync(path.join(imported.pack.gameDir, 'options.txt'), 'utf8'), 'fov:90');
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

const {
  JAVA_CATALOG,
  JVM_PRESETS,
  resolveRuntimeDownload,
  findJavaBinaryInDir,
  JavaManager,
} = require('../src/main/javaManager');

test('JavaManager exposes 9 custom runtimes (including GraalVM 21 & 25), resolves OS URLs, and tracks state', async () => {
  assert.equal(JAVA_CATALOG.length, 9);
  assert.ok(JAVA_CATALOG.some((r) => r.id === 'graalvm-21'));
  assert.ok(JAVA_CATALOG.some((r) => r.id === 'graalvm-25'));
  assert.ok(JAVA_CATALOG.some((r) => r.id === 'zulu-21'));
  assert.ok(JVM_PRESETS.length >= 4);

  const g21Linux = await resolveRuntimeDownload('graalvm-21', 'linux');
  assert.equal(g21Linux.ext, 'tar.gz');
  assert.ok(g21Linux.url.includes('graalvm-jdk-21_linux-x64_bin.tar.gz'));

  const g21Win = await resolveRuntimeDownload('graalvm-21', 'win32');
  assert.equal(g21Win.ext, 'zip');
  assert.ok(g21Win.url.includes('graalvm-jdk-21_windows-x64_bin.zip'));

  const g25Linux = await resolveRuntimeDownload('graalvm-25', 'linux');
  assert.ok(g25Linux.url.includes('graalvm-jdk-25_linux-x64_bin.tar.gz'));

  const g25Win = await resolveRuntimeDownload('graalvm-25', 'win32');
  assert.ok(g25Win.url.includes('graalvm-jdk-25_windows-x64_bin.zip'));

  const correttoWin = await resolveRuntimeDownload('corretto-21', 'win32');
  assert.equal(correttoWin.ext, 'zip');
  assert.ok(correttoWin.url.includes('amazon-corretto-21-x64-windows-jdk.zip'));

  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'neon-java-test-'));
  try {
    const exeName = process.platform === 'win32' ? 'java.exe' : 'java';
    const fakeBinDir = path.join(tmpDir, 'runtimes', 'graalvm-21', 'graalvm-jdk-21.0.6', 'bin');
    fs.mkdirSync(fakeBinDir, { recursive: true });
    const fakeJava = path.join(fakeBinDir, exeName);
    fs.writeFileSync(fakeJava, '#!/bin/sh\necho java\n');

    const found = findJavaBinaryInDir(path.join(tmpDir, 'runtimes', 'graalvm-21'));
    assert.equal(found, fakeJava);

    const jm = new JavaManager(tmpDir);
    jm.installed['graalvm-21'] = {
      id: 'graalvm-21',
      name: 'Oracle GraalVM 21',
      version: '21 (latest)',
      major: 21,
      javaPath: fakeJava,
      dir: path.join(tmpDir, 'runtimes', 'graalvm-21'),
    };
    jm.save();

    const reloaded = new JavaManager(tmpDir);
    const catalog = reloaded.getCatalogWithState(fakeJava);
    const g21 = catalog.find((r) => r.id === 'graalvm-21');
    assert.equal(g21.installed, true);
    assert.equal(g21.active, true);
    assert.equal(g21.javaPath, fakeJava);

    reloaded.removeRuntime('graalvm-21');
    assert.equal(fs.existsSync(fakeJava), false);
    assert.equal(reloaded.getCatalogWithState(fakeJava).find((r) => r.id === 'graalvm-21').installed, false);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});


test('server quick-join validation and quickPlay args', () => {
  const { normalizeServer, addServer, removeServer, buildQuickPlayArgs } = require('../src/main/extras');
  assert.equal(normalizeServer({ address: 'Play.Example.net:25565' }).address, 'play.example.net');
  assert.equal(normalizeServer({ address: 'a.b:1234', name: 'X' }).address, 'a.b:1234');
  assert.throws(() => normalizeServer({ address: 'bad host; rm' }));
  assert.throws(() => normalizeServer({ address: 'a.b:99999' }));
  let list = addServer([], { address: 'mc.test' });
  assert.throws(() => addServer(list, { address: 'mc.test' }));
  assert.equal(removeServer(list, list[0].id).length, 0);
  assert.deepEqual(buildQuickPlayArgs('mc.test'), ['--quickPlayMultiplayer', 'mc.test']);
  assert.deepEqual(buildQuickPlayArgs(''), []);
});

test('screenshot listing sorted and path guarded', () => {
  const fs = require('node:fs');
  const os = require('node:os');
  const { listScreenshots, isAllowedScreenshotPath } = require('../src/main/extras');
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'shots-'));
  fs.mkdirSync(path.join(dir, 'screenshots'));
  fs.writeFileSync(path.join(dir, 'screenshots', 'a.png'), 'x');
  fs.writeFileSync(path.join(dir, 'screenshots', 'b.txt'), 'x');
  const src = [{ packId: 'p', packName: 'P', gameDir: dir }];
  const res = listScreenshots(src);
  assert.equal(res.length, 1);
  assert.ok(isAllowedScreenshotPath(res[0].path, src));
  assert.ok(!isAllowedScreenshotPath(path.join(dir, '..', 'evil.png'), src));
});

test('Phase 1: Auto-Java maps MC versions to Java 8 / 17 / 21 and catalog includes Java 8 & 17', () => {
  const { JAVA_CATALOG, recommendedJavaMajorForMc, pickRuntimeIdForMajor } = require('../src/main/javaManager');
  assert.equal(recommendedJavaMajorForMc('1.8.9'), 8);
  assert.equal(recommendedJavaMajorForMc('1.16.5'), 8);
  assert.equal(recommendedJavaMajorForMc('1.18.2'), 17);
  assert.equal(recommendedJavaMajorForMc('1.20.4'), 17);
  assert.equal(recommendedJavaMajorForMc('1.20.5'), 21);
  assert.equal(recommendedJavaMajorForMc('1.21.11'), 21);
  assert.equal(pickRuntimeIdForMajor(8), 'temurin-8');
  assert.equal(pickRuntimeIdForMajor(17), 'temurin-17');
  assert.equal(pickRuntimeIdForMajor(21), 'temurin-21');
  assert.ok(JAVA_CATALOG.some((r) => r.id === 'temurin-8'));
  assert.ok(JAVA_CATALOG.some((r) => r.id === 'temurin-17'));
  assert.ok(JAVA_CATALOG.some((r) => r.id === 'zulu-17'));
});

test('Phase 2: Datapack subdir & read-only external launcher importer', () => {
  const fs = require('node:fs');
  const os = require('node:os');
  const { getTargetSubdir } = require('../src/main/contentStore');
  const { discoverExternalInstances, importExternalInstance } = require('../src/main/importers');
  const { PackManager } = require('../src/main/packManager');

  assert.equal(getTargetSubdir('datapack'), 'datapacks');

  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'neon-imp-'));
  const prismRoot = path.join(tmp, 'PrismLauncher', 'instances');
  const fakeInst = path.join(prismRoot, 'MyPrismPack');
  fs.mkdirSync(path.join(fakeInst, '.minecraft', 'mods'), { recursive: true });
  fs.writeFileSync(path.join(fakeInst, '.minecraft', 'mods', 'sodium-fabric-0.8.jar'), 'jarbytes');
  fs.writeFileSync(path.join(fakeInst, '.minecraft', 'options.txt'), 'fov:0.5\n');
  fs.writeFileSync(path.join(fakeInst, 'mmc-pack.json'), JSON.stringify({ components: [{ uid: 'net.minecraft', version: '1.21.11' }] }));

  const found = discoverExternalInstances([{ launcher: 'Prism Launcher', dir: prismRoot, nestedMinecraft: true }]);
  assert.equal(found.length, 1);
  assert.equal(found[0].name, 'MyPrismPack');
  assert.equal(found[0].mcVersion, '1.21.11');
  assert.equal(found[0].modCount, 1);

  const pm = new PackManager(path.join(tmp, 'neon-data'));
  const res = importExternalInstance(fakeInst, pm, { launcher: 'Prism Launcher' });
  assert.equal(res.pack.mcVersion, '1.21.11');
  assert.ok(fs.existsSync(path.join(res.pack.gameDir, 'mods', 'sodium-fabric-0.8.jar')));
  assert.ok(fs.existsSync(path.join(res.pack.gameDir, 'options.txt')));
  // Original folder untouched
  assert.ok(fs.existsSync(path.join(fakeInst, '.minecraft', 'mods', 'sodium-fabric-0.8.jar')));
});

test('Phase 3: Settings sync, conflict checker, snapshots/rollback, crash analyzer, deduplication & shortcuts', () => {
  const fs = require('node:fs');
  const os = require('node:os');
  const pt = require('../src/main/powerTools');

  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'neon-pt-'));
  const shared = path.join(tmp, 'shared');
  const instA = path.join(tmp, 'instA');
  const instB = path.join(tmp, 'instB');
  fs.mkdirSync(path.join(instA, 'mods'), { recursive: true });
  fs.mkdirSync(path.join(instB, 'mods'), { recursive: true });
  fs.writeFileSync(path.join(instA, 'options.txt'), 'key_key.jump:key.keyboard.space\n');

  // 1. Settings sync
  const cap = pt.captureSettingsFromInstance(shared, instA, { enabled: true, optionsTxt: true });
  assert.deepEqual(cap.captured, ['options.txt']);
  const syn = pt.syncSettingsToInstance(shared, instB, { enabled: true, optionsTxt: true });
  assert.deepEqual(syn.synced, ['options.txt']);
  assert.equal(fs.readFileSync(path.join(instB, 'options.txt'), 'utf8'), 'key_key.jump:key.keyboard.space\n');

  // 2. Duplicate library conflict checker
  fs.writeFileSync(path.join(instA, 'mods', 'sodium-fabric-0.8.1.jar'), 'same-content-12345');
  fs.writeFileSync(path.join(instA, 'mods', 'sodium-fabric-0.8.2.jar'), 'other-content-67890');
  const conf = pt.analyzeModConflicts(instA);
  assert.equal(conf.scanned, 2);
  assert.ok(conf.issues.length >= 1);

  // 3. Snapshots & rollback
  const snapRoot = path.join(tmp, 'snaps');
  const snap = pt.createSnapshot(snapRoot, 'pack1', instA, 'pre-update');
  assert.equal(snap.modsCount, 2);
  fs.unlinkSync(path.join(instA, 'mods', 'sodium-fabric-0.8.1.jar'));
  assert.equal(fs.readdirSync(path.join(instA, 'mods')).length, 1);
  pt.restoreSnapshot(snapRoot, 'pack1', snap.id, instA);
  assert.equal(fs.readdirSync(path.join(instA, 'mods')).length, 2);

  // 4. Crash log analyzer
  const oom = pt.analyzeCrashLog('java.lang.OutOfMemoryError: Java heap space');
  assert.equal(oom.category, 'OutOfMemoryError');
  const mixin = pt.analyzeCrashLog('MixinApplyError: Mixin apply for mod badmod failed');
  assert.equal(mixin.category, 'MixinConflict');
  assert.ok(mixin.culprits.includes('badmod'));

  // 5. Storage deduplication
  fs.writeFileSync(path.join(instB, 'mods', 'sodium-copy.jar'), 'same-content-12345');
  const dedup = pt.deduplicateInstances(path.join(tmp, 'cache'), [instA, instB]);
  assert.equal(dedup.filesScanned, 3);
  assert.equal(dedup.filesDeduplicated, 1);
  assert.ok(dedup.bytesSaved > 0);

  // 6. Desktop shortcuts (Linux & Windows)
  const desk = path.join(tmp, 'Desktop');
  const lin = pt.createDesktopShortcut({ packId: 'p1', packName: 'Neon Pack', serverAddress: 'mc.test', desktopDir: desk, platform: 'linux' });
  assert.ok(lin.filePath.endsWith('.desktop'));
  assert.ok(fs.readFileSync(lin.filePath, 'utf8').includes('--quick-play=mc.test'));
  const win = pt.createDesktopShortcut({ packId: 'p1', packName: 'Neon Pack', desktopDir: desk, platform: 'win32' });
  assert.ok(win.filePath.endsWith('.cmd'));
});

test('selfUpdater prefers .flatpak when FLATPAK_ID is set', () => {
  const { pickLauncherUpdate } = require('../src/main/selfUpdater');
  const releases = [{
    tag_name: 'launcher-v2.0.0',
    assets: [
      { name: 'Neon-Client-Launcher-2.0.0-linux-x86_64.AppImage', browser_download_url: 'https://x/a' },
      { name: 'Neon-Client-Launcher-2.0.0-linux-x86_64.flatpak', browser_download_url: 'https://x/f' },
      { name: 'Neon-Client-Launcher-2.0.0-linux-x64.pacman', browser_download_url: 'https://x/p' },
    ],
  }];
  const fp = pickLauncherUpdate(releases, '1.6.0', 'linux', { FLATPAK_ID: 'io.github.loyaleurofighter.NeonClientLauncher' });
  assert.equal(fp.asset.name, 'Neon-Client-Launcher-2.0.0-linux-x86_64.flatpak');
});

test('Batch 1: zip creation, dependency checker, duplicate disabler, crash fixes & Modrinth updater', async () => {
  const fs = require('node:fs');
  const os = require('node:os');
  const crypto = require('node:crypto');
  const { createZipBuffer, zipDirectoryToFile, readZipEntry, listZipEntries } = require('../src/main/zipUtils');
  const pt = require('../src/main/powerTools');

  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'neon-b1-'));

  // 1. zipUtils createZipBuffer & zipDirectoryToFile round-trip
  const nestedJarBuf = createZipBuffer([
    { name: 'fabric.mod.json', data: Buffer.from(JSON.stringify({ id: 'nested-lib', version: '1.0.0' })) },
  ]);
  const mainJarBuf = createZipBuffer([
    {
      name: 'fabric.mod.json',
      data: Buffer.from(JSON.stringify({
        id: 'main-mod',
        version: '2.0.0',
        provides: ['alias-lib'],
        depends: { 'nested-lib': '*', 'fabric-resource-loader-v0': '*', 'missing-core': '*' },
      })),
    },
    { name: 'META-INF/jars/nested-lib.jar', data: nestedJarBuf },
  ]);

  const gameDir = path.join(tmp, 'inst');
  fs.mkdirSync(path.join(gameDir, 'mods'), { recursive: true });
  const jarPath = path.join(gameDir, 'mods', 'main-mod-2.0.0.jar');
  fs.writeFileSync(jarPath, mainJarBuf);

  // Without fabric-api -> both fabric-resource-loader-v0 and missing-core flagged; nested-lib is satisfied
  const depCheck1 = pt.checkModDependencies(gameDir);
  assert.ok(depCheck1.missing.some((m) => m.missingId === 'missing-core'));
  assert.ok(!depCheck1.missing.some((m) => m.missingId === 'nested-lib'));

  // Add fabric-api + older duplicate JAR of main-mod -> disables older duplicate
  fs.writeFileSync(
    path.join(gameDir, 'mods', 'fabric-api.jar'),
    createZipBuffer([{ name: 'fabric.mod.json', data: Buffer.from(JSON.stringify({ id: 'fabric-api', version: '0.115.0' })) }])
  );
  fs.writeFileSync(
    path.join(gameDir, 'mods', 'main-mod-1.0.0.jar'),
    createZipBuffer([{ name: 'fabric.mod.json', data: Buffer.from(JSON.stringify({ id: 'main-mod', version: '1.0.0' })) }])
  );
  const depCheck2 = pt.checkModDependencies(gameDir);
  assert.ok(!depCheck2.missing.some((m) => m.missingId === 'fabric-resource-loader-v0'));
  const disRes = pt.disableDuplicateMods(gameDir);
  assert.deepEqual(disRes.disabled, ['main-mod-1.0.0.jar']);
  assert.ok(fs.existsSync(path.join(gameDir, 'mods', 'main-mod-1.0.0.jar.disabled')));

  // 2. Crash log Auto-Diagnosis fixes & categories
  const apiCrash = pt.analyzeCrashLog('java.lang.NoSuchMethodError: void net.foo.Bar.baz()');
  assert.equal(apiCrash.category, 'ApiMismatch');
  assert.ok(apiCrash.fixes.some((f) => f.action === 'update-mods'));
  const linkCrash = pt.analyzeCrashLog('java.lang.VerifyError: Bad type on operand stack');
  assert.equal(linkCrash.category, 'LinkageError');
  const shaderCrash = pt.analyzeCrashLog('Iris Shader Pipeline failure: glCompileShader error');
  assert.equal(shaderCrash.category, 'ShaderConflict');

  // 3. Modrinth Mod Updater (mocked fetch & download)
  const oldSha1 = crypto.createHash('sha1').update(mainJarBuf).digest('hex');
  const updatedJarBuf = createZipBuffer([
    { name: 'fabric.mod.json', data: Buffer.from(JSON.stringify({ id: 'main-mod', version: '2.1.0' })) },
  ]);
  const newSha1 = crypto.createHash('sha1').update(updatedJarBuf).digest('hex');

  const checkUpd = await pt.checkModrinthModUpdates(gameDir, '1.21.11', {
    fetchFn: async () => ({
      ok: true,
      json: async () => ({
        [oldSha1]: {
          id: 'ver2',
          project_id: 'proj-main',
          version_number: '2.1.0',
          files: [{ primary: true, filename: 'main-mod-2.1.0.jar', url: 'https://cdn.test/main-mod-2.1.0.jar', size: updatedJarBuf.length, hashes: { sha1: newSha1 } }],
        },
      }),
    }),
  });
  assert.equal(checkUpd.updates.length, 1);
  assert.equal(checkUpd.updates[0].latestVersionNumber, '2.1.0');

  const snapRoot = path.join(tmp, 'snaps');
  const applyUpd = await pt.applyModrinthModUpdates(gameDir, checkUpd.updates, {
    snapshotsRoot: snapRoot,
    packId: 'p-test',
    downloadFn: async (_url, dst) => fs.writeFileSync(dst, updatedJarBuf),
  });
  assert.equal(applyUpd.updated.length, 1);
  assert.ok(fs.existsSync(path.join(gameDir, 'mods', 'main-mod-2.1.0.jar')));
  assert.ok(!fs.existsSync(jarPath));

  // 4. zipDirectoryToFile round-trip
  const zipTarget = path.join(tmp, 'dir.zip');
  zipDirectoryToFile(path.join(gameDir, 'mods'), zipTarget, { rootPrefix: 'mods' });
  assert.ok(listZipEntries(fs.readFileSync(zipTarget)).has('mods/main-mod-2.1.0.jar'));
});

test('Batch 1: worlds backup/migrator, exports viewer, packs export/bulk/local, Java/RAM & offline', async () => {
  const fs = require('node:fs');
  const os = require('node:os');
  const pt = require('../src/main/powerTools');
  const extras = require('../src/main/extras');
  const { PackManager } = require('../src/main/packManager');
  const { resolveBestJavaForMcVersion, getRamAwareJvmPreset } = require('../src/main/javaManager');
  const { ensureFabricProfile } = require('../src/main/minecraft');
  const { readZipEntry, listZipEntries } = require('../src/main/zipUtils');

  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'neon-b1b-'));
  const pm = new PackManager(path.join(tmp, 'userData'));
  const instA = pm.createPack({ name: 'Alpha', includeNeonClient: false, usePerformanceBase: false }, tmp);
  const instB = pm.createPack({ name: 'Beta', includeNeonClient: false, usePerformanceBase: false }, tmp);

  // World backup + migrator + Neon exports viewer
  const worldDir = path.join(instA.gameDir, 'saves', 'SurvivalWorld');
  fs.mkdirSync(worldDir, { recursive: true });
  fs.writeFileSync(path.join(worldDir, 'level.dat'), 'dummy-nbt');
  fs.mkdirSync(path.join(instA.gameDir, 'config', 'neon-client', 'worlds', 'SurvivalWorld'), { recursive: true });
  fs.writeFileSync(path.join(instA.gameDir, 'config', 'neon-client', 'worlds', 'SurvivalWorld', 'waypoints.json'), '{"count":1}');

  const worlds = pt.listWorlds(instA.gameDir);
  assert.equal(worlds.length, 1);
  const bk = pt.backupWorld(instA.gameDir, 'SurvivalWorld');
  assert.ok(fs.existsSync(bk.archivePath));
  assert.equal(pt.listWorldBackups(instA.gameDir, 'SurvivalWorld').length, 1);

  const mig = pt.migrateWorldBetweenInstances(instA.gameDir, instB.gameDir, 'SurvivalWorld');
  assert.equal(mig.migratedNeonData, true);
  assert.ok(fs.existsSync(path.join(instB.gameDir, 'saves', 'SurvivalWorld', 'level.dat')));

  const expList = pt.listNeonExports(instA.gameDir);
  assert.equal(expList.length, 1);
  const readExp = pt.readNeonExport(expList[0].path, instA.gameDir);
  assert.equal(readExp.parsed.count, 1);
  assert.throws(() => pt.readNeonExport('/etc/passwd', instA.gameDir), /Access denied/);

  // Pack local import, datapacks, bulk toggle, and .mrpack export
  const srcDp = path.join(tmp, 'cool_dp.zip');
  fs.writeFileSync(srcDp, 'zip-data');
  pm.importLocalPackFile(instA.gameDir, 'datapacks', srcDp);
  pm.setAllPackFilesEnabled(instA.gameDir, 'datapacks', false);
  assert.ok(fs.existsSync(path.join(instA.gameDir, 'datapacks', 'cool_dp.zip.disabled')));
  pm.setAllPackFilesEnabled(instA.gameDir, 'datapacks', true);
  assert.ok(fs.existsSync(path.join(instA.gameDir, 'datapacks', 'cool_dp.zip')));

  const mrpackOut = path.join(tmp, 'out.mrpack');
  const expPack = await pm.exportModrinthModpack(instA.id, mrpackOut, { defaultMcDir: tmp, lookupModrinth: false });
  assert.equal(expPack.overrideFiles >= 1, true);
  const mrBuf = fs.readFileSync(mrpackOut);
  assert.ok(listZipEntries(mrBuf).has('modrinth.index.json'));
  assert.ok(JSON.parse(readZipEntry(mrBuf, 'modrinth.index.json').toString('utf8')).name === 'Alpha');

  // Java resolver + RAM-aware JVM presets
  const best17 = resolveBestJavaForMcVersion('1.19.4', [], [{ path: '/j21', major: 21 }, { path: '/j17', major: 17 }]);
  assert.equal(best17.major, 17);
  const ramPreset = getRamAwareJvmPreset(16, 8, 21);
  assert.ok(ramPreset.jvmArgs.includes('ZGenerational'));
  const lowPreset = getRamAwareJvmPreset(8, 3, 21);
  assert.ok(lowPreset.jvmArgs.includes('UseG1GC'));

  // Neon profile casing & localhost/tags/offline Fabric cache
  const profList = pt.listNeonProfiles(instA.gameDir);
  assert.ok(profList.some((p) => p.id === 'SMP'));
  pt.applyNeonProfileSelection(instA.gameDir, 'SMP');
  assert.equal(JSON.parse(fs.readFileSync(path.join(instA.gameDir, 'config', 'neon-client', 'launcher-profile.json'), 'utf8')).activeProfile, 'SMP');

  const srv = extras.normalizeServer({ name: 'Local', address: 'localhost:25565', neonProfile: 'Mace-PvP' });
  assert.equal(srv.neonProfile, 'Mace-PvP');
  assert.equal(extras.isLocalhostAddress('127.0.0.1:25565'), true);
  assert.equal(extras.isLocalhostAddress('play.hypixel.net'), false);

  const tags = extras.setScreenshotTags({}, path.join(instA.gameDir, 'screenshots', '2026_12.png'), 'PvP, Base! ');
  const filtered = extras.filterScreenshots(
    [{ path: path.join(instA.gameDir, 'screenshots', '2026_12.png'), name: '2026_12.png', packName: 'Alpha' }],
    tags,
    { tag: 'pvp' }
  );
  assert.equal(filtered.length, 1);

  const offMc = path.join(tmp, 'mc');
  const cachedDir = path.join(offMc, 'versions', 'fabric-loader-0.16.10-1.21.11');
  fs.mkdirSync(cachedDir, { recursive: true });
  fs.writeFileSync(path.join(cachedDir, 'fabric-loader-0.16.10-1.21.11.json'), '{"id":"fabric-loader-0.16.10-1.21.11","libraries":[]}');
  const offProfile = await ensureFabricProfile(offMc, 4, '-XX:+UseG1GC', '', null, null, { mcVersion: '1.21.11', gameDir: instA.gameDir, offline: true });
  assert.equal(offProfile.loaderVersion, '0.16.10');
});

test('Feature #66: autoUpdatePackModsOnLaunch updates Modrinth mods on launch and respects offline/disabled flags', async () => {
  const fs = require('node:fs');
  const os = require('node:os');
  const crypto = require('node:crypto');
  const { createZipBuffer } = require('../src/main/zipUtils');
  const pt = require('../src/main/powerTools');

  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'neon-f66-'));
  const gameDir = path.join(tmp, 'pack');
  fs.mkdirSync(path.join(gameDir, 'mods'), { recursive: true });

  const oldBuf = createZipBuffer([{ name: 'fabric.mod.json', data: Buffer.from(JSON.stringify({ id: 'lithium', version: '0.14.0' })) }]);
  const newBuf = createZipBuffer([{ name: 'fabric.mod.json', data: Buffer.from(JSON.stringify({ id: 'lithium', version: '0.14.3' })) }]);
  const oldSha1 = crypto.createHash('sha1').update(oldBuf).digest('hex');
  const newSha1 = crypto.createHash('sha1').update(newBuf).digest('hex');
  fs.writeFileSync(path.join(gameDir, 'mods', 'lithium-0.14.0.jar'), oldBuf);

  // Skips when offline or disabled
  const skippedOff = await pt.autoUpdatePackModsOnLaunch(gameDir, '1.21.11', { offline: true });
  assert.equal(skippedOff.skipped, true);
  const skippedDis = await pt.autoUpdatePackModsOnLaunch(gameDir, '1.21.11', { enabled: false });
  assert.equal(skippedDis.skipped, true);

  // Updates automatically when enabled and online
  const res = await pt.autoUpdatePackModsOnLaunch(gameDir, '1.21.11', {
    enabled: true,
    packEnabled: true,
    offline: false,
    snapshotsRoot: path.join(tmp, 'snaps'),
    packId: 'p66',
    fetchFn: async () => ({
      ok: true,
      json: async () => ({
        [oldSha1]: {
          id: 'v2',
          project_id: 'lithium-proj',
          version_number: '0.14.3',
          files: [{ primary: true, filename: 'lithium-0.14.3.jar', url: 'https://cdn.test/lithium-0.14.3.jar', size: newBuf.length, hashes: { sha1: newSha1 } }],
        },
      }),
    }),
    downloadFn: async (_url, dst) => fs.writeFileSync(dst, newBuf),
  });
  assert.equal(res.skipped, false);
  assert.equal(res.updated.length, 1);
  assert.ok(fs.existsSync(path.join(gameDir, 'mods', 'lithium-0.14.3.jar')));
  assert.ok(!fs.existsSync(path.join(gameDir, 'mods', 'lithium-0.14.0.jar')));
});


