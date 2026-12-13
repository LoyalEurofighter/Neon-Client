# Neon Client — Feature Roadmap (MC 1.21.11 Fabric)

Phased roadmap for **Neon Client** (currently 109 registered modules) and **Neon Client Launcher**, audited against the existing codebase.

> **Risk Tiers**
> - `Client-Only / Legit` — Purely visual, HUD, or local UX; safe on any server.
> - `SMP Utility` — Gameplay/navigation helpers for survival & SMP; verify server rules.
> - `Anticheat-Lab / High-Risk` — Movement/combat automation; for singleplayer or local GrimAC benchmarking (requires an `ANTICHEAT_TEST_MATRIX.md` entry).

---

## Phase 0 — Architectural Foundations (Prerequisites)

These unblock multiple features across Phases 1–3 and should land first:

- [x] **Generic Draggable `HudElement` Registry** (`Client-Only / Legit`)
  Refactor `HudEditorScreen` (currently hardcoded to 3 `DragTarget`s: `WATERMARK`, `COORDS`, `STATS`) and `HudModule` into a unified registry so `TargetHud` and all new HUD widgets are draggable, snap-aligned, and respect F1/F3/Panic hiding.
- [x] **Per-Server / Per-World Persistence Store** (`Client-Only / Legit`)
  Add a store keyed by server address / singleplayer world name + dimension (atomic `.tmp`/`.bak` writes matching `ConfigManager`), separate from global profiles. Required by Waypoints, Death Markers, and Stash Logs.
- [x] **Shared Mixin Hooks** (`Client-Only / Legit`)
  Add the missing client hooks in `neon-client.client.mixins.json`: `HeldItemRenderer` (ViewModel), render-only weather/time hook, `InGameHud.renderCrosshair` cancel, `HandledScreen` tooltip render (Shulker Peek), `ChatHud` history (`[x3]` dedup + copy), and `ChatInputSuggestor` (`.` autocomplete).

---

## Phase 1 — Quick Wins & Low-Risk Polish

- [x] **Shulker Box Tooltip Peek** (`Client-Only / Legit`)
  Render a grid preview of Shulker Box contents (`DataComponentTypes.CONTAINER`) when hovering in inventory. *(Bundles already have native previews in vanilla MC 1.21.2+.)*
- [x] **Render-Scoped Time & Weather Changer** (`Client-Only / Legit`)
  Client-side time-of-day lock (e.g., sunset/night) and clear-weather override hooked strictly at render time so `WeatherNotifier` continues reading real world state.
- [x] **Armor, Potion, Totem & CPS/Combo HUD Widgets** (`Client-Only / Legit`)
  Draggable `HudElement` widgets for armor durability bars, active potion timers, remaining totems/pearls/wind charges, CPS, sprint-reset timing, and combo count.
- [x] **Custom Crosshair & Hitmarkers** (`Client-Only / Legit`)
  Dynamic crosshair with vanilla suppression (hidden on F1/F3/open screens) and optional hitmarker flash/sound. *(Note: floating damage popups are unreliable on servers that mask entity health.)*
- [x] **ViewModel / Hand Tweaks** (`Client-Only / Legit`)
  Customize first-person hand X/Y/Z offset, scale, and swing/eat angles (pairs with `SlowSwing`).
- [x] **Chat Utilities** (`Client-Only / Legit`)
  Timestamps, click-to-copy messages, spam deduplication (`[x3]`), and keyword highlight pings.
- [x] **Standalone `KeyFirework`** (`SMP Utility`)
  Dedicated hotkey to fire a firework rocket without scrolling the hotbar (split out from higher-risk Elytra automation).
- [x] **Client UX Deltas** *(building on existing `ConfigManager`, `CommandManager`, `MacroManager`, and ClickGUI `SEARCH`)* (`Client-Only / Legit`)
  - [x] Bundled starter profiles (*Legit*, *SMP*, *Mace PvP*, *Anticheat Lab*) + profile delete button in the ClickGUI `CONFIGS` modal.
  - [x] `.` command tab-autocomplete via `ChatInputSuggestor` *(+ `.waypoint` command pending Phase 2)*.
  - [x] Fuzzy matching + pinned **Favorites** in the existing ClickGUI `SEARCH` panel.

---

## Phase 2 — Core SMP & 1.21.11 Meta

