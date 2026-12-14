# Changelog

All notable changes to **Neon-Client** (Minecraft 1.21.11, Fabric) are documented in this file.

## [0.11.0] - 2026-12-11
### Added & Changed
- **Consolidated Feature Release:** Merged all feature branches into `Main` (`Wind SMP` category, Liquid Glass ClickGUI with inline settings & color picker, `NameProtect`, `FakeStats`, `PlayerDetector`, `MediaHUD`, `LegitAutoTool`, `AutoReconnect`, `CoordSnapper`, `SlowSwing`, `LowHealthWarning`, `Tracers`, `ItemESP`, `BlockESP`, `Trajectories`, `PearlTrajectory`, `SpawnerNametags`, `WindSpawnerBypass`, `StorageESP` block picker, rewritten `Freecam` & `HoleESP`, and `Wind SUS Chunk` fill/info panel).
- **100% Independent Codebase:** Rebuilt `NameProtect` matching/alias helpers, `FakeStats`, `LegitAutoTool`, `AutoReconnect`, `CoordSnapper`, and `SlowSwing` as native Neon-Client implementations.

## [0.10.9] - 2026-12-10
### Added
- **Pickers with every block and item:** `BlockESP` (`PickBlocks`) and `ItemESP` (`PickItems`) now use the same picker UI as StorageESP, listing every block / every item, each with its own color.
- **WorldMap (Wind SMP tab):** minimap of the bundled world image (+-48 000 blocks) with a navigation arrow showing your position and the direction you look. `Mode` FULL (whole map) or ZOOM (follows you, `ZoomSpan`), `Corner`, `OffsetX/Y`, `Size`, `Coords`, `OverworldOnly`.
- **ESP remembers what it found:** `WindSpawnerBypass`, `StorageESP`, `BlockESP` and `HoleESP` keep everything they found (also after you walk away / chunks unload) until a rescan can see the spot again and it is gone. New settings `AutoRescan` (on by default) and `RescanSeconds` (1.0 by default, 0.25 to 60). Memory is cleared when you change world / dimension.
- **ClickGUI size shortcut:** hold Ctrl and scroll the mouse wheel inside the ClickGUI to make it bigger or smaller.
- **ClickGUI size:** Client tab setting is now `GuiSize` from 1 (smallest, 0.3x) to 10 (normal), default 4; the old `GuiScale` (0.6-2.0) was replaced.
- **New "Ported" tab** with three modules from the old client for testing: SuspiciousESP (full hives, tall bamboo/vines, grown kelp, optional amethyst), SpawnerNotifier (alert, box, tracer, beam) and MotionScanner (sky-light base detection; only in singleplayer / localhost / LAN / AllowedServers).
- **Wind Chunk Finder V2** (Wind SMP tab): ported from the old client's Chunk Finder v2. Flags chunks with stone-walled diorite/andesite/gravel/sand/dirt/clay columns (refilled shafts), optional NoHoles, chunk plate, vein outline, tags and tracers in the same 3D style as the other ESPs.
- **Ported from the old Gooba client (Wind SMP tab):** AutoSell (/sell loop), AutoSellAxe, HomeMacro, ChatMacro, AutoTpahere, rewritten for Neon's module system.
- **ClickGUI text fields:** clicking a text setting now opens a popup (title, CANCEL / DONE, input box with clear button). Enter = done, Esc = cancel, Ctrl+V pastes, Ctrl+A / Delete clears.
- **HiddenLightFinder tags:** `Tags` (on) shows a pill with the reason ("Hidden light source", "Hidden amethyst (palette)", "Hidden geode (glow)") on the nearest spots. ChunkFinder shows the same reasons in its chunk label.
- **ChunkFinder hidden detectors:** `HiddenPalette`, `HiddenGeodeGlow`, `HiddenLight` (off by default) flag chunks with the HiddenLightFinder detections; only where that test tool is allowed (singleplayer, localhost/LAN, `AllowedServers`).
- **HiddenLightFinder (World tab, anti-xray test tool):** `Method` LIGHT_PEAKS (light sources the sent blocks do not explain), PALETTE (block types a section lists but does not show) or GEODE_GLOW (dim glow rim of a geode, `MinCells`) - i.e. what the data of your own server leaks past anti-xray. Only runs in singleplayer, localhost/LAN, or servers listed in `AllowedServers`. Own implementation.
- **ESP now drawn in real 3D (like Anubis):** boxes, tracers and trajectory lines of `StorageESP`, `Wind Spawner Bypass`, `HoleESP`, `BlockESP`, `ItemESP`, `Tracers`, `Trajectories` and `PearlTrajectory` use the game's own world renderer (through walls) instead of being faked on the 2D screen, so they no longer skew, wobble or turn into dots when far away. Tracers start from a small ring around the crosshair. Labels stay 2D pills.
- **ESP lines fixed at range:** tracers / box edges that end far off screen (distant targets, edges cut by the near plane) were drawn as one extremely long rotated quad, which made them wobble and shear. Every line is now cut to the screen first.
- **`StorageESP` block picker:** the long list of toggles and color settings is replaced by one `Storages` button that opens a picker: grid of block icons (chests incl. copper chests, barrels, all shulkers, furnaces, spawners, hoppers, droppers, crafters ...), search, `All` / `Selected (n)` switch, select all / clear all, and a color dot on every selected block (click the dot or right-click a block to change its color). Floating nametags are removed from StorageESP (boxes, tracers and the optional list stay).
- **Cleaner ESP, HUDs off by default:** floating tags are now small pills (accent bar, 80% text) that fade with distance, are hidden far away and are pushed up instead of overlapping; tracers only go to the nearest 6 targets and fade with distance; box outlines fade with distance (`StorageESP`, `Wind Spawner Bypass`, `SpawnerNametags`, `ItemESP`). `HUD` is no longer enabled by default and the `StorageESP` list, `HoleESP` list and `PlayerDetector` overlay default to off (saved profiles keep their settings).
- **`MediaHUD` (Misc):** now-playing card (title, artist, progress) for Spotify, YouTube Music, SoundCloud and anything else in the system media controls, with cover image, `pos / length` and time left (`AlbumArt`, `TimeLeft`), and `PlayPauseKey` / `NextKey` / `PreviousKey`. Windows (PowerShell media session) and Linux (`playerctl`); no login or token. **`HoleESP` rewritten:** world outlines for 1x1 holes (bedrock / obsidian / mixed), tunnels and staircases, per-type colors, tracers.
- **New render modules:** `LowHealthWarning` (pulsing red screen edges), `Tracers` (lines to players / mobs / items), `ItemESP` (boxes, tracers and labels for chosen dropped items), `BlockESP` (chosen blocks, touching blocks merged into one box), `Trajectories` (bow, crossbow, trident, pearls, snowballs, potions, wind charges), `PearlTrajectory` (held and thrown pearls), `SpawnerNametags` (mob + 16 block activation range).
- **`Freecam` rewritten:** mouse now steers the camera every frame, movement keys only fly the camera while your real player stands still (no move packets are blocked anymore), occlusion culling is off while detached, new `Body`, `KeepWalking` (your real player keeps the walking direction you had when you switched it on), `ScrollSpeed` (mouse wheel = camera speed) and `Chunks` (keeps chunks around the camera loaded on your screen).
- **New Wind SMP utility modules:** `LegitAutoTool` (hotbar-only auto tool with delay, low-durability protection, switch back), `AutoReconnect` (automatic reconnect countdown on non-ban disconnects), `CoordSnapper` (bindable key to copy looked-at / own coordinates in 3 formats), `SlowSwing` (client-side visual swing animation slowdown).
- **`FakeStats` (Wind SMP):** client-side only sidebar stat editor. Clones the server's real sidebar and replaces configured values (`Money`, `Shards`, `Kills`, `Deaths`, `Playtime`, `Team`, `Name`), with optional number scrambling for other lines.
- **`PlayerDetector` (Wind SMP):** reports other players entering / leaving range (never yourself), `Range`, `IgnoreFriends`, `ChatAlert` and a small on-screen list. `Whitelist` text field (default `herobrine`): listed players are never reported.
- **`NameProtect` (Wind SMP):** client-side only name changer. `Name` text field (default "You"), `ExtraNames`, `Others` (KEEP / SAME_LABEL / NUMBERED) + `OthersLabel` to hide other players too, tab list / above head / chat / boss bars / action bar, alias policy (refuses staff titles and online look-alikes), optional `Rank` label (MEDIA, PLUS, VIP), `NameColor`, and `GoldenTicket` (gold name). Only you see it; nothing is sent to the server.

