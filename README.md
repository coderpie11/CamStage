# CamStage

**CamStage** is an offline-first, open-source native Android presentation and picture-in-picture recording studio. Present images, animated GIFs, and video clips with GPU-accelerated GLSL transitions, live annotations rendered behind a customizable circular front-camera overlay, and hardware-encoded MP4 recording—with zero cloud dependencies, zero network permissions, and zero screen-capture overlays in your final video.

---

## Key Capabilities

- **100% Offline & Private:** Zero `INTERNET` permission, zero AI SDKs, zero analytics, and zero external uploads.
- **Non-Destructive Project Vault:** Imports media from the in-app picker or Android Gallery Share Sheet (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`) into isolated project storage (`filesDir/Projects/<projectId>/`) without touching originals.
- **Dual-Surface GPU Recording:** Renders directly to both the live preview and a hardware `MediaCodec` `InputSurface` via OpenGL ES 3.0—no `MediaProjection` or `FLAG_SECURE` hacks, and zero UI controls leaked into recorded MP4s.
- **4-Layer Presentation Pipeline:**
  1. **Layer 1 (Stage & Transitions):** Slides (`9:16` or `16:9`) with compulsory fit/fill framing and 10 lockable GLSL transitions.
  2. **Layer 2 (Live Annotations):** Pen & highlighter strokes strictly behind your camera—persistent transparent PNG overlays for images, session-scoped memory for videos/GIFs.
  3. **Layer 3 (Circular Front Camera):** `CameraX` circular feed with drag/pinch/lock, 6 one-tap snap presets (including Full-Screen Circle), and customizable solid/gradient/animated RGB borders.
  4. **Layer 4 (Ephemeral Compose HUD):** On-screen-only playback seekbar, mic/clip mutes, toolbars, countdowns, and recording indicators.
- **Zero-Echo Dual Audio:** Mixes `AudioRecord` (`AcousticEchoCanceler`) and an internal `Media3` `AudioProcessor` PCM tap in a lock-free mixer with true pause/resume PTS timestamp stitching.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Language** | Kotlin `2.2.21` |
| **UI & Theme** | Jetpack Compose, Material 3 (4-Color Light/Dark System), Navigation Compose |
| **Camera** | AndroidX `CameraX` (`SurfaceTexture` -> OpenGL ES 3.0) |
| **Media Playback** | AndroidX `Media3` (`ExoPlayer` + custom `AudioProcessor` PCM tap) |
| **GPU Rendering** | `OpenGL ES 3.0` + EGL dual-surface pipeline + custom GLSL shaders |
| **Recording & Muxing** | Hardware `MediaCodec` (H.264 / AAC), `MediaMuxer` |
| **Persistence** | `Kotlinx Serialization` JSON (`project.json`), Jetpack `DataStore` Preferences, `MediaStore` export |
| **DI & Build** | Manual `AppContainer` constructor DI, Gradle `8.13` Version Catalog, AGP `8.13.2` |

---

## Multi-Module Architecture

```text
CamStage/
├── app/                 # Application entry, manual AppContainer DI, MainActivity, NavHost
├── core/
│   ├── model/           # Pure Kotlin JVM domain models & JSON schemas (zero Android imports)
│   ├── theme/           # Material 3 4-color Light/Dark palette, typography, CamStageTheme
│   └── storage/         # DataStore preferences, Project Vault, MediaStore export
├── engine/
│   ├── renderer/        # OpenGL ES 3.0 dual-surface EGL, GLSL transitions, camera/border shaders
│   ├── audio/           # AudioRecord (AEC), Media3 AudioProcessor PCM tap, lock-free PCM mixer
│   └── recorder/        # Hardware MediaCodec (H.264/AAC), MediaMuxer, PTS pause-offset stitching
└── feature/
    ├── projects/        # Project vault home screen, create/rename/delete, share intake
    ├── editor/          # Slide sequence organizer & Slide Fit / Background Fill editor
    ├── stage/           # Live presentation stage, Layer 4 Compose HUD, gestures & navigation
    └── settings/        # Theme Sun/Moon toggle, recording quality, transitions, border presets
```

### 4-Layer Dual-Surface Pipeline

```text
[Layer 1: Slide + Fill + GLSL Transition] ─┐
[Layer 2: Live Annotation Texture       ] ─┼─► OpenGL ES 3.0 FBO ─┬─► Preview Surface (Screen)
[Layer 3: Circular Camera + Border      ] ─┘                      └─► MediaCodec InputSurface (MP4)

[Layer 4: Compose HUD (Controls / Seekbar / REC)] ──► Screen Overlay ONLY (Never Recorded)
```

---

## Local Build & Install

### Prerequisites
- JDK 17 (e.g., Eclipse Temurin 17)
- Android SDK (`platforms;android-35`, `build-tools;35.0.0`)
- Configure `local.properties` in the repository root:
  ```properties
  sdk.dir=C\:\\dev\\android-sdk
  ```

### Build & Run Unit Tests
```powershell
.\gradlew.bat assembleDebug testDebugUnitTest
```

### Install on Connected Device (`adb`)
```powershell
.\gradlew.bat installDebug
```

---

## License

Licensed under the **MIT License** (placeholder — add full `LICENSE` text before public release).