- [x] **Waypoints & Death Marker** (`SMP Utility`)
  Named 3D waypoints backed by the Phase 0 per-server/dimension store, automatic Overworld ↔ Nether coordinate conversion (`x/8`, `z/8`), distance culling, and an automatic last-death marker. *(Simple vertical lines via `WorldDraw` / `GizmoDrawing`; optional custom render layer for translucent beams.)*
- [x] **Stash / Base Coordinate Logging** *(extends `ChunkFinder` & `StorageESP`)* (`SMP Utility`)
  Build on `ChunkFinderModule`'s existing storage/farm chunk scanning and chat alerts by adding multi-chunk clustering, reload deduplication, persistent disk logging, and one-click Waypoint creation.
- [x] **Mace & Wind Charge HUD / Combo Assist** *(extends `MaceSwap` & `KeyWindCharge`)* (`SMP Utility` / `Anticheat-Lab`)
  HUD fall-height & predicted smash damage readout (MC 1.21+ piecewise 4/2/1 fall scaling, Density/Breach, fall-reset tracking). Keep optional auto-switch timing gated with rotation/slot pacing and a GrimAC test entry.
- [x] **Pearl & Wind Charge Landing Alert** *(extends `PearlTrajectory` & `Trajectories`)* (`SMP Utility`)
  Visual cooldown ring + audio ping when an incoming ender pearl or wind charge is predicted to land nearby. Fix `PearlTrajectory` handling when `pearl.getOwner()` is `null` on multiplayer and improve Wind Charge drag modeling in `Trajectories`.

---

## Phase 3 — High-Effort / Optional & Experimental

- [x] **Lightweight Entity & Waypoint Radar HUD** (`SMP Utility`)
  Compact circular/square radar showing nearby players, friends (green), mobs, and waypoints (respects F1/F3/Panic). Preferred over a full terrain minimap, since players can already install Xaero's Minimap via the Launcher's Modrinth browser.
- [x] **Breadcrumbs & Motion Trails** (`Client-Only / Legit`)
  Smooth fading neon line trails via `WorldDraw` behind yourself, other players, or projectiles.
- [x] **Auto-Fish & Auto-Farm** (`Anticheat-Lab / High-Risk`)
  Configurable randomized delay bounds, durability guards, supported crop list, and `currentScreen == null` safety guard.
- [x] **Elytra Pitch-Lock Cruise & Bounce** (`Anticheat-Lab / High-Risk`)
  Pitch-lock cruise assist for long Nether travel; Elytra Bounce strictly tagged as high-risk / anticheat-lab only.
- [ ] **Seed Structure & Biome Finder (Experimental)** *(extends `SeedMiner`)* (`SMP Utility`)
  Unloaded structure/biome lookup (strongholds, ancient cities, bastions, fortresses, trial chambers). *Caveat:* `SeedOreSimulator` currently reads biomes from loaded chunks only; full unloaded prediction requires an MC 1.21.11 multi-noise biome + `ConcentricRings`/`RandomSpread` structure engine and does not work on servers without the raw seed or with Paper/Purpur custom `feature-seeds`.

---

## Mod ↔ Launcher Synergies (`launcher/`)

- [x] **Sync `config/neon-client/` Across Instances** (`Client-Only / Legit`)
  Extend `launcher/src/main/powerTools.js` (`SYNC_FILE_MAP`, currently `options.txt`, `servers.dat`, `hotbar.nbt`) to optionally sync Neon Client profiles, friends, macros, HUD layout, and waypoints.
- [x] **Per-Server Profile Picker & Auto-Profile Switching** (`Client-Only / Legit`)
  Pair Launcher quick-join servers (`launcher/src/main/extras.js`) with a Neon Client profile selector, plus optional in-mod auto-switching (e.g., auto-load *Legit* on public servers and *Anticheat Lab* on localhost).
- [x] **In-Launcher Log & Export Viewer** (`Client-Only / Legit`)
  Surface `PacketLogger`, `CoordSnapper`, and stash-finder exports inside the Launcher UI alongside the Screenshot Library.
- [x] **Quality Gates for All New Features** (`Client-Only / Legit`)
  Verify `Panic` hides all new visual/HUD overrides, verify Sodium + Iris rendering compatibility, and add unit tests for pure logic modules.