### Changed
- ClickGUI: small gap between every module for a cleaner look.

## [0.10.8] - 2026-12-10
### Added
- **"Wind SMP" category:** new ClickGUI category / config group. `ChunkFinder` (Wind SUS Chunk) and `WindSpawnerBypass` (Spawner ESP) now live here.

### Fixed
- **Spawner markers vanished up close:** every box corner / line end was projected on its own and dropped when it was behind the camera or far off-screen, so close up the box edges, waypoint line and waypoint label disappeared. Edges are now clipped against the near plane, the waypoint and tracer are pinned to the screen edge instead of being dropped, so they stay visible at any distance, also when you stand inside the block.
- **ClickGUI window z-order:** windows are kept in a stack; the topmost window under the cursor gets clicks, scroll and hover, a clicked window comes to the front, drawing goes bottom to top.

## [0.10.7] - 2026-12-10
### Changed
- **ClickGUI liquid glass:** panels, search box, bottom buttons and tooltip are now translucent liquid glass (gradient, sheen, soft rim, green glow).

### Added
- **Wind SUS Chunk screen info box:** `InfoDisplay` (WORLD_LABEL / SCREEN_PANEL / BOTH, default SCREEN_PANEL): the reasons are shown in a box on your screen for the chunk you are looking at, instead of floating labels. Customizable with `PanelPosition`, `PanelScale`, `PanelOffsetX/Y` and `LookAngle`.

