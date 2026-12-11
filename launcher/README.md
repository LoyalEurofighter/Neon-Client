# Neon Client Launcher

Desktop launcher & dual auto-updater for **Neon-Client** (Minecraft `1.21.11` Fabric), available for **Linux** (`.AppImage`, `.deb`, `.tar.gz`) and **Windows** (`Setup .exe`, `Portable .exe`).

## Features
- **Modrinth App × Neon Liquid Glass UI:** Left vertical icon rail with hover tooltips and emerald active indicators, Modrinth-style **"Jump back in"** instance cards grid with hover Play overlay, vibrant `#1BD96A` Play button, global top-bar progress pill, minimalist backdrop, and compact Periodic Table **Neon (`10 Ne`)** badge.
- **In-App Custom Java Performance Runtimes:** Download, install, switch between, and remove multiple Java 21+ engines directly inside the launcher for top FPS:
  - **Oracle GraalVM 21** (`PEAK FPS`), **Oracle GraalVM 25** (`ZGC ULTRA`), **Azul Zulu 21** (`LOW LATENCY`), **Eclipse Temurin 21**, **Amazon Corretto 21**, and **BellSoft Liberica 21**.
  - One-click tuned JVM GC flag presets (**GraalVM Peak FPS G1GC**, **Generational ZGC**, **Java 25 Default ZGC**, **Low-Pause Shenandoah GC**).
- **Modpacks + Modrinth & CurseForge Discover:**
  - Ships with the 12-mod **Neon Performance Pack** (Fabric API, Sodium, Lithium, FerriteCore, ImmediatelyFast, Entity Culling, More Culling, BadOptimizations, Dynamic FPS, etc.).
  - Create custom modpacks, import local `.mrpack` / CurseForge `.zip` archives, or browse & install **Mods**, **Shaders** (auto-installing **Iris**), **Resource Packs**, and full **Modpacks** directly from **Modrinth** and **CurseForge**.
- **Accounts & Skin Studio:** Sign in with **Microsoft OAuth**, a **Minecraft User Access Token**, or an **Offline** test account, preview Front/Back pixel skins (Classic/Slim), import skins by username or PNG, and upload skins & toggle capes directly on Mojang.
- **Dual Auto-Updater:** Keeps both **Neon-Client** (`v*`) and **Neon Client Launcher** (`launcher-v*`) up to date automatically.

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
