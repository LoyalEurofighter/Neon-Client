# Changelog

All notable changes to **Neon Client** (Minecraft 1.21.11, Fabric) are documented in this file.

## [0.4.0] - 2026-12-07
### Added
- **Tier 1 Render Completion:**
  - `Freecam` + `CameraMixin` (smooth detached camera flight with server packet freeze and self-body visibility)
  - `StorageESP` (chunk-cached block-entity tracker for Chests, Barrels, Ender Chests, Shulker Boxes, and Spawners)
  - `Nametags` (nearby player HUD tags with HP, distance, and `FriendManager` highlighting)
- Automated GitHub Release JAR upload workflow (`.github/workflows/release.yml`).

## [0.3.0] - 2026-12-07 — Milestone 3: Advanced Modules & Anticheat Lab
### Added
- **Player:** `FastPlace`, `AutoTool`, `NoFall`
- **Movement:** `Step`, `Flight`, `Timer` (`RenderTickCounterMixin`), `Speed`
- **Combat:** `AutoTotem`, `Reach`, `KillAura`
- **World:** `Xray` (`BlockMixin`), `Nuker`, `Scaffold`
- `ANTICHEAT_TEST_MATRIX.md` for local Paper/Purpur + GrimAC benchmarking.

## [0.2.0] - 2026-12-07 — Milestone 2: Controls & UI
### Added
- `ClickGUI` (`Right Shift`) with live search bar, draggable/collapsible panels, scissor-clipped scrolling, setting widgets, keybind capture, and tooltips.
- F1/F3-aware `HUD` + draggable `HudEditorScreen` (`.hud`) with Watermark, sorted ArrayList, Overworld/Nether coordinates, FPS, server TPS estimate (`TpsTracker`), and Ping.
- `Zoom` (`GameRendererMixin`), `SafeWalk` (`PlayerEntityMixin`), and `ESP` (`MinecraftClientMixin` + `EntityMixin`).
- `Milestone2UtilsTest`.

## [0.1.0] - 2026-12-07 — Milestone 1: Skeleton & Safety Net
### Added
- Split `src/main` / `src/client` Fabric 1.21.11 project with Gradle 9.4.0 wrapper, strict Mixin verification, dev-runtime Mod Menu & Sodium, and GitHub Actions CI.
- Thread-safe `EventBus`, safe Mixin hooks, `ModuleManager`, typed `Setting` system, `FriendManager`, crash-proof atomic `ConfigManager`, `KeybindManager`, and `CommandManager`.
- `FakePlayer`, `PacketLogger`, `Fullbright`, `AutoSprint`, and JUnit 5 unit tests.
