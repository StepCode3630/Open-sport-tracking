# Adaptive replay export

The foreground Android exporter renders a silent H.264 MP4 locally, independent of the player's current position and pace. See the [user flow](../README.md#export-a-replay-video), [product decisions](product-context.md#video-and-memories-beyond-the-prototype), [execution plan](replay-plan.md) and [handoff](../PROGRESS.md).

## How it works

1. [VideoEditorRoute](../app/src/main/java/org/ssmap/VideoEditorRoute.kt) connects the [Compose editor](../app/src/main/java/org/ssmap/design/screens/video/VideoEditor.kt) to storage. Users can edit a workout's named presentations. A new presentation starts in portrait, Équilibré, Cinématique, light map, medium gold trace, distance, highlights, opening and closing scenes with smooth transitions. Logo, memories and endpoint masking start off. Changing the preset retains the format, quality, privacy radius and explicit memory choices. The controls remain editable.
2. [VideoPrivacy](../app/src/main/java/org/ssmap/VideoPrivacy.kt) filters the points before building a new [WorkoutReplay](../app/src/main/java/org/ssmap/WorkoutReplay.kt). Both endpoints define exclusion zones. Drop complete edges that enter either zone, cross the antimeridian or cannot be certified outside after projection and rounding. Split at every omission and original gap. This can hide extra distance, especially for sparse tracks. Rebuild active time, speed, distance, elevation, highlights and duration from retained edges. Reject an empty result. The masked renderer receives only this geometry and no memories. Map labels and the visible route can still suggest a location.
3. [VideoTimeline](../app/src/main/java/org/ssmap/VideoTimeline.kt) computes scenes from frame indices. Duration is `round(30 × √(visible meters / 10,000))`, clamped to 15–120 seconds. Each enabled opening and closing sequence occupies one seventh of the frames capped at four seconds, rounded down. Smooth transitions use the inner half of each sequence. A memory holds its exact point for three seconds, including when two points share the same replay time. Reserve at least half the central sequence for movement. The editor displays the resulting limit. Moving frames span the entire visible timeline including both ends. Untimed GPX uses distance, omitting elapsed time and speed. The player's independent memory selection pauses interactive playback for three seconds per memory.
4. [ReplayActivity](../app/src/main/java/org/ssmap/ReplayActivity.kt) pauses the player and creates a separate WebView. [VideoRender](../app/src/main/java/org/ssmap/VideoRender.kt) supplies the geometry and settings, selected private photos, optional logo and overlays. Each request carries position, camera samples within the same section, section ID, progress, distance, dimensions, frame rate and scene data. The [JavaScript](../app/src/main/assets/replay/replay.js) and [CSS](../app/src/main/assets/replay/replay.css) use 360 × 640, 640 × 360 or 360 × 360 CSS pixels at pixel ratio 1.5, 2 or 3. Wait for MapLibre's first idle event to avoid capturing a blank basemap during source initialization. Check tiles and correct the center elevation before compositing WebGL, trace, overlays and credits. No screen recording is involved.
5. [ReplayVideo](../app/src/main/java/org/ssmap/ReplayVideo.kt) opens a dedicated WebMessagePort with at most one JPEG queued. Request the next distinct frame while processing the current one. Identical overview and memory stills reuse decoded pixels. The worker converts RGB to limited-range BT.601 YUV 4:2:0. MediaCodec and MediaMuxer write every sample at `floor(index × 1,000,000 / fps)` microseconds. Require exactly `seconds × fps` samples. File size is an estimate from the target bitrate. Remaining time extrapolates the elapsed time since the first frame after at least a second and a frame rate's worth of samples. Still frames and variable tile latency affect the estimate.
6. [VideoPreview](../app/src/main/java/org/ssmap/VideoPreview.kt) plays the finished private file. Document saving copies it to the chosen URI. Sharing grants read access via FileProvider. A cancelled picker leaves the preview available. Failed writes may leave an incomplete destination document. Closing removes unshared previews. Opening the share chooser retains the file for the receiving app. A subsequent render removes cache files older than 24 hours.

## Memories and storage

Room schema 4 adds MemoryEntry linked to TrackPoint and VideoPresentation linked to Workout. Both use cascade deletion. Presentations reference memory IDs in their settings. Editing a memory updates the source for every presentation. If a referenced memory disappears, reconcile the missing selection before saving or rendering. Already saved MP4s remain independent.