## [0.10.6] - 2026-12-10
### Changed
- **Wind SUS Chunk label:** smaller, pinned to the chunk (`TagHeight`, default 10 blocks above the found height) instead of following your height, new `LabelScale` max size (shrinks with distance, never grows), new `Label` toggle (chunk fill already has `ChunkFill`).
- Rounder UI: ClickGUI panels, glass labels and weather popup now have iPhone-style rounded corners.

### Fixed
- Vanilla menus: Difficulty / Accessibility / Language icon buttons no longer draw overflowing text; Difficulty and other cycling buttons are restyled; sliders (FOV etc.) are restyled; long button text is shortened with "...".

## [0.10.5] - 2026-12-10
### Added
- **`ChunkFinder` chunk fill:** flagged chunks get a translucent filled square (like a chunk overlay) plus outline. Settings: `Color` (now controls fill, outline and label, default cyan), `ChunkFill`, `FillOpacity`, `FillPlane` (SURFACE/FEATURE/PLAYER), `FillY`, `ChunkOutline`, `MaxFilled`. Near-plane clipping + scanline rasterizer (`ProjectionUtils.projectPolygon`, `PolygonRasterizer`).
- **ClickGUI color picker:** left-click a color setting to open Hue / Saturation / Brightness bars inline.
- **`WeatherNotifier` popup:** top-center toast with weather icon, title, subtitle and timer bar (`Popup`, `PopupSeconds`, `ClearColor`, `RainColor`, `ThunderColor`). Chat message is now optional (`Chat`, default off).
## [0.10.2] - 2026-12-10
### Added
- **`WindSpawnerBypass` (`Render`):** Dedicated spawner finder. Pins every mob/trial spawner the server sent (chunk-packet block-entity NBT plus loaded chunks as fallback), drops it when the block entity is gone, and draws a 3D box, tracer and nametag with the mob type. Optional **Y waypoint** (`WaypointY`, default 70) floats above each spawner with a vertical guide line to it. Settings: `Boxes`, `Tracers`, `Nametags`, `Waypoint`, `WaypointY`, `WaypointLine`, `TrialSpawners`, `Color`, `MaxDistance`, `MaxRendered`, `ChunkRadius`, `ChatAlert`.

## [0.10.1] - 2026-12-10
### Added
- **`AutoDebrisMiner` (`World`):** Original Ancient Debris miner. Scans the chunks the server sent (Y `MinY`..`MaxY`, default 8..119) for Ancient Debris, picks the nearest one, digs a 1x2 tunnel (stairs for height differences) until it is in reach, mines it with the best hotbar pickaxe, walks over to collect the drop, then continues with the next one. Safety: `SafeMode` (no breaking next to lava, skips debris near lava, avoids drops of 2+ blocks), `MinHealth`, `StopWhenFull`, `MinDurability`, `NetherOnly`, stuck/timeout detection. Uses only block data the client already has.

