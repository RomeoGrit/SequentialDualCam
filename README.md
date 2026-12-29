# SequentialDualCam

Dual-camera Android app that records front and back cameras sequentially — no simultaneous dual-camera hardware required. Record the scene, then record your reaction, and merge both into one composited video with a choice of 32 layout templates.

## Features

- **Sequential recording** — film the scene, then yourself with a live PiP preview
- **32 layout templates** — circle, rounded rectangle, square, star windows (corner/centre), horizontal and vertical splits
- **Static 9:16 preview** — see exactly how the merged result will look before committing
- **GL compositor** — hardware-accelerated merging with rounded rects, circles and stars
- **Audio mixing** — scene sound + commentary with adjustable gain
- **Fullscreen player** — play/pause with full controls
- **Edit mode** — change layout or re-film scene/face after viewing the result
- **Material 3** — dynamic theming with Material You colors

## Workflow

1. Choose what to film first (scene or face)
2. Record the first take (any duration)
3. Record the second take (matching duration) with PiP preview
4. Pick a layout template and merge
5. Watch the result — edit layout, re-film, save, or share

## Tech Stack

- Kotlin + Jetpack Compose
- CameraX for video capture
- OpenGL ES for compositing
- MediaCodec/MediaMuxer for encoding
- `VideoView` for playback

## Building

```bash
./gradlew assembleDebug
```

## Requirements

- Android 10+ (API 29, `minSdk 29`)
- Permissions: `CAMERA`, `RECORD_AUDIO`, `INTERNET`, `ACCESS_NETWORK_STATE`