[MemoryPhotos](../app/src/main/java/org/ssmap/MemoryPhotos.kt) queries accessible MediaStore images only on request with permission. The single-photo picker and notes work independently. For placement, prefer the original EXIF capture time with its UTC offset where supported, then the indexed capture time. Match against recorded timestamps. Require manual placement for ambiguous times, gaps and untimed imports. Always confirm the point. ImageDecoder applies orientation and resizes to at most 1,280 pixels on the long side. Re-encode the pixels without source metadata into a private JPEG under 500,000 bytes. Map pins expose IDs to the local map layer. The main map can filter by workout, sport, date range, category and media type.

## Limits

- Internet is required for the basemap and terrain. Their providers receive tile requests. Map initialization has a 20-second timeout, each requested frame 15 seconds and codec queue operations five seconds. Map or asset failure aborts the output. Cancellation clears partial files and releases the render view.
- Keep the screen open. Leaving the activity or changing orientation can stop rendering. For a Samsung feasibility test only, the harness bypassed production cancellation and moved to the background at frame 25. After `onStop` at frame 36, no further frame arrived within 15 seconds. Background work was deferred. No locked-screen test was run.
- Rendering can take much longer than playback. The player and the render page coexist. Sampled application PSS reached about 1.1 GB on a short portrait run. Memory and encoder support on other devices remain unverified.

## Reproduce the check

Run from the repository root.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
node --check app/src/main/assets/replay/replay.js
node scripts/test-replay-video.cjs
```

Unit tests cover timing, transitions, memory holds and placement, filters and masking. The Node suite uses a simulated map for camera, overlay and readiness checks across the nine format and quality combinations. It also checks that interactive trace simplification preserves segment breaks, color changes and marker progress, and that export draws the full geometry. Use the [synthetic route](#recreate-the-synthetic-route) and the default Équilibré mode for these checks. Follow the README export steps and save to Downloads. With FFmpeg tools installed, replace SERIAL with the test device ID.

```sh
adb -s SERIAL pull /sdcard/Download/survol.mp4 /tmp/survol.mp4
ffprobe -v error -count_frames -show_entries stream=codec_type,codec_name,width,height,avg_frame_rate,duration,nb_read_frames /tmp/survol.mp4
ffmpeg -v error -i /tmp/survol.mp4 -vf 'select=eq(n\,0)+eq(n\,224)+eq(n\,449),scale=360:640,tile=3x1' -frames:v 1 /tmp/survol-check.png
```

Use the actual filename if Android added a suffix. Expect one H.264 video stream, 720 × 1280, 30 fps, 450 decoded frames, 15 seconds. Repeat in Rapide (540 × 960, 24 fps, 360 frames, sample 0/179/359) and Qualité (1080 × 1920, 30 fps, 450 frames). Inspect the first two frames for a loaded map. Check the opening, moving marker, progressing trace, distance, closing summary and credits. Test masked and unmasked presentations separately. Repeat with cancellation during rendering. Check that the picker stays closed, playback still works and the cache file disappears.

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

## Presentation verification on 2026-12-13

A temporary app on a Galaxy S26+ ran synthetic workouts on the Exynos encoder. FFprobe decoded each file and FFmpeg samples showed a populated map from frame zero. No personal workouts or photos were used. The test packages were removed.

| Presentation | H.264 output | Decoded frames | Render and encode | File size |
| --- | --- | ---: | ---: | ---: |
| Performance, dark, 200 m mask, 1.18 km visible | 960 × 540, 24 fps, 15 s | 360 | 27.357 s | 3,610,099 B |
| Minimal, overhead, 1.58 km | 1080 × 1080, 30 fps, 15 s | 450 | 29.067 s | 18,737,399 B |
| Cinematic, logo, photo and note, 3.48 km | 720 × 1280, 30 fps, 18 s | 540 | 37.908 s | 10,840,944 B |

The portrait route scales both coordinate offsets of the fixture by 2.2. Memories belong to points at indices 95 and 210. Decoded pixel samples showed the photo on frames 142–231 and the note on 311–400 inclusive, 90 frames each. The previous portrait run took 63.055 s before still reuse and the first-frame correction. Each configuration ran once per version. Network, tile reuse and device temperature were uncontrolled. Timings exclude initial WebView creation, preview, picker and copy.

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