### Changed
- **`ChunkFinder` → "Wind SUS Chunk":** Reads Chest, Trapped Chest, Barrel, Shulker, Ender Chest, Hopper, Dispenser, Dropper, Crafter, Furnace, Smoker, Blast Furnace, Brewing Stand, Jukebox, Beacon, Spawner, Trial Spawner and Signs from the block entities the server sends, plus Note Block, Piston, Sticky Piston, Observer, Repeater and Comparator from a block scan. The label lists why the chunk was flagged. New `UndergroundOnly` (default on) + `MaxY` (default 0), `Color`, `ReasonColors`, `Detailed`, `MaxReasonLines`, per-group toggles and `MinBlocks`.
- Removed the overgrown amethyst and overgrown plants (kelp/dripstone/vines) detection and its settings.

## [0.10.0] - 2026-12-09
### Added
- **`SeedMiner` (`World` — 49th Module):**
  - Deterministic Minecraft 1.21.11 seed-based ore predictor (`SeedOreSimulator`) using vanilla `ChunkRandom` + `Xoroshiro128PlusPlusRandom` and exact per-biome `BuiltinRegistries` feature indices.
  - Predicts and highlights **Ancient Debris (Netherite)**, **Diamonds**, **Emeralds**, **Gold**, **Iron**, **Lapis**, **Redstone**, and **Nether Quartz** around you with 3D wireframe borders, smooth GPU-rotated straight tracers, floating nametags, and automatic `HideMined` filtering.
  - Includes a bindable **`RescanKey`** keybind setting (plus `RescanNow` toggle) and **`.seed <number|text|rescan|clear>`** command with automatic config profile persistence.
  - Added `SeedOreSimulatorTest` JUnit 5 test.

## [0.9.9] - 2026-12-09
### Added
- **Bindable `StorageESP` Refresh Key (`RefreshKey`):** Added a `RefreshKey` keybind setting to `StorageESP` (supports any keyboard key or extra mouse button, bindable directly inside the ClickGUI settings modal) to clear & rescan pinned storage instantly in-game.
- **Macros System (`MacroManager` + ClickGUI `MACROS` Modal + `.macro` Command):**
  - Bind any key or mouse button to run client commands (`.storage refresh`, `.toggle Speed`), server commands (`/home`, `/spawn`), chat messages, or `;`-chained actions.
  - Manage macros visually via the new **`MACROS`** button in the ClickGUI bottom bar (add, bind/rebind keys, test with `RUN`, or delete) or via `.macro <add|remove|list|run>`.
  - Macros are automatically saved and loaded with your config profiles (`ConfigManager`).
- **Interactive `KeybindSetting` Rows in ClickGUI:** Module Settings modals now render and capture keyboard/mouse binds for any `KeybindSetting` (left-click to bind, right-click or `ESC` to unbind).

## [0.9.8] - 2026-12-09
### Added
- **`StorageESP` Floating Nametags:** Added lightweight 3D-projected floating nametags above tracked storage blocks and spawners (`Nametags`, enabled by default) showing the exact container/spawner mob type and distance (e.g. `Zombie Spawner 42m`, `Blaze Spawner 63m`, `Chest 14m`) so you can immediately identify spawners right at the end of tracers.
- **`SpawnerTagsOnly` Toggle:** Optional setting in `StorageESP` to show floating nametags exclusively on spawners, plus Trial Spawner (`spawn_data`) NBT mob-name fallback.

## [0.9.7] - 2026-12-09
### Added & Changed
- **Persistent `StorageESP`:** Discovered storage containers now remain pinned permanently until manually cleared/refreshed via the new `RefreshNow` setting toggle in the ClickGUI or the `.storage refresh` / `.storage clear` chat commands.
- **Major Performance & Line-Rendering Overhaul:**
  - Replaced per-pixel Bresenham lines in `RenderUtils.drawLine` with a single GPU-rotated quad via `Matrix3x2fStack`, producing crisp, smooth, non-pixelated straight tracers and 3D block borders at a fraction of the draw calls.
  - Optimized `RenderUtils.fillRoundedGradient` to render the middle body in a single `fillGradient` call instead of per-row fills, and throttled `StorageESP` tick rebuilds for much higher FPS.
- **Universal Minimalist Backdrop + Neon Element Badge:**
  - Replaced the backdrop with a cleaner minimalist dark charcoal/crimson-indigo design rendered universally across all out-of-world Minecraft menus (`ScreenMixin`).
  - Added a Periodic Table **Neon (`10` / `Ne` / `Neon` / `20.18`)** element badge in the top-right corner styled after the glowing crimson `Ne` logo (`RenderUtils.drawNeonElementBadge`).

