# Neon Client & Launcher — Master Feature Plan (66 Items)

Comprehensive, codebase-aligned feature plan for **Neon Client** (MC 1.21.11 Fabric, currently 124 registered modules) and **Neon Client Launcher**.

> **Project Rules**
> - Every addition must be planned first and approved before implementation (`rule.md`).
> - All commits go directly to `Main` as `LoyalEurofighter` (no feature branches or PRs).
> - Every new visual/HUD module must respect F1/F3/Panic hiding (`PanicQualityGateTest`), and high-risk modules require an `ANTICHEAT_TEST_MATRIX.md` entry.

---

## A. Launcher — Mod & Instance Management (`launcher/`)

1. [x] **One-Click Modrinth Mod Updater** — Query Modrinth `/v2/version_files/update` for `1.21.11` Fabric mods in an instance (`powerTools.js`).
2. [x] **Pre-Launch Dependency Checker** — Parse `fabric.mod.json` inside `mods/*.jar` to flag missing/incompatible dependencies before launch.
3. [x] **In-Launcher Export & Log Viewer UI** — Wire `listNeonExports(gameDir)` into a dedicated Launcher modal for `stashes.json`, `waypoints.json`, `PacketLogger`, and `CoordSnapper`.
4. [x] **Crash-Log Auto-Diagnosis** — Parse `crash-reports/*.txt` on non-zero exit and highlight the offending mod/mixin + suggested fix.
5. [x] **World/Save Quick-Backup** — One-click zip backup of `saves/` before launching or updating MC versions.
6. [x] **Instance Save Migrator** — Copy selected singleplayer worlds between instances cleanly.
7. [x] **Per-Instance Java 21 Auto-Detector** — Scan system Java installations and auto-select Java 21 for `1.21.11`.
8. [x] **RAM-Aware JVM Flag Presets** — Auto-tune G1GC / ZGC flags based on detected system memory.
9. [x] **Modpack Import/Export (`.mrpack`)** — Import and export Modrinth `.mrpack` bundles directly.
10. [x] **Resource Pack & Shader Pack Manager** — Toggle/install/remove `resourcepacks/` and `shaderpacks/` per instance.
11. [x] **Mod Enable/Disable Toggle** — Rename `.jar` ↔ `.jar.disabled` per instance without deleting mods.
12. [x] **Duplicate Mod Detector** — Flag multiple versions of the same mod ID in `mods/` before launch.
13. [x] **Server Quick-Join Profile Picker** — Pair quick-join server entries (`extras.js`) with a default Neon Client profile.
14. [x] **Screenshot Gallery Search & Tagging** — Filter and tag screenshots by world/date inside the Launcher.
15. [x] **Offline / Localhost Fast-Launch Mode** — Skip update checks when launching `localhost` for Anticheat Lab testing.

---

## B. Client — HUD & Visual Polish (`Client-Only / Legit`)

16. [x] **Range-Aware `HitboxColorModule`** — Tint entity hitboxes when inside 3.0-block attack range (green for friends).
17. [x] **`ToastControlModule`** — Suppress recipe-unlock, tutorial, and advancement toasts (or route advancements to chat).
18. [x] **`DurabilityAlertModule`** — Audio + HUD warning when armor or held tool drops below configurable durability %.
19. [x] **`PaperDollModule` (`MiniMe`)** — Compact 3D player model in the corner showing sprint/sneak/glide/armor state.
20. [x] **`ClearDespawnModule`** — Flash dropped items as they approach their 5-minute despawn timer.
21. [x] **`DeathCoordsChatModule`** — Print formatted death coordinates + dimension to local chat on death.
22. [x] **`BiomeClockHudModule`** — Draggable `HudElement` showing current biome, local day/time, and moon phase.
23. [x] **`KeystrokesHudModule`** — Draggable WASD / Space / LMB / RMB keystrokes overlay.
24. [x] **`DirectionHudModule`** — Draggable compass bar (`N / NE / E ...`) with yaw readout.
25. [x] **`SpeedometerHudModule`** — Draggable blocks/sec (`m/s`) and `km/h` movement speed widget.
26. [x] **`SaturationHudModule`** — Show exact hunger saturation & exhaustion overlay on the food bar.
27. [x] **`HorseStatsHudModule`** — Display horse/donkey/camel speed, jump height, and max HP in inventory/mount.
28. [x] **`BeehiveInfoModule`** — Show bee count & honey level in hive/nest tooltips.
29. [x] **`MapTooltipModule`** — Render miniature map preview when hovering filled maps in inventory.
30. [x] **`NoFogModule`** — Client-side toggle to remove Nether/lava/water/blindness fog.
31. [x] **`BetterHurtCamModule`** — Configurable screen-shake intensity on taking damage (0%–100%).
32. [x] **`NoBobbingModule`** — Disable view-bobbing on walk while keeping hand-bobbing (or vice versa).
33. [x] **`AspectRatioModule`** — Custom camera FOV/aspect stretch for PvP recordings.
34. [x] **`FreeLookModule`** — Hold a key to orbit the camera 360° around your character without turning.
35. [x] **`SmoothZoomScrollModule`** — Scroll mouse wheel while zooming (`ZoomModule`) to adjust magnification smoothly.

