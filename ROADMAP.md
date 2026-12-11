# Neon Client — Feature Recommendations & Roadmap

Recommended additions for **Neon Client** (Minecraft 1.21.11 Fabric), curated around what is currently missing from the existing 67 modules.

---

## Visuals & HUD

- [ ] **Waypoints & Death Marker**
  Save and manage named 3D waypoints with automatic Overworld ↔ Nether coordinate conversion (`x/8`, `z/8`), distance beams, and an automatic marker where you last died.
- [ ] **Minimap / Radar HUD**
  Compact circular or square HUD overlay showing nearby players, friends (highlighted in green), mobs, and saved waypoints.
- [ ] **Breadcrumbs & Motion Trails**
  Smooth fading neon trail behind yourself, other players, or projectiles.
- [ ] **Armor, Potion & Totem HUD Widgets**
  Draggable HUD widgets (via the HUD Editor) showing armor durability bars, active potion timers, and remaining totems, ender pearls, and wind charges.
- [ ] **Custom Crosshair & Hitmarkers**
  Dynamic crosshair (gap expands on swing/jump), hitmarker flash + optional hit sound, and floating damage indicator popups.
- [ ] **Time & Weather Changer**
  Client-side time-of-day lock (e.g., permanent sunset/night) and clear-weather override.
- [ ] **ViewModel / Hand Tweaks**
  Customize first-person hand X/Y/Z offset, scale, and eat/swing animation angles (pairs with `SlowSwing`).
- [ ] **Shulker / Chest Peek**
  Hover over a shulker box or bundle in your inventory to preview its contents in a tooltip.

---

## World & SMP Utility

- [ ] **Seed Structure & Biome Finder**
  Extend `SeedMiner` / `SeedOreSimulator` to locate strongholds, ancient cities, bastions, nether fortresses, and trial chambers from the world seed.
- [ ] **Auto-Fish & Auto-Farm**
  Legit-feeling automatic fishing bobber reel/recast and crop replant helper.
- [ ] **Auto-Stash / Base Finder**
  Alert and log coordinates when a dense cluster of chests, barrels, or shulkers is detected (extends `StorageEsp`).
- [ ] **Chat Utilities**
  Chat timestamps, click-to-copy messages, spam deduplication (`[x3]`), and keyword highlight/pings.

---

## Combat & Movement (1.21.11 Meta)

- [ ] **Mace & Wind Charge Combo Assist**
  Fall-height HUD indicator showing predicted smash damage + optional auto-switch timing (extends `MaceSwap` & `KeyWindCharge`).
- [ ] **Elytra Boost / Bounce & Firework Key**
  Dedicated hotkey to fire a firework rocket without scrolling the hotbar, plus pitch-lock cruise assist for long Nether travel.
- [ ] **CPS, Combo Counter & Reach Preview**
  Clean HUD widgets for CPS, sprint-reset timing, and active combo count.
- [ ] **Pearl & Wind Charge Cooldown / Landing Alert**
  Visual cooldown ring + audio ping when an incoming ender pearl is about to land nearby (extends `PearlTrajectory`).

---

## Client Architecture & UX

- [ ] **Config Profiles & Quick Switch**
  Save/load multiple named presets (e.g., *SMP*, *Mace/Crystal PvP*, *Legit*, *Anarchy*) directly from the ClickGUI or via `.profile load <name>`.
- [ ] **Command Bar (`.` Commands)**
  In-game command system (`.bind`, `.toggle`, `.friend`, `.waypoint`, `.seed`, `.profile`, `.vclip`) with tab-autocomplete.
- [ ] **ClickGUI Search Bar & Favorites**
  Instant fuzzy search across all modules and pinned favorites at the top.
- [ ] **Keybind Macro System**
  Bind any key to execute chat commands or toggle multiple modules at once (e.g., *Combat Mode* or *Panic Hide All*).
