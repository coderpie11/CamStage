# AGENTS.md — CamStage Engineering Constitution

This document is the binding engineering constitution for all AI coding agents (Antigravity, Codex, and human contributors) working in the **CamStage** repository. Every rule below is mandatory and must not be bypassed.

---

## 1. Offline-First & Privacy Guarantees
- **100% offline & local:** Zero network permissions (`android.permission.INTERNET` MUST NEVER be added to any manifest), zero AI/ML cloud SDKs, zero analytics/crash-reporting SDKs, zero cloud login, and zero paid or proprietary dependencies.
- **No external telemetry:** Do not add Firebase, Sentry, Crashlytics, AdMob, or any HTTP client libraries.

## 2. Recording & Rendering Architecture
- **Zero `MediaProjection` & zero `FLAG_SECURE`:** Screen capture APIs (`MediaProjection`) are strictly forbidden. All video recording MUST use **OpenGL ES 3.0** dual-surface EGL rendering directly into a hardware `MediaCodec` (`InputSurface`).
- **Strict 4-Layer Separation:**
  - `engine:*` modules (`:engine:renderer`, `:engine:audio`, `:engine:recorder`) MUST NEVER import `androidx.compose.*` or Android View widgets (`android.view.View`, `TextView`, etc., except surface/codec primitives such as `Surface`, `SurfaceTexture`, `GLSurfaceView`/`TextureView` boundaries exposed via clean interfaces).
  - **OpenGL FBO & `MediaCodec` render ONLY Layers 1–3:**
    - **Layer 1:** Slide media (image / GIF / video texture) + configured Background Fill + GPU GLSL Transitions.
    - **Layer 2:** Live Annotation Texture (pen / highlighter strokes).
    - **Layer 3:** Circular Front Camera (`CameraX` `SurfaceTexture`) + customizable Border Shader.
  - **Layer 4 lives strictly in `:feature:stage` Compose overlays:** Controls, toolbars, video seekbar, mute/lock icons, timers, and slide indicators MUST NEVER enter the OpenGL FBO or `MediaCodec` encoder input surface.

## 3. Non-Destructive Media Vault
- Every imported media item (via in-app picker or external Gallery Share Sheet `ACTION_SEND` / `ACTION_SEND_MULTIPLE`) MUST be copied into app-private storage:
  `filesDir/Projects/<projectId>/media/`
- NEVER move, rename, or delete original files in external user storage (`MediaStore` / `Documents` / `DCIM`).
- Project metadata (`project.json`), saved image slide overlay PNGs (`overlays/`), and output recordings (`recordings/`) reside strictly inside `filesDir/Projects/<projectId>/` until explicitly exported to `MediaStore` by user action.

## 4. Dependency Injection & Build Rules
- **Manual constructor DI only:** Wire dependencies manually via `AppContainer` in `:app`.
- **Forbidden DI/annotation frameworks:** Do NOT add Hilt, Dagger, Koin, KSP, or `kapt`.
- **Centralized version catalog:** Declare ALL plugin and library dependency versions exclusively in `gradle/libs.versions.toml`. Do not hardcode versions in module `build.gradle.kts` files.
- **SDK & Toolchain compatibility:** Target `minSdk = 29`, `compileSdk = 35`, `targetSdk = 35`, `buildToolsVersion = "35.0.0"`, `JavaVersion.VERSION_17`, ABIs `arm64-v8a` and `armeabi-v7a`. Never pull dependencies that require `compileSdk = 36` or higher.

## 5. Module Boundaries
Enforce exact dependencies across the 11 modules:
- `:core:model` — Pure Kotlin JVM (`org.jetbrains.kotlin.jvm`). **Zero Android imports (`android.*`, `androidx.*`).** Contains domain models, enums, and serialization schemas.
- `:core:theme` — Material 3 4-color theme, typography, and theme composable. Depends only on Compose/Material 3 (and `:core:model` if needed).
- `:core:storage` — Local vault, `DataStore` preferences, `project.json` persistence, and `MediaStore` export helpers. Depends on `:core:model`.
- `:engine:renderer` — OpenGL ES 3.0 dual-surface EGL pipeline, GLSL shaders (transitions, background fill, annotation compositing, circular camera + border). Zero Compose dependencies. Depends on `:core:model`.
- `:engine:audio` — `AudioRecord` (`AcousticEchoCanceler`), `Media3` custom `AudioProcessor` internal PCM tap, and lock-free PCM mixer. Zero Compose dependencies. Depends on `:core:model`.
- `:engine:recorder` — Hardware `MediaCodec` (H.264 + AAC) + `MediaMuxer` + PTS pause-offset stitching + recording state machine. Zero Compose dependencies. Depends on `:core:model`, `:engine:renderer`, `:engine:audio`.
- `:feature:projects` — Projects home vault, create/rename/delete, share-sheet intake UI. Depends on `:core:model`, `:core:theme`, `:core:storage`.
- `:feature:editor` — Slide sequence organizer, media importer, compulsory Slide Fit & Background Fill editor. Depends on `:core:model`, `:core:theme`, `:core:storage`.
- `:feature:stage` — Live presentation stage, Layer 4 Compose HUD, dual navigation (edge tap + volume keys), Layer 2 drawing controller, Layer 3 camera gesture & preset controller, and recording session controller. Depends on `:core:model`, `:core:theme`, `:core:storage`, `:engine:renderer`, `:engine:audio`, `:engine:recorder`.
- `:feature:settings` — Settings screen (Light/Dark Sun/Moon toggle, recording quality, default transition, navigation toggles, camera border customization). Depends on `:core:model`, `:core:theme`, `:core:storage`.
- `:app` — Application class, `AppContainer` manual DI, `MainActivity`, top-level navigation graph, and share-intent routing. Coordinates `:core:*`, `:engine:*`, and `:feature:*`.

Feature modules (`:feature:*`) MUST NOT depend directly on sibling `:feature:*` modules. Navigation happens via `:app`.

## 6. Testing & Verification Gate
- Pure logic MUST be covered by JUnit unit tests:
  - Slide array reordering & sequence normalization
  - Recording PTS pause-offset math
  - PCM audio mixing, gain scaling, and 16-bit clamping
  - JSON serialization & round-trip integrity (`:core:model` / `:core:storage`)
- Before marking ANY phase complete, the full local verification gate MUST pass with zero failures:
  ```powershell
  .\gradlew.bat assembleDebug testDebugUnitTest
  ```

## 7. Phase Handoff Protocol
- Update `PROGRESS.md` after every phase with completed deliverables, verification results, and handoff notes.
- **Mandatory Cumulative Progress & Gap Audit:** At the end of EVERY phase report (and inside `PROGRESS.md`), you MUST output a **"Cumulative Progress & Gap Audit"** covering ALL phases from Phase 1 through the current phase:
  1. Completed deliverables per phase (brief checklist).
  2. Any skipped, partial, deferred, or stubbed items from the current OR any earlier phase (explicitly write `None` only if 100% of prior phase requirements are implemented and verified).
  3. Exact total JUnit test count and build status.
- Do NOT commit (`git commit`) or push (`git push`) changes automatically; wait for explicit user confirmation before committing.
