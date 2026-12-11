# Neon Client Launcher

Desktop launcher & dual auto-updater for **Neon-Client** (Minecraft `1.21.11` Fabric), available for **Linux** (`.AppImage`, `.deb`, `.tar.gz`) and **Windows** (`Setup .exe`, `Portable .exe`).

## Features
- **In-Game Liquid Glass Aesthetic:** Matches Neon Client's minimalist charcoal/crimson-indigo backdrop, top-right Periodic Table **Neon (`10 Ne`)** element badge, full-pill capsule Liquid Glass buttons, sliding segmented glass nav bar, and emerald ClickGUI toggle switches.
- **Dual Auto-Updater:**
  - **Neon-Client Mod Auto-Updater:** Fetches the latest `v*` release from GitHub, downloads `neon-client-*-mc1.21.11.jar`, removes older copies automatically, and keeps **Fabric API** (+ optional **Sodium**, **Lithium**, **Mod Menu**) synced from Modrinth.
  - **Launcher Self-Updater:** Detects `launcher-v*` releases on GitHub and updates in-place on Linux AppImage or via installer/portable swap on Windows.
- **Cross-Platform Minecraft Integration:**
  - Auto-detects official `.minecraft`, Prism Launcher, Modrinth App, MultiMC, and Flatpak installs on Windows and Linux.
  - Installs Fabric Loader `1.21.11` and syncs a `Neon Client 1.21.11` profile with custom RAM & JVM args.
  - Supports **Sync & Open Official/Prism Launcher** (for Microsoft accounts) and **Direct Launch Standalone** (Java 21+, live Console output).

## Development & Building

```bash
cd launcher
npm install
npm test

# Run locally in dev mode
npm start

# Package for Linux (.AppImage, .deb, .tar.gz)
npm run build:linux

# Package for Windows (NSIS Setup .exe + Portable .exe)
npm run build:win
```
