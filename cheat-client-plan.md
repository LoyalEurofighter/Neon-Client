# Minecraft Fabric Client: Foolproof Plan from Start to End

> **Scope & Ground Rules:** Assumes Minecraft Java Edition with the Fabric loader, built and tested in singleplayer or on your own local test server. Do not use cheat modules on public servers—it gets you banned and ruins the game for others. Running your own local server with an anticheat is also the best way to benchmark what your server-side checks catch and where false positives happen.

---

## Pre-Flight Decisions (Lock These Before Coding)

Making these choices up front prevents painful rewrites later:

1. **Pin one Minecraft version** (e.g. `1.21.4`) and its matching JDK (JDK 21 for MC 1.20.5+). Do not try to support multiple MC versions on day one.
2. **Pick one mapping set** (`Yarn` is the easiest to read for learning; `Mojang Mappings` matches official/decompiled names if you use Stonecutter later). Switching mid-project touches every Mixin and wrapper.
3. **Include Fabric API** (or explicitly commit to pure Fabric Loader): Including `fabric-api` makes keybinds, client commands, HUD hooks, and Mod Menu integration much cleaner and avoids fragile Mixins.
4. **Use split client/common source sets** (`src/main` vs `src/client`): Put everything in `src/client` and mark your mod `"environment": "client"` in `fabric.mod.json` so client-only classes (`MinecraftClient`, `DrawContext`) never crash a dedicated server if someone drops the jar into a server `mods/` folder.

---

## Phase 1: Setup & Dev Ergonomics

