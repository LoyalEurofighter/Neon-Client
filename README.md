<div align="center">

<img src="src/main/resources/assets/neon-client/icon.png" alt="Neon-Client Logo" width="128" height="128" />

# Neon-Client

**A modular, high-performance Fabric utility & local anticheat-testing client for Minecraft `1.21.11`.**

[![Build & Test](https://github.com/LoyalEurofighter/Neon-Client/actions/workflows/build.yml/badge.svg)](https://github.com/LoyalEurofighter/Neon-Client/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/LoyalEurofighter/Neon-Client?color=ff3344&label=Release)](https://github.com/LoyalEurofighter/Neon-Client/releases/latest)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.11-4E7CFF.svg)](https://www.minecraft.net/)
[![Fabric](https://img.shields.io/badge/Loader-Fabric%200.20.1%2B-dbd0b4.svg)](https://fabricmc.net/)
[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://adoptium.net/)
[![License: MIT](https://img.shields.io/badge/License-MIT-22c55e.svg)](LICENSE)

[Download Latest JAR](https://github.com/LoyalEurofighter/Neon-Client/releases/latest) · [Modules (48)](#modules) · [Controls & Commands](#controls--commands) · [Building from Source](#building-from-source) · [Changelog](CHANGELOG.md)

</div>

---

> **Scope & Ground Rules**
> Neon-Client is built for **singleplayer**, **Fabric modding research**, and **local test servers** (such as Paper/Purpur + GrimAC) to benchmark server-side checks and false positives. Do not use unfair modules on public multiplayer servers.

---

## Highlights

- **Liquid Glass UI & Menus:** Frosted translucent Liquid Glass buttons across Minecraft menus, a sleek Liquid Glass in-game HUD (`Watermark`, width-sorted `ArrayList`, `XYZ` + Overworld/Nether conversion, `FPS`, server `TPS` estimate, and `Ping`), and a draggable HUD Editor.
- **Floating Multi-Column ClickGUI (`Right Shift`):** Side-by-side translucent dark-slate category panels with uppercase labels, per-row pill toggle switches, electric-blue active highlights, a dedicated live `SEARCH` panel, right-click settings modals, and one-click `CONFIGS`, `HUD`, `FRIENDS`, and `PANIC` controls.
- **Wind SUS Chunk Finder:** Incrementally scans server-sent block entities and underground sections (skipping empty sections and everything above `MaxY`) for bases, farms, redstone, spawners, overgrown amethyst, and overgrown plants—rendering 3D-projected floating nametags directly above flagged chunks.
- **Conflict-Free Fabric Architecture:** Split `src/main` / `src/client` source sets (`"environment": "client"`), zero `@Redirect` Mixins (uses `@Inject` + MixinExtras `@ModifyExpressionValue` / `@ModifyReturnValue`), compatible with **Sodium**, **Iris**, and **Mod Menu**.
- **Crash-Proof Profiles:** Atomic JSON saves (`.tmp` → target) with `.bak` corrupt-file recovery, named profiles, debounced auto-save, and a JVM shutdown hook.

---

## Installation

### Requirements
- **Minecraft:** `1.21.11` (Java Edition)
- **Java:** JDK 21+
- **Fabric Loader:** `0.20.1+`
- **Fabric API:** `0.141.7+1.21.11` (or newer for `1.21.11`)

### Quick Start
1. Download the latest `neon-client-v*-mc1.21.11.jar` from the [**Releases**](https://github.com/LoyalEurofighter/Neon-Client/releases/latest) page.
2. Drop both **Fabric API** and **Neon-Client** into your `.minecraft/mods/` folder.
3. Launch Minecraft `1.21.11` with Fabric Loader.
4. Press **`Right Shift`** (on the Title Screen or in-game) to open the ClickGUI.

---

## Controls & Commands

### Default Keybinds
| Key | Action |
|---|---|
| `Right Shift` | Open / close the **ClickGUI** (works in-game and on the Title Screen) |
| `C` *(Hold)* | Smooth **Zoom** |
| `F1` / `F3` | Automatically hides the Neon HUD so screenshots and debug overlays stay clean |

### ClickGUI Interactions
- **Left-click** a module row to toggle it on/off.
- **Right-click** a module row to open its **Settings Modal** (`Enabled`, `Drawn in HUD`, `Keybind`, sliders, toggles, `Reset`).
- **Drag** any category header (or the `SEARCH` panel) to reposition it; **Right-click** a header to collapse/expand it.
- Type anywhere in ClickGUI to filter modules live in the `SEARCH` panel.

### Chat Commands (`.` prefix)
Commands are intercepted client-side before leaving your client:

| Command | Description |
|---|---|
| `.help` | List all available client commands |
| `.gui` | Open the ClickGUI |
| `.hud` | Open the draggable HUD Editor |
| `.toggle <module>` / `.t <module>` | Toggle a module on or off |
| `.bind <module> <key\|none>` | Bind or unbind a module key |
| `.set <module> <setting> <value>` | Update a module setting value |
| `.config <save\|load\|list\|delete> [name]` | Manage named JSON config profiles |
| `.friend <add\|remove\|list> [name]` | Manage your friends list |
| `.say <message>` | Send a literal chat message starting with `.` |
| `.panic` | Immediately disable **all** active modules |

---

## Modules

Neon-Client ships with **48 modules** across 6 categories:

<details open>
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
<summary><b>Render (10 modules)</b></summary>

| Module | Description |
|---|---|
| `ESP` | Sodium/Iris-safe entity outlines with per-category and `FriendManager` colors |
| `Freecam` | Detached camera flight with movement packet freeze and self-body visibility |
| `Fullbright` | Lightmap gamma override without mutating clamped `SimpleOption` gamma |
| `HoleESP` | Caches nearby 1×1 bedrock/obsidian safe holes |
| `HUD` | F1/F3-aware Liquid Glass HUD (Watermark, ArrayList, XYZ/Nether, FPS, TPS, Ping) |
| `Nametags` | Nearby player HUD tags with HP, distance, and friend highlighting |
| `NoRender` | Suppresses first-person fire overlay and hurt camera tilt |
| `StorageESP` | Chunk-cached block-entity locator for Chests, Barrels, Shulkers, Ender Chests, Spawners |
| `TargetHUD` | Liquid Glass enemy HP bar and distance card |
| `Zoom` | Smooth FOV interpolation (default Hold `C`) |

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
<summary><b>World (5 modules)</b></summary>

| Module | Description |
|---|---|
| `AutoMine` | Automatically holds mine while aiming at a block |
| `ChunkFinder` | **Wind SUS Chunk** — flags chunks with storage, farms, redstone, spawners, signs, overgrown amethyst/plants (`UndergroundOnly` + `MaxY`), and renders 3D-projected floating nametags |
| `Nuker` | Rate-limited area block breaker with reach and `BlockListSetting` filters |
| `Scaffold` | Hotbar block placement beneath feet with face validation, silent rotations, and optional tower |
| `Xray` | `BlockListSetting` ore/utility filter with automatic chunk reload |

</details>

<details>
<summary><b>Misc (7 modules)</b></summary>

| Module | Description |
|---|---|
| `AutoLog` | Disconnects cleanly when health drops below threshold (optional `NoTotemOnly`) |
| `ClickGUI` | Opens the module menu (`Right Shift`) |
| `FakePlayer` | Spawns a client-side `NeonDummy` player in singleplayer for local testing |
| `KeyPearl` | One-keybind hotbar Ender Pearl throw + instant slot restore |
| `KeyWindCharge` | One-keybind hotbar Wind Charge launch + instant slot restore |
| `PacketLogger` | Logs filtered outgoing (`C2S`) and incoming (`S2C`) packets |
| `WeatherNotifier` | Alerts in chat when Rain or Thunder starts or clears |

</details>

---

## Building from Source

```bash
git clone https://github.com/LoyalEurofighter/Neon-Client.git
cd Neon-Client

# Run the JUnit 5 test suite and build the remapped JAR (build/libs/neon-client-*.jar)
./gradlew test build

# Launch Minecraft 1.21.11 dev client (with strict Mixin verification + Mod Menu + Sodium)
./gradlew runClient
```

### Architecture & Testing
- **Source Layout:** All client code lives in `src/client/java/com/neonclient/` (`event`, `module`, `setting`, `config`, `friend`, `input`, `command`, `ui`, `util`, `mixin/client`).
- **Unit Tests (`src/test/java/com/neonclient/`):** Pure-Java JUnit 5 tests covering `EventBus`, `Settings`, `ConfigManager` (including `.bak` corrupt-file recovery), `FriendManager`, `RotationUtils`, `TpsTracker`, `KeyNameUtils`, and `ProjectionUtils`.
- **Anticheat Lab:** See [ANTICHEAT_TEST_MATRIX.md](ANTICHEAT_TEST_MATRIX.md) for a structured local server benchmarking matrix.

---

## License

Released under the [MIT License](LICENSE).