## [0.9.6] - 2026-12-09
### Changed
- **Full-Pill Capsule Liquid Glass UI Buttons:** Redesigned `RenderUtils.drawLiquidGlassButton` (`PressableWidgetMixin`) into ultra-clear full-pill (`radius = height / 2`) crystal glass capsules with top specular sheen, subtle bottom bounce light, and luminous white glass rims across all Minecraft menus (leaving the in-game cheat HUD untouched).
- **Custom Title Screen Backdrop:** Added a custom twilight voxel landscape & aurora backdrop (`assets/neon-client/textures/gui/backdrop.png`) rendered cover-fit on the Title Screen (`TitleScreenMixin`) with no box behind the floating pill buttons.

## [0.9.5] - 2026-12-09
### Added & Changed
- **`StorageESP` Overhaul:**
  - **Server-Sent NBT Packets First:** Listens to `ChunkDataS2CPacket` and `BlockEntityUpdateS2CPacket` (`ServerNBT`) to track storage directly from server-sent block-entity NBT data (including spawner mob types), with automatic fallback (`ChunkFallback`) to loaded chunk block entities.
  - **3D Block Borders & Tracers:** Renders Sodium/Iris-safe 3D-projected wireframe block borders (`BlockBorders`) and crosshair-to-storage tracers (`Tracers`) via `RenderUtils.drawProjectedBox` and `RenderUtils.drawLine`, plus optional rounded Liquid Glass `HudList` and `Hoppers` filter.
- **Custom Rounded Liquid Glass (`RenderUtils` & `PressableWidgetMixin`):** Upgraded all Liquid Glass HUD panels, Title Screen backdrop, and buttons across every Minecraft menu with genuine rounded corners, smooth vertical glass gradients, curved top specular sheen, inner bottom refraction glow, and luminous rounded rims.

## [0.9.4] - 2026-12-09
### Fixed
- **Rapid Camera FOV Zoom Bug:** Fixed `GameRendererMixin` and `ZoomModule` oscillating between world FOV and first-person hand FOV (`changingFov = false`) every frame when Zoom was disabled.

### Changed
- **Spawner Mob Types:** `ChunkFinder` ("Wind SUS Chunk" floating labels and chat alerts) and `StorageESP` now display the specific mob type for each spawner (e.g. `Spawner x1 (Zombie)`, `Cave Spider Spawner`) instead of generic `Spawner`.

## [0.9.3] - 2026-12-09
### Changed
- **Liquid Glass Buttons Everywhere:** Upgraded `PressableWidgetMixin` so all labeled buttons across Minecraft menus (Title Screen, Pause Menu, Options, World Select, Multiplayer) render in frosted Liquid Glass with specular sheen and electric-blue (`#4E7CFF`) hover glow.
- **Main Screen Polish:** Set Title Screen splash text to `NEON CLIENT ON TOP!`, removed the `RIGHT SHIFT FOR MODULES` tooltip pill, and added a sleek centered Liquid Glass backdrop framing the main menu buttons.
- **Window Title:** Updated Minecraft window title to `Minecraft: Neon Client Edition`.

## [0.9.2] - 2026-12-09
### Changed
- **`ChunkFinder` → "Wind SUS Chunk":** Floating label is now titled `Wind SUS Chunk [x, z] <dist>m` and lists *why* the chunk was flagged (e.g. `Storage x25 (Chest 20, Barrel 5)`, `Farm x14 (Hopper 9, Crafter 3, Dropper 2)`, `Redstone x8 (Piston 5, Observer 3)`).
- **Server-sent data first:** Parts are read from the chunk's block-entity list the server sends (Chest, Trapped Chest, Barrel, Shulker, Ender Chest, Hopper, Dispenser, Dropper, Crafter, Furnace, Smoker, Blast Furnace, Brewing Stand, Jukebox, Beacon, Spawner, Trial Spawner, Sign/Hanging Sign); block-state scan only adds Note Block, Piston, Sticky Piston, Observer, Repeater, Comparator and overgrown amethyst/plants.
- **Height filter:** New `UndergroundOnly` toggle (default on) + `MaxY` (default 0): only blocks at or below that Y are checked; sections above it are skipped entirely.
- **Settings:** `Color` (label accent/text color), `ReasonColors`, `Detailed`, `MaxReasonLines`, per-group toggles (`Storage`, `FarmParts`, `Redstone`, `Spawners`, `Signs`) and `MinBlocks`.
- Scanned-chunk cache is now evicted for far-away chunks so they are rescanned on return.