1. **Install tooling**: JDK 21 (JetBrains Runtime / JBR recommended for better hot-swapping) and IntelliJ IDEA.
2. **Generate project**: Use the official Fabric Template Mod Generator with **Split client and common sources** enabled.
3. **Centralize versions**: Keep `minecraft_version`, `yarn_mappings`, `loader_version`, and `fabric_version` pinned in `gradle.properties`. Commit the Gradle wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/`).
4. **Enable strict Mixin checks immediately**: Add `-Dmixin.debug.verify=true` and `-Dmixin.debug.export=true` to your IntelliJ `Minecraft Client` run configuration so broken Mixin targets fail loudly at startup instead of silently doing nothing.
5. **Add dev-runtime compatibility mods**: Add **Mod Menu** and **Sodium** via `modLocalRuntime` in `build.gradle` early so you catch rendering/UI conflicts during development instead of at the very end.
6. **Confirm `runClient` boots**: Verify the game launches, your mod initializes in `ClientModInitializer`, and hot-swap works.
7. **Set up Git properly**: Create a `.gitignore` excluding `run/`, `build/`, `.gradle/`, and local IDE state before your first commit.

---

## Phase 2: Core Architecture (Foolproofed)

Design these foundations before writing any modules so you don't have to refactor every module later:

1. **Event Bus (with priorities, cancellation, and thread awareness)**:
   - Use a lightweight bus (or Orbit) supporting listener priority (`HIGHEST` to `LOWEST`) and cancellable events.
   - Core events:
     - `InGameTickEvent` (only fired when `mc.player != null && mc.world != null`)
     - `Render3DEvent` / `Render2DEvent`
     - `PacketEvent.Send` / `PacketEvent.Receive` (cancellable)
     - `KeyEvent` / `MouseButtonEvent`
     - `WorldChangeEvent` / `DisconnectEvent` (for resetting transient module state)
   - **Thread-safety rule**: Netty packet handlers (`PacketEvent.Receive` / `Send`) run on network I/O threads, not the main client thread. Keep packet listeners lock-free/read-only, or marshal state changes onto the main thread with `mc.execute(...)` to avoid `ConcurrentModificationException`.

2. **Safe Mixin Hooks**:
   - Inject into `MinecraftClient`, `GameRenderer`, `ClientPlayNetworkHandler`, `ClientConnection`, etc., and emit events from there.
   - **Avoid `@Redirect`**—it breaks compatibility with Sodium, Iris, and other mods. Use `@Inject` and **MixinExtras** (`@WrapOperation`, `@ModifyExpressionValue`, `@WrapWithCondition`, bundled in modern Fabric Loader).
   - Register mixins in your `*.client.mixins.json` (`"environment": "client"`), never the common mixin config.

3. **Abstraction / Utility Layer (Isolate MC internals early)**:
   - Wrap volatile Minecraft APIs behind small helpers (`PlayerUtils`, `InventoryUtils`, `RotationUtils`, `RenderUtils`, `PacketUtils`) instead of calling `MatrixStack`, `BufferBuilder`, or `ClientPlayerInteractionManager` directly inside 20 modules. When Minecraft updates, you fix the wrappers once.

4. **Module System**:
   - Abstract `Module` base class: `name`, `description`, `category`, `keybind`, `enabled`, `drawn` (show in HUD ArrayList or hide), `autoDisable` flags (e.g., disable on disconnect or death), `onEnable()`, `onDisable()`, `onDisconnect()`.
   - Always guard `onEnable()` / `onDisable()` against `mc.player == null || mc.world == null` (e.g. when a config loads on the title screen!).
   - `ModuleManager` that registers modules, supports lookup by class and name, and routes events only to enabled modules (with per-module exception handling or clean logging so one buggy module doesn't crash the whole client).

5. **Settings System**:
   - Typed settings attached to modules: `BooleanSetting`, `NumberSetting` (with `min`, `max`, `step` clamping), `EnumSetting`, `ColorSetting`, `KeybindSetting`, and `BlockListSetting` (useful for Xray/Nuker/Storage filters).
   - Add `visibleWhen(() -> ...)` predicates so sub-settings hide cleanly in the UI when irrelevant.
   - Add `onChanged(callback)` hooks so modules react immediately when a setting changes (e.g., updating visuals without polling every tick).

6. **Friends / Target Filter System**:
   - A small `FriendManager` (plus entity-type filters: Players, Hostiles, Passives) shared across Combat and Render modules so ESP/Aura don't treat allies or test dummies blindly.

7. **Crash-Proof Config & Profile Persistence**:
   - Save and load modules, keybinds, settings, HUD positions, and friends as JSON, including a `schemaVersion` field for future migrations.
   - Support **named profiles** (e.g., `default.json`, `anticheat-lab.json`).
   - Use **atomic saves** (write to `config.json.tmp`, then replace `config.json`) and keep a `.bak` fallback so a crash mid-write never wipes your settings.
   - Auto-save on ClickGUI close and via a shutdown hook (debounced).

---

## Phase 3: User Interface & Controls

1. **Input & Keybind Handling**:
   - Handle both keyboard keys and mouse buttons (`GLFW` key/mouse codes), plus **Toggle vs Hold** bind modes.
   - **Menu guard**: Never trigger module keybinds when `mc.currentScreen != null` (so typing in chat, signs, anvils, or inventory search never toggles modules). Only the ClickGUI toggle key (e.g., `Right Shift`) should close the ClickGUI when it's open.

2. **ClickGUI**:
   - Subclass Minecraft's `Screen` with `shouldPause() -> false`.
   - Start with clean 2D `DrawContext` rendering (rectangles, borders, text, scissor-clipped scrolling panels)—don't overengineer custom OpenGL/NanoVG pipelines in v1.
   - Include a **Search Bar** (essential once you pass ~12 modules), category panels, module toggles, setting widgets, and tooltips/descriptions.
   - Account for GUI scale so text and hitboxes align across different window sizes.

3. **HUD & Simple HUD Editor**:
   - Render via `HudRenderCallback` (or `InGameHud` mixin), and **respect `F1` (`mc.options.hudHidden`) and `F3` (`shouldShowDebugHud()`)** so your HUD never collides with vanilla debug overlays.
   - Core elements: sorted `ArrayList` (ignoring `drawn == false` modules), coordinates + Overworld/Nether conversion, FPS, server TPS estimate / ping, and active profile indicator.
   - Support draggable positions or corner anchors so HUD elements don't cover potion icons or chat.

4. **Command System**:
   - Intercept outgoing chat messages in `ClientPlayNetworkHandler.sendChatMessage` using a prefix (e.g., `.`), and support `.say <msg>` to send literal messages starting with `.` if needed. (Note: `sendChatCommand` is for `/commands`, whereas `.commands` are intercepted before sending as chat.)
   - Essential commands:
     - `.help [command]`
     - `.toggle <module>`
     - `.bind <module> <key|none>`
     - `.set <module> <setting> <value>`
     - `.config <save|load|list|delete> <name>`
     - `.friend <add|remove|list> <name>`
     - **`.panic`** — immediately disables all active modules and restores vanilla client state (invaluable for resetting cleanly during testing).

---

## Phase 4: Modules (Easiest & Most Useful First)

Build in this order—each tier teaches the prerequisites for the next:

### Tier 0: Solo Dev & Testing Utilities (Build First)
| Module | Purpose & Implementation Notes |
|--------|-------------------------------|
| `FakePlayer` | Spawns a client-side dummy player entity in singleplayer so you can test ESP, Nametags, and Combat modules without a second account. |
| `PacketLogger` | Logs filtered outgoing (`C2S`) and incoming (`S2C`) packets to chat or a log file. Essential for debugging movement, inventory, and anticheat flags. |

### Tier 1: Render (Teaches rendering hooks, camera math, and GL state hygiene)
| Module | Implementation Notes & Pitfalls |
|--------|--------------------------------|
| `Fullbright` | Modern MC clamps `SimpleOption` gamma. Use a `LightmapTextureManager` mixin or client-side Night Vision instead of just setting gamma to `10.0`. |
| `Zoom` | Smoothly interpolate FOV and optionally scale mouse sensitivity while held. |
| `Freecam` | Detach camera/input from the player entity cleanly. Great for inspecting builds and watching your own player/anticheat behavior. |
| `ESP & Tracers` | Render relative to `camera.getPos()`, toggle depth test cleanly, and always restore RenderSystem/GL state. Test with Sodium/Iris early. |
| `Nametags` | Project 3D entity positions to 2D screen space (or billboard cleanly in 3D), scale with distance, and avoid colliding with armor/health overlays. |
| `Storage ESP` | **Performance trap:** Never scan thousands of blocks every tick/frame. Track block entities via loaded chunks or chunk-load/update events and cache them. |

### Tier 2: Player (Teaches tick logic, player state, and interaction timing)
| Module | Implementation Notes & Pitfalls |
|--------|--------------------------------|
| `AutoSprint` | Only sprint when moving forward, hunger > 6, not sneaking, and not colliding horizontally; reset sprint cleanly in `onDisable()`. |
| `SafeWalk` | Hook `clipAtLedge` so you don't walk off block edges. Build this *before* Scaffold. |
| `FastPlace` | Add a configurable tick delay (`0–4`) and an item whitelist/filter (blocks only vs all items) so you don't accidentally spam ender pearls, buckets, or food. |
| `AutoTool` | Switch to the fastest tool on block attack, optionally restore the previous hotbar slot afterward, skip tools near breaking (`durabilityThreshold`), and never swap while eating/using an item. |
| `NoFall` | *Bridge to Movement:* Naive `onGround = true` packet spoofing has edge cases on ladders, water, elytra, and modern fall-damage tracking—a great first exercise for comparing client vs server validation. |

### Tier 3: Movement (Teaches vanilla attributes, abilities, and packet/server checks)
| Module | Implementation Notes & Pitfalls |
|--------|--------------------------------|
| `Step` | In MC 1.20.5+, start by modifying `EntityAttributes.STEP_HEIGHT` (cleanest) before experimenting with packet-based >1 block step. Restore the default attribute in `onDisable()`. |
| `Flight` | Restore `abilities.allowFlying` and `abilities.flying` in `onDisable()`, and check game mode so toggling Flight off in Creative/Spectator doesn't drop you out of the sky. |
| `Timer` | Adjust tick speed via `RenderTickCounter` / dynamic tick multiplier—extremely useful for testing server-side tick-rate/timer checks. |
| `Speed` | Handle ground-state transitions, jump timing, and server rubberband (`PlayerPositionLookS2CPacket`) detection cleanly. |

### Tier 4: Combat (Teaches inventory sync, attributes, and silent rotations)
| Module | Implementation Notes & Pitfalls |
|--------|--------------------------------|
| `AutoTotem` | Check `currentScreen` carefully—calling `clickSlot` while a chest or crafting menu is open causes inventory desyncs or dropped items. Support priority rules (totem below health threshold vs shield/food). |
| `Reach / Hitbox` | In MC 1.20.5+, use `PLAYER_ENTITY_INTERACTION_RANGE` / `PLAYER_BLOCK_INTERACTION_RANGE` attributes cleanly, and note that vanilla servers enforce a hard server-side reach cap even without an anticheat. |
| `KillAura` | Build **after** `RotationUtils` and `FriendManager`: support target filters (players/mobs/friends), 1.9+ attack cooldown pacing (`getAttackCooldownProgress`), and silent server-side rotation packets so your client camera doesn't snap violently. |

### Tier 5: World (Hardest — Do Last)
| Module | Implementation Notes & Pitfalls |
|--------|--------------------------------|
| `Xray` | **Sodium warning:** Sodium replaces vanilla's block occlusion path (`BlockOcclusionCache`), so hooking only vanilla `Block.shouldDrawSide` breaks when Sodium is installed. Trigger `mc.worldRenderer.reload()` on enable/disable. |
| `Nuker` | Rate-limit blocks per tick, respect reach and breaking progress (`ClientPlayerInteractionManager`), and filter by `BlockListSetting` to prevent server/world desyncs. |
| `Scaffold` | Most complex module here: combines `SafeWalk`, hotbar block selection, silent rotations, `interactBlock` face validation, and optional tower logic. Leave this for last. |

---

## Phase 5: Testing, Anticheat Lab & Polish

1. **Automated Unit Tests (Pure Java, no MC launch required)**:
   - Write JUnit tests for `EventBus` (priority order, cancellation), `Settings` clamping, `Config` JSON save/load + corrupt-file recovery, `FriendManager`, and `RotationUtils` math.
2. **Local Anticheat Lab**:
   - Run a local Paper/Purpur server on `localhost` with your anticheat (or an open-source reference like GrimAC) installed.
   - Maintain a **Test Matrix** per module: `(Module, Settings, Expected Check, Actual Flag/Latency, Legit False-Positive Check)` to systematically find what your anticheat misses or false-flags.
3. **Null-Safety & Disconnect Stress Test**:
   - Test toggling modules in the main menu, mid-connection, during Nether/End portal transitions, on death/respawn, and on server kick/disconnect.
4. **Mod Compatibility Matrix**:
   - Verify boot and gameplay alongside **Sodium**, **Iris** (with shaders on), **Mod Menu**, and **Lithium**. Check `latest.log` for any Mixin warnings.
5. **Performance Profiling**:
   - Eliminate per-frame/per-tick allocations (`new Vec3d`, `new BlockPos`, streams) inside `Render3DEvent` and `InGameTickEvent`.
   - Profile with **Spark** or **Java Flight Recorder (JFR)** to catch frame-time spikes.

---

## Phase 6: Release & Long-Term Maintenance

1. **Verify `fabric.mod.json`**: Confirm metadata, `"environment": "client"`, `depends`/`suggests`, icon, and license are accurate.
2. **CI/CD Automation**: Set up a GitHub Actions workflow that runs `./gradlew test build` and Mixin verification on every push/PR.
3. **Build & Release**: Build the distributable jar via `./gradlew build` (in `build/libs/`), attach a clear `README.md`, `CHANGELOG.md`, and `LICENSE`.
   - *Licensing note:* If you study open-source GPL-3.0 clients (such as Meteor Client), understand the code conceptually and write your own—do not copy GPL code into a differently licensed project.
4. **Version Updates**: Update `gradle.properties`, boot with `-Dmixin.debug.verify=true` to list every broken Mixin at once, and update your Phase 2 wrappers (`RenderUtils`, `PlayerUtils`). If you later support multiple MC versions simultaneously, look into **Stonecutter**.

---

## Learning Resources

- **Fabric Docs** (`docs.fabricmc.net`) — split source sets, Mixins, and rendering events
- **MixinExtras Wiki** — `@WrapOperation`, `@ModifyExpressionValue`, and conflict-free hooks
- **Open-source clients** (e.g., Meteor Client) — study architecture, event bus design, and rendering patterns

---

## Suggested Milestones (Instead of Trying Everything at Once)

1. **Milestone 1 — Skeleton & Safety Net:** Split-source project booting with Mixin verification + Sodium/ModMenu, thread-safe EventBus, `ModuleManager`, `Settings`, atomic JSON config, `FakePlayer`, and `Fullbright` + `AutoSprint` working in singleplayer.
2. **Milestone 2 — Controls & UI:** Keybind manager (with menu guard), ClickGUI with search bar, F1/F3-aware HUD, `.panic` / `.toggle` / `.config` commands, plus `PacketLogger`, `ESP`, and `SafeWalk`.
3. **Milestone 3 — Advanced Modules & Anticheat Lab:** `RotationUtils`, `InventoryUtils`, `AutoTotem`, `KillAura`, `Xray` (Sodium-compatible), `Scaffold`, JUnit test suite, and a full test-matrix pass on your local anticheat server.
