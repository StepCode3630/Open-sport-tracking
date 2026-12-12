# Adaptive replay export

The foreground Android exporter generates an MP4 locally using the existing 3D player. It covers the full workout, independently of the player's current position and speed. See the [user flow](../README.md#export-a-replay-video) and [future requirements](product-context.md#video-and-memories-beyond-the-prototype).

## Resume here

Commit `6bbc562` introduced the prototype. The [first phone comparison](#phone-comparison) covers one short synthetic ride. Repeat on longer routes and other devices. The historical five-second results below refer to the earlier prototype. Record device, Android and WebView versions, network, time from export tap to picker, peak memory, battery and thermal observations. Compare first and repeated runs. Also try a long ride, a recording with pauses and an untimed GPX. Distinguish failures during map loading, encoding and saving. No phone performance target has been agreed.

- [ReplayActivity](../app/src/main/java/org/ssmap/ReplayActivity.kt) owns the job and picker. Its `onStop` cancels rendering. Background export would also need a rendering strategy independent of the visible WebView.
- [ReplayVideo](../app/src/main/java/org/ssmap/ReplayVideo.kt) controls frame timing and encoding. [WorkoutReplay](../app/src/main/java/org/ssmap/WorkoutReplay.kt) supplies positions. Keep the export clock independent of the real-time player.
- [Replay JavaScript](../app/src/main/assets/replay/replay.js) owns `renderVideoFrame` and `finishVideo`. Preserve camera restoration and terrain correction. When changing resolution, review the [viewport CSS](../app/src/main/assets/replay/replay.css), canvas dimensions, overlays and codec together.
- [Timing tests](../app/src/test/java/org/ssmap/ReplayVideoTest.kt) cover the clock. Device checks below cover the WebView, codec and picker.

## How it works

1. `ReplayOptions.kt` displays the automatic duration and three [quality modes](../README.md#export-a-replay-video). The selection starts at Équilibré and applies within the current player session. `ReplayActivity.kt` pauses playback, keeps the screen awake, and displays frame progress and cancellation. Stopping the activity cancels rendering. The player returns to its previous position, paused.
2. `ReplayVideo.kt` uses the replay’s cumulative distance, excluding jumps between sections. Duration is `round(30 × √(distanceMeters / 10,000))` clamped to 15–120 seconds. For `N = seconds × fps`, frame i samples `WorkoutReplay.at` at `round(durationMillis × i / (N − 1))` including both endpoints. Timestamps are `floor(i × 1,000,000 / fps)` microseconds. Loading delays never advance the video clock. Untimed GPX tracks inherit the existing distance-based timeline. Camera lookahead stays within each recorded section.
3. `replay.js` and `replay.css` temporarily size the existing MapLibre viewport to 360 × 640 CSS pixels at pixel ratio 1.5, 2 or 3. Camera smoothing and lookahead account for the frame rate. The camera samples terrain height again after tile loading. Each render composites WebGL and the progressive trace at the selected resolution with proportionally scaled distance and attribution. Only these layers enter the video. The player controls and phone screen are never captured.
4. Each export opens a dedicated WebMessagePort. The WebView sends each JPEG as soon as it is ready. Android requests the next frame before decoding the current one, allowing at most one JPEG to wait in the channel. Closing the port isolates cancelled exports. The worker converts RGB to limited-range BT.601 YUV 4:2:0 with cached plane strides, batches contiguous luma writes by row, and feeds [MediaCodec](https://developer.android.com/reference/android/media/MediaCodec) at the selected bitrate. [MediaMuxer](https://developer.android.com/reference/android/media/MediaMuxer) writes one AVC track to a private cache file. The worker checks for exactly N output samples before opening Android's document picker.
5. The app copies the finished file to the selected URI. Completion, cancellation and handled failures remove the temporary file. A new export removes leftover flyover files older than 24 hours. A failed destination write may leave an incomplete document at the selected location.

## Boundaries

- Only rendering and encoding are local. The usual map and terrain providers receive tile requests. A trace-only offline replay cannot produce this 3D clip. Map errors or a 15-second wait for a frame abort rendering. Encoder queue waits are limited to five seconds.
- The entire route is visible, including home locations. Choose a local destination to avoid sending the result to a cloud storage provider. No new permission, dependency, server, or database migration is involved.
- The prototype uses a fixed follow camera and retains the player's route color. It has no audio, editor, optional masking, memories, sharing shortcut, or background service. Changing orientation can stop the activity.
- JPEG transfer, CPU color conversion and tile loading cost time. Measure memory, temperature and energy on physical devices during long exports, especially at 1080p.

## Reproduce the check

Run from the repository root.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
node --check app/src/main/assets/replay/replay.js
```

`ReplayVideoTest.kt` checks duration limits, frame count, endpoint inclusion, monotonic route sampling, timestamp spacing and camera sampling around a pause. Use the [synthetic route](#recreate-the-synthetic-route) and the default Équilibré mode for these checks. Follow the README export steps and save to Downloads. With FFmpeg tools installed, replace SERIAL with the test device ID.

```sh
adb -s SERIAL pull /sdcard/Download/survol.mp4 /tmp/survol.mp4
ffprobe -v error -count_frames -show_entries stream=codec_type,codec_name,width,height,avg_frame_rate,duration,nb_read_frames /tmp/survol.mp4
ffmpeg -v error -i /tmp/survol.mp4 -vf 'select=eq(n\,0)+eq(n\,224)+eq(n\,449),scale=360:640,tile=3x1' -frames:v 1 /tmp/survol-check.png
```

Use the actual filename if Android added a suffix. Expect one H.264 video stream, 720 × 1280, 30 fps, 450 decoded frames, 15 seconds. Repeat in Rapide (540 × 960, 24 fps, 360 frames, sample 0/179/359) and Qualité (1080 × 1920, 30 fps, 450 frames). Inspect the start, midpoint and finish for terrain, a visible moving marker, advancing gold line, distance and credits. Repeat with cancellation during rendering. Check that the picker stays closed, playback still works and the cache file disappears.

### Recreate the synthetic route

This Python 3 snippet reproduces the geometry and timestamps of the original emulator fixture as GPX. Import through **Profil → Importer un GPX** and choose **Vélo** on a test device. The original test used a recorded-workout fixture. GPX import exercises a different loading path and computes its own speeds. No temporary files from the original session are required.

```sh
python3 - <<'PY'
from datetime import datetime, timezone
from math import sin
from tempfile import NamedTemporaryFile
from xml.etree.ElementTree import Element, SubElement, ElementTree

root = Element("gpx", xmlns="http://www.topografix.com/GPX/1/1", version="1.1", creator="replay-test")
segment = SubElement(SubElement(root, "trk"), "trkseg")
for i in range(301):
    point = SubElement(segment, "trkpt", lat=str(46.52 + 0.00003*i),
                       lon=str(6.62 + 0.00005*i + 0.0008*sin(i/40)))
    SubElement(point, "ele").text = str(400 + i/5)
    SubElement(point, "time").text = datetime.fromtimestamp(1700000000 + 2*i, timezone.utc).isoformat()
with NamedTemporaryFile(suffix=".gpx", delete=False) as output:
    ElementTree(root).write(output, encoding="utf-8", xml_declaration=True)
    print(output.name)
PY
```

Copy the printed file to the test device with `adb -s SERIAL push FILE /sdcard/Download/`. To exercise constant-speed playback, generate another file omitting the line that writes `time`.

## Adaptive export device check

On 2026-12-12 a separate debug app on a Samsung Galaxy S26+ exported the 1.58 km synthetic ride in each mode. All three clips decoded as a single 15.000-second H.264 stream. The distance readouts at the start, midpoint and finish were 0.00, 0.74 and 1.58 km. A pixel check found the marker at the expected position in all 1,260 frames.

| Mode | Dimensions | Frames | Render and encode time | File size |
| --- | --- | ---: | ---: | ---: |
| Rapide | 540 × 960 | 360 | 29.078 s | 3.75 MB |
| Équilibré | 720 × 1280 | 450 | 39.876 s | 9.37 MB |
| Qualité | 1080 × 1920 | 450 | 52.718 s | 18.74 MB |

The harness ran the modes once each, in order, on the same map. It selected modes programmatically and wrote to private cache. These timings exclude the Android picker and destination copy. Tile reuse and network conditions may affect comparisons. Longer durations have unit coverage only.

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

Both files decoded to 150 H.264 frames at 720 × 1280, 30 fps and 5.000 seconds. Frames 0, 74 and 149 showed 0.00, 0.74 and 1.58 km. The optimized clip kept the marker at (360, 740) throughout. Whole-video SSIM was 0.99286. The comparison excludes the picker and destination copy. Network conditions were uncontrolled. The earlier user report of about 45 seconds was a separate trial. Long routes, untimed GPX output, network interruptions, battery, memory and thermal impact still need device checks.

Read the latest successful export with `adb -s SERIAL logcat -d -s ReplayVideo:I`. Times are in milliseconds. `totalMs` ends at muxer stop. `captureMs` covers request to JPEG delivery and includes `mapAndJpegMs` (map time, then composition and JPEG time). `waitMs` measures worker time waiting for the next JPEG and requesting the following frame. Capture overlaps `decodeMs`, `convertMs` and `codecMs`, so the columns do not add up to the total. No coordinates or image data are logged.
