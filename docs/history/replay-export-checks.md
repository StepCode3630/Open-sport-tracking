# Replay export device evidence

See the [export procedure](../replay-video.md#reproduce-the-check) to reproduce a short check. These measurements describe the builds and devices listed below.

## Presentation verification on 2026-12-13

A temporary app on a Galaxy S26+ ran synthetic workouts on the Exynos encoder. FFprobe decoded each file and FFmpeg samples showed a populated map from frame zero. No personal workouts or photos were used. The test packages were removed.

| Presentation | H.264 output | Decoded frames | Render and encode | File size |
| --- | --- | ---: | ---: | ---: |
| Performance, dark, 200 m mask, 1.18 km visible | 960 × 540, 24 fps, 15 s | 360 | 27.357 s | 3,610,099 B |
| Minimal, overhead, 1.58 km | 1080 × 1080, 30 fps, 15 s | 450 | 29.067 s | 18,737,399 B |
| Cinematic, logo, photo and note, 3.48 km | 720 × 1280, 30 fps, 18 s | 540 | 37.908 s | 10,840,944 B |

The portrait route scales both coordinate offsets of the [synthetic fixture](../replay-video.md#recreate-the-synthetic-route) by 2.2. Memories belong to points at indices 95 and 210. Decoded pixel samples showed the photo on frames 142–231 and the note on 311–400 inclusive, 90 frames each. The previous portrait run took 63.055 s before still reuse and the first-frame correction. Each configuration ran once per version. Network, tile reuse and device temperature were uncontrolled. Timings exclude initial WebView creation, preview, picker and copy.

Earlier Équilibré tests of the adaptive exporter on the same phone decoded 450 frames for 1.58 km (40.642 s), 900 for 10 km of untimed GPX (133.279 s) and 1,800 for 40 km with a pause and gap (516.599 s on retry). The first 40 km attempt stopped without output for an undetermined reason. The user cancelled the 100 km job and the queue before 160 km. Those distances have no completed hardware result.

## Earlier adaptive export device check

On 2026-12-12 a separate debug app on a Samsung Galaxy S26+ exported the 1.58 km synthetic ride in each mode. All three clips decoded as a single 15.000-second H.264 stream. The distance readouts at the start, midpoint and finish were 0.00, 0.74 and 1.58 km. A pixel check found the marker at the expected position in all 1,260 frames.

| Mode | Dimensions | Frames | Render and encode time | File size |
| --- | --- | ---: | ---: | ---: |
| Rapide | 540 × 960 | 360 | 29.078 s | 3.75 MB |
| Équilibré | 720 × 1280 | 450 | 39.876 s | 9.37 MB |
| Qualité | 1080 × 1920 | 450 | 52.718 s | 18.74 MB |

The harness ran the modes once each, in order, on the same map. It selected modes programmatically and wrote to private cache. These timings exclude the Android picker and destination copy. Tile reuse and network conditions may affect comparisons.

## Prototype test record

- The original emulator build used local Gradle 9.6.0, Android Gradle Plugin 9.5.3 and KSP 2.3.6. Debug build, JavaScript syntax and 27 unit tests passed. Lint reported zero errors and 14 warnings.
- A separate clean archive of `6bbc562` built offline with the committed Gradle 9.4.1, Android Gradle Plugin 9.2.1 and KSP 2.3.5. All 27 tests passed and Lint reported zero errors and five warnings. The local tool upgrades are unnecessary for this build. The device test below was not repeated on the archive.
- A temporary Pixel 10 Pro XL emulator used a synthetic cycling workout near Lausanne (301 points, ten minutes, 1.58 km computed from the trace). The first export showed the marker drifting out of view near the finish. Sampling center elevation explicitly and correcting it after tile loading fixed the framing.
- The corrected export saved through Android Downloads. FFprobe decoded 150 H.264 frames at 720 × 1280, 30 fps, 5.000 seconds, with no audio stream. The MP4 occupied 3,031,780 bytes. A pixel check found the dark marker at (360, 740) in every frame. Visual checks showed 0.00, 0.74 and 1.58 km at frames 0, 74 and 149.
- Rendering took roughly two minutes on the software-rendered emulator. This is not a phone benchmark. Cancelling a subsequent render removed the temporary file, left Downloads unchanged and allowed interactive playback to resume.
- The emulator checks predate the phone comparison below.

## Phone comparison

On 2026-12-12, a Samsung Galaxy S26+ running Android 17 and WebView 159.0.8154.58 exported the same synthetic recorded ride described above once per build. A temporary debug app with a separate package started each run five seconds after map initialization, with fresh app storage. Both builds used the Exynos hardware H.264 encoder and the local Gradle 9.6.0 setup. The baseline used the original polling implementation with timing probes. The optimized build used the message channel, overlapping rendering and encoding, and batched luma writes.

| Measurement in milliseconds | Baseline | Optimized |
| --- | ---: | ---: |
| Export start through MP4 finalization | 27,555 | 13,781 |
| Frame capture including WebView communication | 19,372 | 13,523 |
| Map rendering and tile waits within capture | 7,982 | 7,060 |
| Composition and JPEG within capture | 2,995 | 2,615 |
| JPEG decoding and pixel extraction | 1,534 | 1,363 |
| RGB to YUV conversion | 6,006 | 2,115 |
| Codec queue, draining and muxer writes | 452 | 285 |

Both files decoded to 150 H.264 frames at 720 × 1280, 30 fps and 5.000 seconds. Frames 0, 74 and 149 showed 0.00, 0.74 and 1.58 km. The optimized clip kept the marker at (360, 740) throughout. Whole-video SSIM was 0.99286. The comparison excludes the picker and destination copy. Network conditions were uncontrolled. The earlier user report of about 45 seconds was a separate trial.

Read the latest successful export with `adb -s SERIAL logcat -d -s ReplayVideo:I`. Times are in milliseconds. `totalMs` ends at muxer stop. `captureMs` covers request to JPEG delivery and includes `mapAndJpegMs` (map time, then composition and JPEG time). `waitMs` measures worker time waiting for the next JPEG and requesting the following frame. Capture overlaps `decodeMs`, `convertMs` and `codecMs`, so the columns do not add up to the total. No coordinates or image data are logged.
