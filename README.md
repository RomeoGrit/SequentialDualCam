# SequentialDualCam

Native Android app that records the front and back cameras **sequentially** — no simultaneous dual-camera hardware required. Film the scene, then film your reaction (or pick an existing clip from the gallery), and merge both into one 9:16 portrait video with a layout template, audio source selection, and optional background music.

## Features

- **Sequential recording** — scene first or face first, with a 2→1 countdown before the second take so playback and recording start in sync; the second take stops automatically at the first take's duration
- **Live PiP preview** — while filming the second take, the first clip plays back full-screen with the live camera in a corner
- **Gallery import** — use an existing video from the gallery as the first take, then film the second one the same way
- **32 layout templates in 6 categories** — circle, rounded rectangle, square, star and horizontal/vertical splits; shape windows at corners or centre, splits from 20/80 to 80/20
- **Static 9:16 preview** — first frames of both clips composited exactly as the result will look, reacting live to template and priority (scene/face focus) changes
- **Audio source** — Scene, Face (default) or Both
- **Background music** — instrumental tracks from the FreeToUse API (no key required, Archive.org fallback); search, listen to previews, pick the fragment start point, and choose a level (Pilna / Subtili / Pritildyta). During merging the music is automatically ducked under speech and rises back in pauses
- **OpenGL ES compositor** — GPU merging with circle/star clipping and rounded corners, encoded to H.264/AAC (720×1280, 30 fps)
- **Edit mode** — after merging, change the layout/audio or re-film the scene or face and re-merge
- **Fullscreen player** — play/pause the result
- **Save & share** — save to `Movies/SequentialDualCam` in the gallery, or share via the system share sheet
- **Full reset** — "Iš naujo" clears clips, template, audio source and music back to defaults

## Workflow

1. Choose what comes first — scene or face — or open a video from the gallery
2. Record the first take (any duration)
3. Press record again: after the 2→1 countdown the first clip plays back while you film the matching second take with PiP preview
4. Pick a layout template (and focus), audio source and optional background music
5. Merge into one video
6. Watch the result — save to gallery, share, edit, or start over

## Tech Stack

- Kotlin + Jetpack Compose (Material 3)
- CameraX for capture
- OpenGL ES for compositing
- MediaCodec / MediaMuxer for encoding; PCM audio mixing with voice ducking
- `VideoView` for playback
- FreeToUse / Archive.org APIs for background music (no API key)

## Building

Requires JDK 17.

```bash
./gradlew assembleDebug
# Windows:
.\gradlew.bat assembleDebug
```

The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk`.

## Requirements

- Android 10+ (API 29, `minSdk 29`; `targetSdk 34`)
- Permissions: `CAMERA`, `RECORD_AUDIO`, `INTERNET`, `ACCESS_NETWORK_STATE`
- Portrait orientation
