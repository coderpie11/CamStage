<p align="center"><img src="docs/assets/camstage-logo.png" width="220" alt="CamStage lens"></p>
<h1 align="center">CamStage</h1>
<p align="center"><strong>Present, draw and record on Android phones, tablets and foldables.</strong><br>100% offline · Zero AI · Dual-surface OpenGL ES 3.0 recording</p>

<p align="center">
  Android 10–15 · Phones and tablets · Kotlin 2.2.21 · Jetpack Compose · 148 passing tests<br>
  <a href="https://github.com/coderpie11/CamStage/releases/latest">Latest release APK</a> · <a href="LICENSE">Apache 2.0 license</a>
</p>

<p align="center">
<a href="#why-i-built-camstage">Why I Built CamStage</a> · <a href="#features">Features</a> · <a href="#architecture">Architecture</a> · <a href="#privacy">Privacy</a> · <a href="#screenshots">Screenshots</a> · <a href="#build-from-source">Build From Source</a> · <a href="#contributing">Contributing</a>
</p>

## Why I Built CamStage

**I wanted to see the recording timer. I didn’t want my audience to see it.**

The idea was simple. Draw on a slide, talk through a clip and keep my face in one corner. That’s how I wanted to make explainers for YouTube and social media.

With OBS, I could put the lesson on one monitor and the controls on another. On a phone, I could spend hours cropping out toolbars, syncing separate recordings and cutting pauses.

So I built CamStage to do both jobs on **one Android screen**.

- **On my screen**, I can check the timer, switch slides and pause to think.
- **In the MP4**, viewers see the lesson, my drawings and me. The controls and breaks stay out. I can often upload it as is.

I work in AI/ML. I’m more comfortable with system design than Kotlin, so I started by mapping out which layers belonged in the MP4. I kept recording offline for speed and privacy. This problem didn’t need AI.

I built CamStage for myself and shared it on GitHub so others could use it for free.

## How CamStage compares

