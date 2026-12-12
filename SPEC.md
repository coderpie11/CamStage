# SPEC.md — CamStage Locked Product Specification

## 1. Vision & Platform Target
**CamStage** is a 100% offline, open-source native Android presentation and picture-in-picture recording studio built for creators, educators, and technical presenters.
- **Minimum SDK:** Android 10 (API 29)
- **Compile & Target SDK:** Android 15 (API 35), Build Tools `35.0.0`
- **Supported ABIs:** `arm64-v8a`, `armeabi-v7a`
- **Privacy & Footprint:** Zero `INTERNET` permission, zero cloud accounts, zero AI SDKs, zero analytics, zero `MediaProjection`, zero `FLAG_SECURE`.

---

## 2. Project Vault & Non-Destructive Media Intake
### 2.1 Local Storage Layout
Each project lives in an isolated directory under app-private files:
```text
filesDir/Projects/<projectId>/
├── project.json       # Metadata, aspect ratio, ordered slides, per-slide fill config
├── media/             # Non-destructive local copies of imported images, GIFs, videos
├── overlays/          # Non-destructive transparent PNG annotation layers for image slides
└── recordings/        # Recorded MP4 sessions before/after Gallery export
```

### 2.2 Project Management
- Create, Rename, and Delete projects.
- **Mandatory Aspect Ratio at creation:**
  - `9:16` Vertical (e.g., Reels/Shorts/TikTok)
  - `16:9` Horizontal (e.g., YouTube/Desktop)

### 2.3 Dual Non-Destructive Import
1. **In-app picker:** Multi-select images, animated GIFs, and videos via Android system photo/document picker.
2. **External Gallery Share Sheet:** Handle `ACTION_SEND` and `ACTION_SEND_MULTIPLE` intents to import shared media directly into a new or existing project.
- All imported files are copied byte-for-byte into `filesDir/Projects/<projectId>/media/`; original gallery files are never modified or deleted.

### 2.4 Slide Sequence Organizer
- `0, 1, 2, ...` drag-and-drop sequence organizer with immediate index normalization and persistence.

---

## 3. Compulsory Slide Fit & Background Fill Editor
Whenever an imported slide's intrinsic aspect ratio does not match the project's aspect ratio (`9:16` or `16:9`), the user must configure its framing before presentation (an unconfigured badge is displayed on the slide card until saved).
Supported fill modes (saved per slide in `project.json`):
1. **Auto Edge-Color Extend:** Samples edge pixels of the slide to extend/gradient-fill the letterbox/pillarbox margins.
2. **Blurred Background:** Renders a scaled, Gaussian-blurred copy of the slide behind the centered foreground slide.
3. **Solid Color:** User-selected matte background color.
4. **Pinch-to-Zoom / Pan Fill:** Interactive crop/zoom/pan transform persisted per slide (`scale`, `offsetX`, `offsetY`).

---

## 4. 4-Layer Dual-Surface GPU Stage Architecture
CamStage renders via **OpenGL ES 3.0** into two EGL surfaces simultaneously during recording:
1. **Preview Surface:** On-screen stage preview.
2. **Encoder `InputSurface`:** Hardware `MediaCodec` video encoder surface.

### Layer 1 — GPU Stage & 10 GLSL Transitions
- Renders the active slide (Image, GIF, or `Media3` video `SurfaceTexture`) with its saved Fill Mode.
- **10 Lockable High-Impact GLSL Transitions** (user can lock a preferred transition globally or per-project):
  1. Crisp Instant Cut
  2. Dynamic Zoom Punch
  3. Motion-Blur Whip Pan
  4. 3D Depth Card Push
  5. Radial Iris Reveal
  6. Morph Blur Dissolve
  7. Parallax Glide
  8. Zoom-Out Drop
  9. Subtle 3D Cube Turn
  10. Minimalist Split Curtain
- **Dual Slide Navigation (independently toggleable in Settings):**
  - Invisible left/right edge tap zones on the stage.
  - Hardware `Volume Up` / `Volume Down` keys (intercepted while Stage is active).

