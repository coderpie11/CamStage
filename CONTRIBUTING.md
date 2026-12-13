# Contributing to CamStage

Start with [the build guide](README.md#build-from-source), [engineering rules](AGENTS.md) and [progress log](PROGRESS.md). Open an issue for changes to saved project formats or camera and recording behavior.

## Local checks

Use JDK 17, Android SDK Platform 35, Build Tools 35.0.0 and the checked-in Gradle 8.13 wrapper. Set JAVA_HOME and ANDROID_HOME. On Windows run

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest --no-daemon --console=plain
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

Add JUnit 4 regression tests for pure logic. Require a successful build with no failed tests. Report the test count and list the actual devices, API levels, orientations and window sizes checked. For recording changes, play back the MP4 and check sync, pause/resume, drafts and absence of controls. For UI work, check both themes, compact and large widths, and live resizing.

## Boundaries

- Keep all processing local. No Internet or storage permissions, analytics, cloud APIs, paid SDKs or network clients. Inspect the APK with the command in [Privacy](README.md#privacy).
- Copy imports into the private vault. Preserve originals. Export only through explicit user actions.
- Layer 1 holds media and transitions, Layer 2 holds drawings and Layer 3 holds the camera. Only these enter the shared framebuffer. Draw handles on the preview after the split and keep Layer 4 in Compose. No screen capture APIs or secure-window flags.
- Keep engines free of Compose and UI widgets. Keep the model pure Kotlin. Wire constructors in AppContainer. Route features through the app. Use the version catalog and retain API 29–35 compatibility.
- Keep one universal APK. Check hardware AVC capability before capture and preserve draft compatibility.

Keep pull requests focused. Include reproduction steps, verification results and any remaining limitations. Use sanitized sample media and avoid sharing private projects or unredacted device logs.