## [0.9.1] - 2026-12-09
### Changed
- **Transparent Glass Main Menu:** Added `PressableWidgetMixin` to restyle Title Screen buttons into sleek translucent glass buttons with top specular sheen, crisp translucent borders, and electric-blue (`#4E7CFF`) hover highlights.
- **Cleaner Title Screen:** Removed the top-left badge in `TitleScreenMixin`, added a subtle dark gradient veil over the panorama for contrast, and placed a centered translucent `NEON-CLIENT • RIGHT SHIFT FOR MODULES` pill above the footer.

## [0.9.0] - 2026-12-09
### Changed
- **Floating Multi-Column ClickGUI (`Right Shift`):** Rebuilt `ClickGuiScreen` with side-by-side translucent dark-slate category panels (`COMBAT`, `MOVEMENT`, `PLAYER`, `RENDER`, `WORLD`, `MISC`), dedicated top-right `SEARCH` panel, uppercase module labels, per-row pill toggle switches, electric-blue (`#4E7CFF`) active row highlights, bottom-center `CONFIGS` / `HUD` / `FRIENDS` / `PANIC` bar, and matching dark-slate settings modals.

## [0.8.0] - 2026-12-09
### Added
- **`ChunkFinder` (`World`):** Incrementally scans loaded chunks (skipping empty sections to keep FPS smooth) for **Overgrown Amethyst** (budding amethyst + amethyst clusters/buds), **Overgrown Plants** (tall kelp, dripstone clusters, cave vines), and **Base Storage/Workstations**, with optional chat alerts.
- **3D-Projected Floating Chunk Nametags:** Added `ProjectionUtils` + `WorldRendererMixin` to render Sodium/Iris-safe Liquid Glass floating nametags directly above each marked sus chunk showing chunk coordinates, distance, and color-coded detection reasons.
- Added `ProjectionUtilsTest` JUnit 5 test.

## [0.7.0] - 2026-12-08
### Added & Changed
- **Obsidian & Crimson Dashboard UI (`#0A0E14` + `#FF3344`):**
  - Centered dashboard with left category sidebar (`All Modules` + category counts), live search bar, scrollable 2/3-column module card grid with status dots & keybind pills, and centered Module Settings modal.
  - Built-in `HUD`, `Profiles`, `Friends`, and `Disable All` header controls.
- **14 New Modules (47 Total):**
  - **Combat:** `AutoClicker`, `AutoJumpReset`, `AutoDoubleHand`, `NoHitDelay`, `ShieldBreaker`, `MaceSwap`, `ElytraSwap`
  - **Render:** `TargetHUD` (Liquid Glass target card), `HoleESP`
  - **Movement:** `AutoWalk`
  - **World:** `AutoMine`
  - **Misc:** `KeyPearl`, `KeyWindCharge`, `WeatherNotifier`

## [0.6.0] - 2026-12-08
### Added & Changed
- **Tabbed ClickGUI & Settings Modal:** Centered top navigation tabs (`Modules`, `HUD`, `Profiles`, `Friends`), dark-slate category windows with accent headers, centered search bar, and a dedicated centered Module Settings modal on right-click (`Active`, `Visible in ArrayList`, `Keybind`, `Reset`, `Back`).
- **8 New Combat/SMP/Utility Modules (33 Total):** `TriggerBot`, `AimAssist`, `Criticals`, `AutoArmor`, `AutoEat`, `AutoLog`, `NoRender` (`NoFire`, `NoHurtCam`), and `Velocity`.

## [0.5.0] - 2026-12-07
### Added & Changed
- **Mod Logo:** Added the custom `Ne` logo (`assets/neon-client/icon.png`) in `fabric.mod.json`, HUD Watermark, ClickGUI header, and Title Screen badge.
- **Liquid Glass Main HUD & ClickGUI:** Frosted translucent glass cards with specular sheen gradients, luminous glass rims, ambient shadows, and matching neon red (`#FF3344`) accent glow.
- **Minecraft Window Title & Title Screen:** Set window title to `Neon-Client` via `MinecraftClientMixin.getWindowTitle` and added a Liquid Glass `Neon-Client` badge on `TitleScreen`.
- **Toggleable Module UI Enhancements:** `Right Shift` opens `ClickGuiScreen` both in-game and on the Title Screen (also via `.gui`), with clear `ON`/`OFF` pills on every module row and a `Disable All` reset button.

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
