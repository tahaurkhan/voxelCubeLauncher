# VoxelCubeLauncher

A lightweight, Minecraft-inspired **3D Voxel Android Home Launcher** (`com.tahaur.cubelauncher`) built with **Kotlin**, **OpenGL ES 3.0**, and **Jetpack Compose**—with zero external game engines.

Installed apps and built-in widgets live as interactive 3D cubes on a floating voxel baseplate.

<p align="center">
  <img src="docs/images/preview-hero.jpg" alt="VoxelCubeLauncher Hero Preview" width="48%" />
  <img src="docs/images/preview-showcase.jpg" alt="VoxelCubeLauncher Multi-View Showcase" width="48%" />
</p>

---

## Core V1 Features

- **1D Track Camera & First-Person Hand:** Smooth horizontal X-axis swipe track (`Track1DCamera`) with inertia, island-edge clamping, and a bottom-right walking-bob First-Person Hand (`FirstPersonHand`).
- **360° Orbit Diorama Mode:** One-tap toggle (`OrbitDioramaCamera`) to orbit, inspect, and manage your entire voxel island in 3D.
- **`1x1x1` Inside-Labeled App Cubes:** Every installed app is rendered as a `1x1x1` cube with its icon and label baked off-screen via Android `Canvas` into cached OpenGL ES 3.0 textures.
- **Multi-Ratio `WxHxD` Cubic Widgets:** Built-in interactive voxel widgets scaled on the integer grid:
  - **Battery / Torch** (`1x1x1`) — live battery percentage and camera flashlight toggle
  - **Analog Clock** (`1x1x1`) — live moving clock hands
  - **Digital Clock** (`2x1x1`) — local time and date
  - **Jukebox** (`2x1x1`) — media playback controls
  - **Search Slab** (`3x1x1` & `4x1x1`) — system search bar
  - **Weather Board** (`2x2x1`) — weather display board
- **Face-Snapping Build Mode:** Tap/hold to place, drag-move, or break blocks with AABB raycasting (`Raycaster`), ghost previews, and a Minecraft-style removal confirmation dialog.
- **6-Slot Hotbar & Searchable Inventory Drawer:** Quick-launch from the bottom hotbar or swipe up to search all installed apps and widget blocks.
- **Customizable Baseplate & Environment Themes:** Configurable baseplate width, multi-page island support, and `Grass`, `Obsidian`, and `Oak` themes (with System Auto / Light / Dark).

---

## Tech Stack

| Layer | Technology |
|---|---|
| **Language** | Kotlin (JVM 17) |
| **3D Rendering** | OpenGL ES 3.0 (`GLSurfaceView`, custom GLSL shaders, single shared unit-cube VBO/IBO) |
| **2D Texture Caching** | Android `Canvas` + `Bitmap` (`BlockTextureAtlas`, `WidgetTexturePainter`) |
| **HUD & Overlays** | Jetpack Compose (`Material 3`) |
| **Persistence** | Room (`world_blocks` table) + Jetpack DataStore Preferences |
| **App Discovery & Launch** | `LauncherApps` + `UserManager` (`AppRepository`) |
| **Unit Testing** | JUnit 4 (`testDebugUnitTest`) |

---

## Project Package Layout

```text
app/src/main/java/com/tahaur/cubelauncher/
├── MainActivity.kt              # Single-task HOME launcher host & Compose/GL bridge
├── camera/
│   ├── CameraController.kt      # Mode coordinator (TRACK_1D / ORBIT_DIORAMA)
│   ├── FirstPersonHand.kt       # Bottom-right hand bobbing & tap swing animation
│   ├── OrbitDioramaCamera.kt    # 360° spherical orbit camera
│   └── Track1DCamera.kt         # 1D X-axis swipe camera with inertia & bounds
├── data/
│   ├── AppRepository.kt         # LauncherApps query, launch & package change sync
│   ├── db/                      # Room database, DAO & WorldBlockEntity
│   └── prefs/                   # DataStore preferences & EnvironmentTheme
├── gl/
│   ├── BlockTextureAtlas.kt     # Off-screen Canvas-to-GL texture cache
│   ├── CubeMesh.kt              # Shared unit-cube VBO/IBO mesh
│   ├── GridOccupancy.kt         # Integer grid bounds & overlap validation
│   ├── Raycaster.kt             # Screen-to-world AABB slab raycaster
│   ├── ShaderProgram.kt         # GLSL shader compiler & uniform helpers
│   ├── VoxelGLSurfaceView.kt    # Touch/gesture handling & GL surface lifecycle
│   └── VoxelRenderer.kt         # Main OpenGL ES 3.0 scene & build renderer
├── ui/                          # Compose HUD, Hotbar, InventoryDrawer, Settings & Dialogs
└── widgets/                     # WidgetDataProvider & WidgetTexturePainter
```

---

## Build, Install & Test (Terminal CLI)

```bash
# Run JVM unit tests
./gradlew testDebugUnitTest --no-daemon

# Build debug APK
./gradlew assembleDebug --no-daemon

# Install to a connected Android device via ADB
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Launch MainActivity
adb shell am start -n com.tahaur.cubelauncher/.MainActivity
```