### Layer 2 — Live Annotation Engine (Strictly Behind Layer 3)
- Auto-hiding floating drawing toolbar in Layer 4: **Pen**, **Highlighter**, **3–4 preset colors**, **Undo**, **Redo**, **Clear**.
- **Strict slide isolation:** Strokes belong strictly to the active slide index.
- **Image slides:** Support explicit **Save** to non-destructive transparent overlay PNG (`overlays/<slideId>.png`) and **Export Merged Slide to Gallery** (`MediaStore`).
- **Video / GIF slides:** Support drawing both while paused and while playing; strokes are stored in **session-only memory**, preserved across slide jumps during an active recording session, and permanently cleared when recording stops.

### Layer 3 — Circular Front Camera (`CameraX`)
- Always-circular front-facing `CameraX` feed (no mirror toggle).
- **Interactive Controls:** Free drag, pinch-to-resize, and **Camera Lock** toggle (prevents accidental drag/resize during presentation).
- **1-Tap Smooth Snap Presets:**
  - Top-Right
  - Top-Left
  - Bottom-Right
  - Bottom-Left
  - Half-Screen Circle
  - Full-Screen Circle (always circular; renders a Gaussian-blurred version of the current slide behind the circle, with 3–4 fallback solid background colors if no slide or user prefers solid).
- **Customizable Camera Border:**
  - Adjustable border thickness.
  - Solid color, 2/3-color custom gradient, or animated moving RGB light border with adjustable speed.

### Layer 4 — Ephemeral Compose HUD (Never Recorded)
- All UI controls (Play/Pause, `±5s` video seekbar, independent **Mic Mute** and **Clip Mute** toggles, annotation toolbar, Camera Lock, countdown overlay, REC timer, Stop/Pause buttons) live strictly in Compose above the OpenGL `SurfaceView`/`TextureView` and **never** enter the OpenGL FBO or `MediaCodec` encoder.

---

## 5. Hidden Video Controls & Zero-Echo Dual Audio
- **Video Slide Playback Rules:**
  - Video slides always arrive **paused** on frame 0 (no auto-play).
  - Video slides stop cleanly on their **last frame** (no auto-advance to next slide).
  - Layer 4 provides hidden/tap-revealed Play/Pause and `±5s` seekbar controls.
- **Dual Audio Pipeline:**
  - **Microphone:** `AudioRecord` configured with hardware/platform `AcousticEchoCanceler` (AEC).
  - **Internal Clip Audio:** Custom `Media3` `AudioProcessor` tapping decoded clip PCM buffers without relying on `AudioPlaybackCapture` or `MediaProjection`.
  - **Lock-Free PCM Mixer:** Mixes mic PCM and clip PCM in real time with independent **Mic Mute** and **Clip Mute** gains and safe 16-bit saturation clamping.
  - **Optional Speaker Mute:** "Mute Speaker Output during Recording" toggle in Settings to eliminate acoustic feedback entirely when using headphones or silent monitoring.

---

## 6. Inbuilt Hardware GPU Recorder
- **Video:** Hardware `MediaCodec` H.264 (`video/avc`) fed directly by EGL `InputSurface`.
  - Resolutions: `720p` (`1280×720` / `720×1280`) and `1080p` (`1920×1080` / `1080×1920`).
  - Frame rates: `30 fps` and `60 fps`.
- **Audio:** Hardware `MediaCodec` AAC (`audio/mp4a-latm`) fed by mixed PCM stream.
- **Container:** `MediaMuxer` outputting a single `.mp4` file in `recordings/`.
- **Session Mechanics:**
  - Mid-recording orientation lock matching the project's aspect ratio (`9:16` or `16:9`).
  - 3-second visual countdown on **Start** and **Resume**.
  - **True Pause / Resume:** Accumulates pause durations and offsets video & audio presentation timestamps (`PTS`) seamlessly so the final output is one continuous, perfectly synced `.mp4`.
  - 1-tap **Export MP4 to Gallery** via `MediaStore`.

---

## 7. Material 3 Visual Design System (4-Color Minimalism)
Strict 4-color semantic palette for Light and Dark modes with a prominent **Sun / Moon** toggle in Settings:
- **Background / Surface:** Off-White `#F8FAFC` (Light) / Pure Charcoal `#111318` (Dark)
- **Primary Text / On-Surface:** High-Contrast Slate `#0F172A` (Light) / Crisp White `#F8FAFC` (Dark)
- **Brand Accent:** Indigo `#4F46E5` (Light) / Soft Indigo `#818CF8` (Dark)
- **Recording Active Indicator:** Signal Red `#EF4444`
