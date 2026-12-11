<div align="center">

<img src="src/main/resources/assets/neon-client/icon.png" alt="Neon-Client Logo" width="128" height="128" />

# Neon-Client

**A modular, high-performance Fabric utility & SMP client for Minecraft `1.21.11` — complete with the official cross-platform Neon Client Launcher.**

[![Build & Test](https://github.com/LoyalEurofighter/Neon-Client/actions/workflows/build.yml/badge.svg)](https://github.com/LoyalEurofighter/Neon-Client/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/LoyalEurofighter/Neon-Client?color=1bd96a&label=Launcher)](https://github.com/LoyalEurofighter/Neon-Client/releases/latest)
[![Mod Version](https://img.shields.io/badge/Mod-v0.11.0-ff3344.svg)](https://github.com/LoyalEurofighter/Neon-Client/releases/tag/v0.11.0)
[![Platforms](https://img.shields.io/badge/Platforms-Windows%20%7C%20Linux-2563eb.svg)](https://github.com/LoyalEurofighter/Neon-Client/releases/latest)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.11-4E7CFF.svg)](https://www.minecraft.net/)
[![Fabric](https://img.shields.io/badge/Loader-Fabric%200.20.1%2B-dbd0b4.svg)](https://fabricmc.net/)
[![Java](https://img.shields.io/badge/Java-21%2B%20%2F%20GraalVM-orange.svg)](https://github.com/LoyalEurofighter/Neon-Client/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-22c55e.svg)](LICENSE)

[**Download Neon Client Launcher (Windows & Linux)**](https://github.com/LoyalEurofighter/Neon-Client/releases/latest) · [Standalone Mod JAR (`v0.11.0`)](https://github.com/LoyalEurofighter/Neon-Client/releases/tag/v0.11.0) · [Launcher Features](#neon-client-launcher) · [Modules (67)](#modules) · [Controls & Commands](#controls--commands) · [Building from Source](#building-from-source)

</div>

---

> **Scope & Ground Rules**
> Neon-Client is built for **singleplayer**, **Fabric modding research**, and **local test servers** (such as Paper/Purpur + GrimAC) to benchmark server-side checks and false positives. Do not use unfair modules on public multiplayer servers.

---

## Neon Client Launcher

The **Neon Client Launcher** is the main release for Neon-Client on **Windows** and **Linux**, providing a smooth **Modrinth-inspired × Liquid Glass** desktop experience that automatically installs and updates everything for you:

- **Modrinth-Style Liquid Glass Interface:** Left vertical icon navigation rail with hover tooltips and emerald active indicators, **"Jump back in"** modpack instance cards with hover Play overlays, global top-bar progress pill, minimalist backdrop, and the Periodic Table **Neon (`10 Ne`)** badge.
- **In-App Custom Java Runtimes (Peak FPS):** Download, switch between, and uninstall high-performance Java engines right inside the **Java Runtimes** tab — **Oracle GraalVM 21**, **Oracle GraalVM 25**, **Azul Zulu 21**, **Eclipse Temurin 21**, **Amazon Corretto 21**, and **BellSoft Liberica 21** — paired with one-click tuned JVM GC presets (*GraalVM Peak FPS G1GC*, *Generational ZGC*, *Java 25 Default ZGC*, *Shenandoah GC*).
- **12-Mod Neon Performance Pack:** Automatically syncs verified MC `1.21.11` Fabric optimization mods (**Fabric API**, **Sodium**, **Sodium Extra**, **Reese's Sodium Options**, **Lithium**, **FerriteCore**, **ImmediatelyFast**, **Entity Culling**, **MoreCulling**, **BadOptimizations**, **Dynamic FPS**, and **Mod Menu**).
- **Custom Modpacks + Modrinth & CurseForge Browser:** Create isolated modpacks, import `.mrpack` / CurseForge `.zip` archives, or browse and one-click install **Mods**, **Shaders** (auto-installs **Iris**), **Resource Packs**, and full **Modpacks** directly from **Modrinth** and **CurseForge**.
- **Accounts & Skin Studio:** Sign in with **Microsoft OAuth**, a **Minecraft User Access Token**, or an **Offline** test account; preview Front/Back pixel skins (Classic/Slim), import skins by username or PNG, upload skins directly to Mojang, and toggle unlocked capes.
- **Dual Auto-Updater:** Automatically keeps both **Neon-Client** (`v*`) and **Neon Client Launcher** (`launcher-v*`) up to date.

---

## Installation

### Recommended — Neon Client Launcher (Windows & Linux)
1. Download the latest installer or portable build from [**Releases (Latest)**](https://github.com/LoyalEurofighter/Neon-Client/releases/latest):
   - **Windows:** `Neon-Client-Launcher-Setup-*-win-x64.exe` (installer) or `Neon-Client-Launcher-Portable-*-win-x64.exe` (portable)
   - **Linux:** `Neon-Client-Launcher-*-linux-x86_64.AppImage`, `.deb`, or `.tar.gz`
2. Open the launcher, optionally download **Oracle GraalVM 21 / 25** in the **Java Runtimes** tab for maximum FPS, sign in with **Microsoft** / **User Token** / **Offline**, and hit **`PLAY`**.
3. Press **`Right Shift`** in-game (or on the Title Screen) to open the Neon ClickGUI.

### Alternative — Manual Standalone Fabric Mod JAR
*Requires Minecraft `1.21.11`, Java `21+`, Fabric Loader `0.20.1+`, and Fabric API `0.141.7+1.21.11`.*
1. Download `neon-client-v0.11.0-mc1.21.11.jar` from the [**Mod Release (`v0.11.0`)**](https://github.com/LoyalEurofighter/Neon-Client/releases/tag/v0.11.0) (or browse all releases [here](https://github.com/LoyalEurofighter/Neon-Client/releases)).
2. Drop both **Fabric API** and **Neon-Client** into your `.minecraft/mods/` folder.
3. Launch Minecraft `1.21.11` with Fabric Loader and press **`Right Shift`** (rebindable in **Options → Controls → Key Binds → Neon Client**).

---

## Client Highlights

- **Liquid Glass UI & Universal Minimalist Backdrop:** Full-pill capsule Liquid Glass buttons and restyled sliders across all Minecraft menus, a minimalist dark charcoal/crimson-indigo backdrop across every out-of-world screen with a glowing Periodic Table **Neon (`10 Ne`)** badge, and `Minecraft: Neon Client Edition` window branding.
- **Z-Ordered Liquid Glass ClickGUI (`Right Shift`, rebindable in Minecraft Controls):** Floating multi-column category panels with inline module settings, an inline HSB color picker, live `SEARCH` panel, adjustable `GuiScale` (`Client`), and bottom-center `CONFIGS`, `HUD`, `FRIENDS`, `MACROS`, and `PANIC` controls.
- **Wind SMP Suite:** Dedicated **Wind SMP** category featuring **Wind SUS Chunk** (`ChunkFinder` with translucent chunk fill & look-at screen info panel), **WindSpawnerBypass** (server-NBT spawner ESP with Y waypoints), **NameProtect** (client-side alias & rank changer across tab/chat/heads/boss bars/action bar), **FakeStats** (client-side sidebar stat editor), **PlayerDetector**, **LegitAutoTool**, **AutoReconnect**, **CoordSnapper**, and **SlowSwing**.
- **High-Performance ESP & Persistent `StorageESP`:** Single-quad GPU-rotated smooth straight tracers (screen-clipped so distant lines never shear), distance-fading 3D borders and pill tags, a visual **`Storages` icon block picker** with per-block color selection, persistent server-NBT tracking, and a bindable `RefreshKey`.
- **Seed & Debris Tools:** **`SeedMiner`** predicts Ancient Debris (Netherite), Diamonds, Emeralds, Gold, Iron, Lapis, Redstone, and Nether Quartz from any world seed (`.seed <value>`) using vanilla MC `1.21.11` `ChunkRandom` + `Xoroshiro128PlusPlusRandom` math with a bindable `RescanKey`, alongside **`AutoDebrisMiner`** for automated safe Ancient Debris tunneling.
- **Built-In Macros & MediaHUD:** Bind any keyboard key or mouse button to run client commands, server commands, chat messages, or `;`-chained actions via the ClickGUI `MACROS` modal or `.macro`. **`MediaHUD`** renders a live now-playing card (Spotify, YouTube Music, SoundCloud, etc.) with album art, progress/time-left, and media keybinds on Windows & Linux.
- **Conflict-Free Fabric Architecture:** Split `src/main` / `src/client` source sets (`"environment": "client"`), zero `@Redirect` Mixins, compatible with **Sodium**, **Iris**, and **Mod Menu**, plus crash-proof atomic JSON config profiles with `.bak` recovery.

---

## Controls & Commands

### Default Keybinds
| Key | Action |
|---|---|
| `Right Shift` | Open / close the **ClickGUI** (rebindable in vanilla Controls; works in-game and on the Title Screen) |
| `C` *(Hold)* | Smooth **Zoom** |
| `F1` / `F3` | Automatically hides the Neon HUD so screenshots and debug overlays stay clean |

### ClickGUI Interactions
- **Left-click** a module row to toggle it on/off.
- **Right-click** a module row to expand its **inline settings** (toggles, sliders, inline HSB color picker, text fields, keybind rows, `Storages` picker, `Reset`).
- **Drag** any category header (or the `SEARCH` panel) to reposition it; clicking any panel brings it to the front (z-ordered stack); **Right-click** a header to collapse/expand it.
- Type anywhere in ClickGUI to filter modules live in the `SEARCH` panel.
- Click **`MACROS`** on the bottom bar to create, bind/rebind (keyboard or mouse), test (`RUN`), or delete macros.

### Chat Commands (`.` prefix)
Commands are intercepted client-side before leaving your client:

| Command | Description |
|---|---|
| `.help` | List all available client commands |
| `.gui` | Open the ClickGUI |
| `.hud` | Open the draggable HUD Editor |
| `.seed <value\|rescan\|clear>` | Set, rescan, or clear the world seed for `SeedMiner` (accepts numbers or text) |
| `.storage <refresh\|clear>` | Manually rescan or clear pinned `StorageESP` entries |
| `.macro <add\|remove\|list\|run> ...` | Manage and trigger keybound client/server/chat macros (supports `;` chaining) |
| `.toggle <module>` / `.t <module>` | Toggle a module on or off |
| `.bind <module> <key\|none>` | Bind or unbind a module key |
| `.set <module> <setting> <value>` | Update a module setting value |
| `.config <save\|load\|list\|delete> [name]` | Manage named JSON config profiles (saves modules, friends, macros, and seed) |
| `.friend <add\|remove\|list> [name]` | Manage your friends list |
| `.say <message>` | Send a literal chat message starting with `.` |
| `.panic` | Immediately disable **all** active modules |

---

## Modules

Neon-Client ships with **67 modules** across **8 categories**:

<details open>
<summary><b>Wind SMP (9 modules)</b></summary>

| Module | Description |
|---|---|
| `AutoReconnect` | Automatic reconnect countdown on non-ban disconnects (never reconnects after bans) |
| `ChunkFinder` | **Wind SUS Chunk** — flags chunks with server-sent storage, farms, redstone, spawners, and signs (`UndergroundOnly` + `MaxY`), with translucent chunk fill, look-at screen info panel, and optional world labels |
| `CoordSnapper` | Copies your or targeted block coordinates to clipboard in 3 formats via bindable `SnapKey` |
| `FakeStats` | Client-side sidebar stat editor (`Money`, `Shards`, `Kills`, `Deaths`, `Playtime`, `Team`, `Name`) with optional number scrambling |
| `LegitAutoTool` | Hotbar-only auto tool switcher with configurable reaction delay, low-durability protection, and switch-back |
| `NameProtect` | Client-side alias & rank changer across tab list, above heads, chat, boss bars, and action bar (with staff-title & lookalike protection, `Others` hiding, and `GoldenTicket`) |
| `PlayerDetector` | Alerts when other players enter or leave range (ignores self, supports permanent `Whitelist` and `IgnoreFriends`) |
| `SlowSwing` | Purely visual client-side hand swing animation slowdown |
| `WindSpawnerBypass` | Dedicated server-NBT spawner ESP with 3D boxes, tracers, mob nametags, and a floating Y waypoint + guide line |

</details>

<details>
<summary><b>Render (17 modules)</b></summary>

| Module | Description |
|---|---|
| `BlockESP` | Highlights chosen blocks and merges adjacent blocks into unified outlines |
| `ESP` | Sodium/Iris-safe entity outlines with per-category and `FriendManager` colors |
| `Freecam` | Smooth detached camera flight (`Body`, `KeepWalking`, `ScrollSpeed`, `Chunks` following) while real player stands still |
| `Fullbright` | Lightmap gamma override without mutating clamped `SimpleOption` gamma |
| `HoleESP` | Outlines 1×1 safe holes (bedrock/obsidian/mixed), tunnels, and staircases with per-type colors and tracers |
| `HUD` | F1/F3-aware Liquid Glass HUD (Watermark, ArrayList, XYZ/Nether, FPS, TPS, Ping; off by default) |
| `ItemESP` | Boxes, tracers, and distance-fading labels for chosen dropped items |
| `LowHealthWarning` | Pulsing red vignette around screen edges when health drops below threshold |
| `Nametags` | Nearby player tags with HP, distance, and friend highlighting |
| `NoRender` | Suppresses first-person fire overlay and hurt camera tilt |
| `PearlTrajectory` | Predicts held Ender Pearl landing spot and tracks thrown pearls in flight |
| `SpawnerNametags` | Shows each spawner's mob type and 16-block activation range |
| `StorageESP` | Persistent server-NBT storage ESP with visual `Storages` icon block picker, per-block colors, screen-clipped straight tracers, 3D borders, and bindable `RefreshKey` |
| `TargetHUD` | Liquid Glass enemy HP bar and distance card |
| `Tracers` | Smooth screen-clipped lines to players, mobs, and items |
| `Trajectories` | Landing prediction for bows, crossbows, tridents, pearls, snowballs, potions, and wind charges |
| `Zoom` | Smooth FOV interpolation with scaled mouse sensitivity (default Hold `C`) |

</details>

<details>
<summary><b>Combat (14 modules)</b></summary>

| Module | Description |
|---|---|
| `AimAssist` | Smoothly guides crosshair toward nearby filtered targets within FOV |
| `AutoArmor` | Safely equips armor from inventory when no menu is open |
| `AutoClicker` | Jittered CPS auto-swing/attack while holding attack |
| `AutoDoubleHand` | Switches main hand to a hotbar totem on offhand pop or low health |
| `AutoJumpReset` | Jumps on the hurt tick while grounded for vanilla jump-reset knockback reduction |
| `AutoTotem` | Screen-guarded offhand Totem of Undying equip (`Strict` or health threshold) |
| `Criticals` | Micro-hop packet sequence on grounded attacks for critical-hit testing |
| `ElytraSwap` | One-keybind screen-guarded Chestplate ↔ Elytra swap |
| `KillAura` | Filtered entity targeting with 1.9+ attack cooldown pacing and silent rotations |
| `MaceSwap` | Auto-swaps to a hotbar Mace during smash falls and restores previous weapon |
| `NoHitDelay` | Clears Minecraft's 10-tick missed-swing attack delay |
| `Reach` | Adjusts `ENTITY_INTERACTION_RANGE` and `BLOCK_INTERACTION_RANGE` attributes |
| `ShieldBreaker` | Auto-swaps to a hotbar Axe when targeting a blocking player |
| `TriggerBot` | Attacks the entity under your crosshair when cooldown (and optional crit) is ready |

</details>

<details>
<summary><b>World (6 modules)</b></summary>

| Module | Description |
|---|---|
| `AutoDebrisMiner` | Scans loaded chunks for Ancient Debris, tunnels safely (`SafeMode`, lava/drop guards, health & durability checks), mines with best hotbar pickaxe, and collects drops |
| `AutoMine` | Automatically holds mine while aiming at a block |
| `Nuker` | Rate-limited area block breaker with reach and `BlockListSetting` filters |
| `Scaffold` | Hotbar block placement beneath feet with face validation, silent rotations, and optional tower |
| `SeedMiner` | Deterministic MC `1.21.11` seed-based ore predictor for Ancient Debris, Diamonds, Emeralds, Gold, Iron, Lapis, Redstone, and Nether Quartz (`.seed <value>`, `RescanKey`, `HideMined`) |
| `Xray` | `BlockListSetting` ore/utility filter with automatic chunk reload |

</details>

<details>
<summary><b>Player (6 modules)</b></summary>

| Module | Description |
|---|---|
| `AutoEat` | Eats hotbar food when hunger/health is low and restores previous hotbar slot |
| `AutoSprint` | Automatically sprints under valid vanilla conditions |
| `AutoTool` | Selects the fastest hotbar tool while mining (with durability and item-use guards) |
| `FastPlace` | Configurable `0–4` tick right-click placement delay with `BlocksOnly` filter |
| `NoFall` | Sends ground-state packets past `MinFall` (guards ladders, water, elytra, creative) |
| `SafeWalk` | Prevents walking off block ledges via `clipAtLedge` |

</details>

<details>
<summary><b>Movement (6 modules)</b></summary>

| Module | Description |
|---|---|
| `AutoWalk` | Automatically holds forward movement (optional obstacle auto-jump) |
| `Flight` | Ability-based flight with Creative/Spectator-safe restoration on disable |
| `Speed` | Strafe/auto-jump boost with `PlayerPositionLookS2CPacket` rubberband pause |
| `Step` | Modifies `EntityAttributes.STEP_HEIGHT` and restores `0.6` on disable |
| `Timer` | Scales `RenderTickCounter.Dynamic` tick rate for server timer-check testing |
| `Velocity` | Scales or cancels incoming `EntityVelocityUpdateS2CPacket` knockback |

</details>

<details>
<summary><b>Misc (8 modules)</b></summary>

| Module | Description |
|---|---|
| `AutoLog` | Disconnects cleanly when health drops below threshold (optional `NoTotemOnly`) |
| `ClickGUI` | Opens the module menu (`Right Shift`) |
| `FakePlayer` | Spawns a client-side `NeonDummy` player in singleplayer for local testing |
| `KeyPearl` | One-keybind hotbar Ender Pearl throw + instant slot restore |
| `KeyWindCharge` | One-keybind hotbar Wind Charge launch + instant slot restore |
| `MediaHUD` | Live now-playing card (Spotify, YouTube Music, SoundCloud, etc.) with album art, progress/time-left, and media keybinds (Windows & Linux, no login needed) |
| `PacketLogger` | Logs filtered outgoing (`C2S`) and incoming (`S2C`) packets |
| `WeatherNotifier` | Top-center toast popup (with icon & timer bar) and optional chat alert when Rain or Thunder starts or clears |

</details>

<details>
<summary><b>Client (1 module)</b></summary>

| Module | Description |
|---|---|
| `ClientSettings` | Global ClickGUI scale (`GuiScale`) and client UI preferences |

</details>

---

## Building from Source

### Neon Client Launcher (Electron — Windows & Linux)
```bash
git clone https://github.com/LoyalEurofighter/Neon-Client.git
cd Neon-Client/launcher

npm install
npm test

# Run locally
npm start

# Package for Linux (.AppImage, .deb, .tar.gz) or Windows (Setup .exe + Portable .exe)
npm run build:linux
npm run build:win
```

### Neon-Client Fabric Mod (MC `1.21.11`)
```bash
# Run the JUnit 5 test suite and build the remapped JAR (build/libs/neon-client-*.jar)
./gradlew test build

# Launch Minecraft 1.21.11 dev client (with strict Mixin verification + Mod Menu + Sodium)
./gradlew runClient
```

### Architecture & Testing
- **Launcher Layout:** Desktop Electron app lives in `launcher/` (`src/main` for auth, skins, modpacks, Modrinth/CurseForge store, custom Java runtime manager, Fabric installer, and dual auto-updater; `src/renderer` for the Modrinth-style Liquid Glass UI; `test/launcher.test.js` for Node unit tests).
- **Mod Layout:** All client mod code lives in `src/client/java/com/neonclient/` (`event`, `module`, `setting`, `config`, `friend`, `macro`, `input`, `command`, `ui`, `util`, `mixin/client`).
- **Mod Unit Tests (`src/test/java/com/neonclient/`):** Pure-Java JUnit 5 tests covering `EventBus`, `Settings`, `ConfigManager` (including `.bak` corrupt-file recovery), `FriendManager`, `MacroManager`, `SeedOreSimulator`, `RotationUtils`, `TpsTracker`, `KeyNameUtils`, `ProjectionUtils`, and `PolygonUtils`.
- **Anticheat Lab:** See [ANTICHEAT_TEST_MATRIX.md](ANTICHEAT_TEST_MATRIX.md) for a structured local server benchmarking matrix.

---

## License

Released under the [MIT License](LICENSE).