| What matters during a take | CamStage | Typical Android screen recorder | Desktop [OBS](https://obsproject.com/) / [Loom](https://www.loom.com/screen-recorder) |
| --- | --- | --- | --- |
| Presenter controls in the file | Always excluded | Visible if captured with the screen | Depends on the captured source and overlay setup |
| Android MediaProjection | Never used | Common in third-party apps | Desktop capture uses other APIs |
| Ink behind the camera | Fixed layer order | Depends on the app being captured | Depends on scene or tool setup |
| Echo control | Digital clip audio plus mic echo control | Device and app dependent | Audio routing and filters vary |
| Return to a draft across sessions | Continue and join compatible takes locally | Often separate files | Workflow varies by tool |
| One Android APK for phones and tablets | Yes | Varies by vendor | Desktop apps require a computer |
| Offline privacy | No Internet permission or account | Check individual permissions | OBS supports local recording. Loom emphasizes sharing |

## Screenshots

<table>
<tr>
<td width="33%"><img src="docs/assets/01_home_projects.png" width="100%" alt="Projects"><br>Project vault</td>
<td width="33%"><img src="docs/assets/07_slide_editor.png" width="100%" alt="Four solar power slides with drag handles, reorder arrows and fill badges"><br>Slide Sequence Editor</td>
<td width="33%"><img src="docs/assets/02_stage_live_drawing.png" width="100%" alt="Solar power slide with ink, a hexagonal camera and the active timer"><br>Live annotations</td>
</tr>
</table>

In the **Slide Sequence Editor**, tap **+ Add Media** to import slides. Drag a handle or use the up and down arrows to reorder them. **Edge Extend** fills extra space with edge colors, while **Full Match** means the slide already fits. Tap **▷ Stage** to present.

<table>
<tr>
<td width="25%"><img src="docs/assets/03_camera_polygons.png" width="100%" alt="Camera"><br>Camera framing</td>
<td width="25%"><img src="docs/assets/04_transition_preview.png" width="100%" alt="Transition preview"><br>Transition lab</td>
<td width="25%"><img src="docs/assets/05_studio_drawer.png" width="100%" alt="Studio menu"><br>Studio menu</td>
<td width="25%"><img src="docs/assets/06_recordings_tab.png" width="100%" alt="Recordings"><br>Finished takes</td>
</tr>
</table>

Captured on an Android 15 emulator with sample projects and a seeded recording session. [Gallery notes](docs/assets/README_SCREENSHOTS.md)

## Features

### 1. Project vault and sequence editor

Create a **9:16** short or **16:9** lesson. Import images, animated GIFs, WebP and video through the picker or Android share sheet. CamStage copies each item into private storage. Drag handles to reorder, then confirm each slide’s framing. Extend the edges, blur the background, choose a solid fill or zoom and pan. Check small text in the full-screen inspector.

### 2. GPU Stage and ten transitions

Try the actual shaders on three offline slides. Swipe or tap Prev and Next, then choose **Set Transition**. Animated transitions take 250 ms. Crisp Instant Cut is immediate. On Stage, tap left or right, or use Volume Up to go back and Volume Down to advance. Hold controls for hints.

### 3. Precision camera studio

Switch the camera off, mirror a front-facing presenter or use the rear camera for readable text. Preview both aspects. Choose a circle or 3–10 sides, adjust the border and try moving RGB. A four-sided box expands to 100% on either axis with eight preview handles. Corner and center snaps preserve size. Return from a full-screen presenter view to your saved dimensions.

### 4. Drawing and diagrams

Draw behind the camera with Pen, Highlighter, Arrow, shapes and multi-line text. Move one object or marquee-select a group. Erase complete strokes in one undoable gesture. Ink lasts for the session. **Download** saves a PNG of the current slide or moving frame with ink, without camera or controls.

### 5. Video deck and dual audio

Clips arrive paused on frame one and stop on the final frame. Scrub or jump ±5 seconds. Monitor the mic ring and mute mic and clip independently. A digital PCM tap keeps clip sound in the mix even when the speaker is muted for recording. Device echo cancellation and noise suppression depend on hardware. For the cleanest take, silence the speaker or use headphones.

### 6. Hardware MP4 and resumable drafts

Choose 720p or 1080p at 30 or 60 FPS. CamStage checks hardware H.264 support, adjusts bitrate and can step down to 30 FPS or 720p with a notice. A compatible hardware encoder is necessary to record. Presentation works independently.

A three-second countdown precedes capture. The bottom bar shows `HH:MM:SS.mmm` while recording. Pause to freeze the timer. Resume to continue from the accumulated time, excluding breaks and countdowns. The timer stays out of the MP4. After a lock or exit, choose **Continue**, **Save Old** or **Delete Old**. Compatible segments join without re-encoding. Stop to publish to `Movies/CamStage/`, then play or share from Recordings. Abrupt process loss can discard an open segment since the last checkpoint.

## Architecture

```mermaid
flowchart TD
    L1["1 · Slide, fill and GLSL transition"] --> L2["2 · Annotation texture"]
    L2 --> L3["3 · Optional CameraX texture and border"]
    L3 --> F["StageCompositeFbo"]
    F --> P["Preview EGLSurface"]
    P --> D["Preview-only eight-dot handles"]
    D --> V["Device display"]
    U["4 · Compose HUD and controls"] --> V
    F --> E["MediaCodec input EGLSurface"]
    E --> H["Hardware H.264"]
    H --> M["MediaMuxer"]
    A["AudioRecord mic + Media3 clip PCM"] --> X["PCM mixer"]
    X --> C["AAC-LC"]
    C --> M
    M --> S["Private MP4 segments"]
    S --> G["Movies/CamStage/*.mp4"]
```

The project aspect determines the composite. The window determines the preview size. Both surfaces read the same scene, while only the display receives controls. A separate export path uses Layers 1 and 2 for annotated PNGs.

<details>
<summary>Eleven Gradle modules and their internal dependencies</summary>

| Module | Role | Depends on |
| --- | --- | --- |
| `:core:model` | Pure Kotlin models, math, serialization | None |
| `:core:theme` | Material 3 and shared controls | model |
| `:core:storage` | Vault, DataStore, MediaStore, drafts | model |
| `:engine:renderer` | EGL, shaders, CameraX, Media3 | model |
| `:engine:audio` | Mic and digital PCM mix | model |
| `:engine:recorder` | Codec negotiation, timestamps and muxing | model, renderer, audio |
| `:feature:projects` | Home, recordings and intake | model, theme, storage |
| `:feature:editor` | Ordering and framing | model, theme, storage |
| `:feature:settings` | Drawer, controls and previews | model, theme, storage |
| `:feature:stage` | Presentation HUD and session | all core and engine modules |
| `:app` | AppContainer, navigation and intent routing | all ten other modules |

</details>

## Privacy

| Permission or API | Packaged behavior |
| --- | --- |
| `CAMERA` | Requested for the optional camera overlay |
| `RECORD_AUDIO` | Requested for microphone input |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Absent |
| `READ_MEDIA_*`, legacy storage permissions | Absent. Picker grants, private copies and app-owned MediaStore exports |
| MediaProjection | Unused. No screen recording prompt |

The APK also declares an app-private receiver permission. There are no analytics, AI services, cloud accounts or in-app network clients. Sharing opens another app of your choice.

```powershell
& "$env:ANDROID_HOME\build-tools\35.0.0\aapt2.exe" dump permissions app\build\outputs\apk\debug\app-debug.apk
```

## Download

Look for the universal APK in [GitHub Releases](https://github.com/coderpie11/CamStage/releases/latest). If no APK is published yet, build locally. One APK includes arm64-v8a, armeabi-v7a, x86_64 and x86. OpenGL ES 3.0 is required. Cameras, autofocus and a microphone are optional. Accessory support depends on the device’s Android drivers.

## Build from source

Use JDK 17, Android SDK Platform 35, Build Tools 35.0.0 and Platform Tools. Set `JAVA_HOME` and `ANDROID_HOME`, and put Platform Tools on PATH. The Gradle 8.13 wrapper uses AGP 8.13.2, Kotlin 2.2.21 and Compose BOM 2025.05.00. Minimum API 29, target and compile API 35. First builds need cached dependencies or a connection to fetch build tools.

```powershell
git clone https://github.com/coderpie11/CamStage.git
cd CamStage
.\gradlew.bat assembleDebug testDebugUnitTest --no-daemon --console=plain
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

The verification suite contains **148 JUnit 4 tests** across model, storage, audio and recorder modules. See [PROGRESS.md](PROGRESS.md) for device coverage and outstanding checks.

## Roadmap

- Verify camera orientation, live resizing and recorded output on physical tablets and foldables.
- Exercise hardware fallback, sustained capture, thermals and A/V sync across chipset families.
- Publish the signed universal update.

## Contributing

Read [CONTRIBUTING.md](CONTRIBUTING.md) and [AGENTS.md](AGENTS.md). Include the device, Android version and reproduction steps in [issues](https://github.com/coderpie11/CamStage/issues/new/choose). If CamStage helps you teach, [star the repository](https://github.com/coderpie11/CamStage).

## License

Copyright 2026 Kishlay Choudhary. Distributed under the [Apache License 2.0](LICENSE).