---

## C. Client — Chat & UX (`Client-Only / Legit`)

36. [x] **`ChatSearchModule`** — `Ctrl+F` search bar inside `ChatScreen` + raise chat history cap from 100 to 1000 lines.
37. [x] **`ChatCopyButtonModule`** — Dedicated `[Copy]` suffix or right-click copy on any chat line.
38. [x] **`MentionAlertModule`** — Highlight your own username (or aliases) in chat with a sound ping.
39. [x] **`AutoGGModule`** — Configurable delayed `"gg"` on match-end chat triggers.
40. [x] **`ClickGuiKeybindSearch`** — Search modules by their bound key in ClickGUI `SEARCH` (e.g. `bind:R`).
41. [x] **`ClickGuiResetLayoutCommand`** — `.gui reset` command to restore default panel positions if dragged off-screen.
42. [x] **In-Game `.calc <expr>` Command** — Quick math & Nether/Overworld coordinate calculator in `CommandManager`.
43. [x] **In-Game `.ping` & `.tps` Command** — Print current latency, TPS, and server brand to local chat.

---

## D. Client — Performance & Stutter Guards (`Client-Only / Legit`)

44. [x] **`ParticleLimiterModule`** — Cap excessive explosion, potion, and totem particles during heavy PvP.
45. [x] **`EntityCullingModule`** — Skip rendering entities behind walls/outside frustum when enabled.
46. [x] **`FastChestModule`** — Option to render chests as static blocks (skipping lid animation) for FPS in storage rooms.
47. [x] **`WeatherParticlesOffModule`** — Disable rain/snow splash particles while keeping sky state intact.

---

## E. Client — SMP & Survival Utilities (`SMP Utility`)

48. [x] **`HotbarRefillModule`** — Auto-refill empty hotbar slots from matching stacks in inventory.
49. [x] **`AntiGhostBlockModule`** — Hotkey to re-sync nearby blocks with the server when desynced.
50. [x] **`ChestStealer / QuickSortModule`** — Hotkey to sort inventory/chest items by category/ID.
51. [x] **`AutoToolDurabilityGuard`** — Extend `LegitAutoToolModule` to avoid breaking tools below 5 durability.
52. [x] **`SafeScaffoldEdgeHighlight`** — Highlight the block face you're about to place on when bridging.
53. [x] **`ElytraDurabilityAlert`** — Loud audio + screen flash when equipped Elytra drops below 15 durability.
54. [x] **`VillagerTradePeekModule`** — Show enchanted book/trade summary above villager nametags when hovered.
55. [x] **`SpawnerRadiusPreviewModule`** — Draw the 16-block activation sphere & 9×9×9 spawn box around spawners.
56. [x] **`ChunkBorderToggleModule`** — Clean neon chunk-border overlay (without full F3+G clutter).
57. [x] **`LightLevelOverlayModule`** — Show red/yellow `X` markers on blocks where hostile mobs can spawn (`light == 0`).

---

## F. Client — Anticheat-Lab / High-Risk (`Anticheat-Lab / High-Risk`)

58. [x] **`AutoTotemStrictMode`** — Add inventory-open & packet-pacing options to `AutoTotemModule`.
59. [x] **`CriticalsPacketMode`** — Add GrimAC-benchmarked mini-jump vs packet mode selector in `CriticalsModule`.
60. [x] **`VelocityHorizontalVertical`** — Independent H/V knockback % sliders + GrimAC test row.
61. [x] **`MaceWindChargeCombo`** — Optional timed `KeyWindCharge` + `MaceSwap` sequence with configurable tick delay.
62. [x] **`ScaffoldTowerPacing`** — Configurable tower-jump delay & rotation smoothing for `ScaffoldModule`.
63. [x] **`AutoEatHealthThreshold`** — Trigger `AutoEatModule` on low HP as well as low hunger.
64. [x] **`AntiAfkModule`** — Randomized micro-look/sneak/jump intervals for local/private server testing.
65. [x] **`SeedStructureFinderModule`** — Experimental unloaded structure/biome lookup (strongholds, bastions, fortresses, trial chambers) extending `SeedMiner`.

---

## G. Launcher — Auto-Update on Launch (`launcher/`)

66. [x] **Auto-Update Modpack Mods on Every Launch** — Automatically update Modrinth mods inside the active modpack before launching Minecraft (with global Settings & per-pack Inspector toggles, skipped when Offline/Localhost Fast-Launch is enabled).

---

## Verification Strategy
- **Client**: Pure-Java logic helpers get JUnit 5 unit tests under `src/test/java/`; every new visual/HUD module must pass `PanicQualityGateTest` (`ModuleManager.disableAll()` + F1/F3 hiding); full `./gradlew test build --no-daemon` must pass before every commit.
- **Launcher**: `node -c` syntax check on all modified `.js` files + unit tests for pure-JS helpers.
- **Git**: Commit all approved batches directly to `Main` as `LoyalEurofighter` (no PRs).
