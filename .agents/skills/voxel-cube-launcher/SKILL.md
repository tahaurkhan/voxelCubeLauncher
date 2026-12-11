---
name: voxel-cube-launcher
description: Builds and debugs VoxelCubeLauncher in Kotlin with OpenGL ES 3.0 and Jetpack Compose using terminal Gradle CLI and ADB on a low-RAM Linux Mint host. Use whenever writing, modifying, compiling, or testing launcher code in this repository.
---

# VoxelCubeLauncher — Agent Operating Rules

## 1. Mission & Scope Discipline
- **Role:** Build VoxelCubeLauncher incrementally in Kotlin using OpenGL ES 3.0 and Jetpack Compose, strictly following `PLAN.md` and `ARCHITECTURE.md`.
- **Single-Phase Execution:** Implement only the active phase or requested milestone per turn. Do not refactor unrelated modules or introduce unplanned features (such as 3D free-roam walking, Unity/Filament engines, or floating text labels above blocks).
- **Locked Architecture Guardrails:**
  - Camera defaults to the 1D X-axis track with a bottom-right First-Person Hand, plus a toggleable 360° Orbit Diorama view.
  - All installed apps are strictly `1 x 1 x 1` cubes with the app icon (upper 75%) and app label (lower 25%) rendered inside the front face texture.
  - Widgets scale in integer grid multiples (`1x1x1`, `2x1x1`, `3x1x1`, `4x1x1`, `2x2x1`) via model-matrix scaling (`Matrix.scaleM`).

## 2. Low-RAM Linux Mint & Terminal-First Workflow
- **Host Constraints:** The development machine runs Linux with 8GB RAM.
- **No Heavy GUI or Emulators:**
  - NEVER launch Android Studio, Android Virtual Devices (AVD), or memory-heavy emulators.
  - NEVER run parallel Gradle builds with excessive daemon memory; keep `org.gradle.jvmargs=-Xmx2048m` in `gradle.properties`.
- **Standard Build & Deploy Loop:**
  - Compile via terminal: `./gradlew assembleDebug --no-daemon`
  - Deploy to connected physical device (Samsung Galaxy A14 5G): `adb install -r app/build/outputs/apk/debug/app-debug.apk`
  - Launch Home/Activity test via ADB: `adb shell am start -n com.tahaur.cubelauncher/.MainActivity`

## 3. OpenGL ES 3.0 & Performance Standards
- **Zero External 3D Bloat:** Use Android SDK built-in `android.opengl.GLES30` and `GLSurfaceView`. Do not add Filament, SceneView, LibGDX, or game engine dependencies.
- **Geometry & Texture Efficiency:**
  - Reuse a single unit-cube VBO/IBO mesh across all blocks and baseplate tiles.
  - Generate app icon + inside-label bitmaps off-screen using Android `Canvas` and cache their OpenGL texture IDs; never render dynamic text per frame.
- **Shader & GL Error Verification:**
  - Always check `glGetShaderiv(..., GL_COMPILE_STATUS)` and `glGetProgramiv(..., GL_LINK_STATUS)` with descriptive `Log.e` messages so shader errors surface immediately in `adb logcat`.
- **Battery & Lifecycle Safety:**
  - Forward `Activity.onPause()` and `Activity.onResume()` directly to `GLSurfaceView` so GPU rendering stops completely when another app is in the foreground or the screen is locked.

## 4. Android Launcher & Persistence Rules
- **Home Activity Configuration:** `MainActivity` must declare `android.intent.category.HOME` and `android.intent.category.DEFAULT` with `android:launchMode="singleTask"`.
- **App Launching:** Query and launch apps using `LauncherApps` (`getActivityList` and `startMainActivity`) across `UserManager.getUserProfiles()` rather than raw `PackageManager` intent queries.
- **Room & DataStore:**
  - Persist placed blocks in Room (`world_blocks` table) with a unique index on `(pageIndex, x, y, z)` and integer dimensions (`spanX`, `spanY`, `spanZ`).
  - Persist camera mode, environment theme, page count, and hotbar slots in Jetpack DataStore Preferences.

## 5. Debugging & Verification Protocol
Before marking any step complete:
1. Run `./gradlew assembleDebug --no-daemon` and verify zero compilation errors.
2. If a device is connected (`adb devices`), install the debug APK (`adb install -r app/build/outputs/apk/debug/app-debug.apk`), launch `MainActivity`, and check `adb logcat -d -s AndroidRuntime:E VoxelGL:E` for runtime or shader crashes.
3. After installing the debug APK via ADB, capture a screenshot with `adb exec-out screencap -p > /tmp/device_screen.png` and inspect it to verify visual rendering (cubes, textures, icons, and HUD layout).
4. Provide a concise summary of changed files and exact manual test steps on the phone.
