# Neon Client

A modular Fabric utility and local anticheat-testing client for **Minecraft 1.21.11** (Java 21, Yarn mappings, split client/common source sets).

> **Scope & Ground Rules:** Built for singleplayer and your own local test server (e.g., Paper/Purpur + GrimAC). Do not use cheat modules on public servers.

## Build & Run

```bash
# Run unit tests and build the remapped mod JAR (build/libs/neon-client-*.jar)
./gradlew test build

# Launch Minecraft 1.21.11 dev client (with strict Mixin verification + Mod Menu + Sodium)
./gradlew runClient
```

## Implemented (Milestones 1, 2 & 3)

- **Project & Build Ergonomics:**
  - Split `src/main` / `src/client` source sets (`"environment": "client"` in `fabric.mod.json`)
  - Pinned Minecraft `1.21.11`, Yarn `1.21.11+build.6`, Fabric Loader `0.20.1`, Fabric API `0.141.7+1.21.11`, Loom `1.16.1`, Gradle `9.4.0`
  - Strict Mixin verification flags (`-Dmixin.debug.verify=true`, `-Dmixin.debug.export=true`) in `runClient`
  - Dev-runtime compatibility mods (`Mod Menu` & `Sodium` via `modLocalRuntime`)
  - GitHub Actions CI (`.github/workflows/build.yml`)
- **Core Architecture:**
  - Thread-safe, priority-ordered `EventBus` with cancellable events and exception isolation
  - Safe Mixin hooks (`@Inject` + MixinExtras `@ModifyExpressionValue` / `@ModifyReturnValue`, zero `@Redirect`)
  - Utility wrappers (`PlayerUtils`, `RotationUtils`, `InventoryUtils`, `PacketUtils`, `ChatUtils`, `RenderUtils`, `KeyNameUtils`, `TpsTracker`)
  - `Module` / `ModuleManager` with null-safe `isInGame()` guards, disconnect/death auto-disable, and `.panic`
  - Typed `Setting` system (`BooleanSetting`, `NumberSetting`, `EnumSetting`, `ColorSetting`, `KeybindSetting`, `BlockListSetting`) with `visibleWhen` and `onChanged`
  - Case-insensitive `FriendManager` with entity target filtering
  - Crash-proof `ConfigManager` with `schemaVersion`, named profiles, atomic writes, `.bak` corrupt-file recovery, and debounced auto-save
- **UI, Controls & Commands:**
  - `ClickGUI` (`Right Shift` to open/close): live search bar, draggable category panels, scissor-clipped scrolling, interactive setting widgets, keybind capture (Toggle/Hold), hover tooltips, and HUD Editor shortcut
  - F1/F3-aware `HUD` + draggable `HudEditorScreen` (`.hud`): Watermark + active profile, sorted ArrayList, XYZ + Overworld/Nether conversion, FPS, Server TPS estimate, and Ping
  - `KeybindManager` (keyboard + mouse, Toggle vs Hold, strict `mc.currentScreen != null` menu guard)
  - `CommandManager` (`.help`, `.toggle`, `.bind`, `.set`, `.config`, `.friend`, `.hud`, `.say`, `.panic`)
- **Modules (25 Total — Full Plan Tiers 0–5):**
  - **Misc:** `ClickGUI`, `FakePlayer`, `PacketLogger`
  - **Render:** `HUD`, `Fullbright`, `Zoom` (default Hold `C`), `Freecam`, `ESP` (Sodium/Iris-safe outlines with friend colors), `Nametags`, `StorageESP` (chunk-cached block entities)
  - **Player:** `AutoSprint`, `SafeWalk`, `FastPlace`, `AutoTool`, `NoFall`
  - **Movement:** `Step`, `Flight`, `Timer`, `Speed`
  - **Combat:** `AutoTotem`, `Reach`, `KillAura`
  - **World:** `Xray`, `Nuker`, `Scaffold`
- **Testing, Docs & Anticheat Lab:**
  - JUnit 5 suite (`EventBusTest`, `SettingsTest`, `ConfigManagerTest`, `FriendManagerTest`, `RotationUtilsTest`, `Milestone2UtilsTest`)
  - Local anticheat benchmarking template in `ANTICHEAT_TEST_MATRIX.md`
  - Release history in `CHANGELOG.md`