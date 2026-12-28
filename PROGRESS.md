# Replay video handoff

Read the [execution plan](docs/replay-plan.md), [product decisions](docs/product-context.md#video-and-memories-beyond-the-prototype) and [export checks](docs/replay-video.md) on resume. Check `git status --short --branch`, recent history, staged and unstaged diffs, new files and test evidence before restarting work. The lead maintains this log on assignment, decisions, interruptions, verification and checkpoints. Use stable task IDs and resume the first unmet dependency.

## Shared appearance

Interactive replay follows the global map preference and supports outdoor and contrast settings. Export keeps the presentation theme and stroke width. Long device exports remain deferred. Debug assembly, 161 unit tests and simulated replay checks passed. Android Lint reported 0 errors and 17 warnings. The emulator stayed offline, so visual verification remains open.

## Interactive compass · 2026-12-23

Replay uses the shared Android compass at the right center of the visible map. The WebView reports rotation and releases camera follow when resetting north. Debug build, unit tests, lint, JavaScript syntax and simulated replay checks passed. The emulator showed the native compass turning from 90° to north with unloaded tiles. Interactive 3D replay was checked by simulation only.

## Compose design workspace · 2026-12-20

The [design index](app/src/main/java/org/ssmap/design/README.md) links to replay controls, video editing, export progress and playback. `ReplayActivity.kt`, `VideoEditorRoute.kt` and `VideoPreview.kt` retain the WebView, storage, export and native player integration. The shared Android palette and replay assets are unchanged.

Debug assembly, release Kotlin compilation, 141 unit tests and replay syntax and simulated-map checks passed. Lint reported 0 errors and 8 warnings including a skipped lifecycle check. An isolated phone app opened all 62 synthetic previews in three configurations and was removed. This verifies Compose rendering with stand-ins. Android Studio Split, native playback and export were not exercised.

## Appearance update · 2026-12-14

The appearance work separates the interactive replay controls from the natural terrain style. Export map appearance continues to use the video's saved setting. The debug build, 67 unit tests, Android Lint and simulated replay tests passed. A read-only Pixel emulator showed dark controls over the natural 3D map with a synthetic ride. Physical playback and MP4 rendering remain unverified.

## Checkpoint · 2026-12-13

The approved foreground implementation is integrated in `3613567` on main. V9 concludes with this documentation checkpoint. No agent, test app or test run remains active. No push. Preserve the pre-existing local changes in `app/build.gradle.kts`, `gradle/wrapper/gradle-wrapper.properties` and `ItineraryPanel.kt`. The clean archive check below does not require those changes.

The user stopped long exports and separately deferred background rendering. Do not restart that queue. No locked-screen test was authorized. Both isolated Samsung apps were removed, including the reinstall for the final short checks. The read-only emulator was stopped after removing the test app. Synthetic workouts and photos only. Test evidence below is independent of any temporary harness or device state.

## Tasks and dependencies

| ID | State | Owner | Depends on | Work and evidence |
|---|---|---|---|---|
| V0 / V0-P | Done | Lead | — | Adaptive export through 29f43ee. Plan and recovery checkpoints 8d8cf8c, 27b7863. |
| V1-A / V1-E | Done | A, lead | V0 | Timing and cancellation review. Size and remaining time estimates in ReplayVideo, ReplayActivity and editor, tests in ReplayVideoTest. Initial commit b4332a8. |
| V1-D | Closed by user | Lead | V0-P | Samsung Équilibré 1.58 km, untimed 10 km GPX and 40 km with pause and gap decoded. 40 km succeeded on retry, first interruption unexplained. Stopped 100 km, never launched 160 km. No remaining queue. |
| V1-R | Done | A, lead | V1-A, V1-D | Camera isolation at stops in 8e20995. First-frame source readiness, still reuse and failure cleanup verified in V9. |
| V2 / V3 | Done | A, lead | V1-R | Replay assets, ReplayVideo, VideoTimeline and VideoRender in 3613567. Frame-driven scenes and three formats. Node tests, JVM tests and decoded samples. |
| V4 | Done | Lead | V3 | VideoSettings and VideoEditor. Four editable presets preserve format, quality, masking and explicit memory choices. |
| V5A–D | Done | B, lead | V1 | bda6453. Room v4, MemoryDao, MemoryPhotos, MemoryTrack, MemoryEditor, MemoryGallery, TrackerScreen, manifest and resources. Migration, cascade, photo placement, gallery and notes verified. |
| V5E | Done | C | V5D | cb42b77. MapMemories, RouteMapController, RouteMapScreen and resources. Filter tests and emulator marker taps. |
| V5F | Done | Lead, A | V3, V5D | ReplayActivity, ReplayOptions, VideoTimeline and replay assets. Independent selections, three-second holds and visible limit. |
| V6 | Done | Lead, B | V4, V5F | VideoEditor, VideoSettings, VideoPreview, MemoryDao. Named presentations, preview of the actual output and reuse of that MP4. |
| V7 | Done | Lead, C | V6 | VideoPrivacy, VideoPrivacyTest and VideoRender. Filter before creating the render page. No unfiltered fallback. FileProvider share and document saving. |
| V8A | Assessed | Lead | V1-D | Samsung stopped supplying frames after backgrounding. The harness bypassed cancellation and timed out at frame 36. Keep production onStop cancellation. |
| V8B | Deferred | User decision | V8A, V7 | Separate future study. No background service or lock test. |
| V9-R | Done | Reviewer, lead | V5E, V7 | Read-only review. Preserved presentation identity when reopening, guarded unresolved memories, prevented redundant masking taps from clearing selection, bounded thumbnails, restarted memory scheduling on seek. |
| V9-D / V9-T | Done | Lead | V9-R | Short real-device renders, Gradle, Node and clean Git archive verification below. |
| V9-UI / V9-E | Done | C, preview_check, lead | V9-R | Read-only emulator, editor, map, save/share, error cleanup, private copy and playback checks below. |

## Verified results

- Debug APK, 47 unit tests (zero failures or skips), JS syntax and simulated map checks passed locally and in a clean archive of 3613567. The clean archive used Gradle 9.4.1, AGP 9.2.1 and KSP 2.3.5. Lint had 0 errors and 7 warnings including two Android framework ExifInterface recommendations. The locally modified toolchain had 0 errors and 11 warnings, including skipped lifecycle checks. That particular warning was absent on the committed toolchain.
- Samsung Galaxy S26+ with isolated debug harness. Migrated synthetic Room v3 workout and point, reopened v4, verified independent presentations and cascade deletion. Short outputs decoded to 360, 450 and 540 frames. Confirmed map on frames 0 and 1 after reproducing the initial blank basemap. The photo and note appeared for 90 frames each at 30 fps. See [measurements](docs/replay-video.md#presentation-verification-on-2026-12-13) for timings, dimensions and limits.
- Emulator gallery, edit, manual movement, denied permission fallback, map filter UI and photo/note marker dialogs checked. A synthetic MediaStore photo with EXIF offset matched the intended point. Verified private JPEG size, removal of tested metadata, deletion of the copy and byte-identical original. Verified interactive hold, resume and seek.
- Emulator editor retained a changed memory selection and name after closing and reopening. A masked square duplicate preserved the unmasked original. A synthetic device-rendered MP4 loaded into the preview via debugger played and saved through Android Downloads with identical SHA-256. The share sheet offered one MP4 and was dismissed without sending.
- Denied map requests only inside the temporary render view, checked failure cleanup, retried and cancelled at frame two. No partial output or preview remained. Interactive playback advanced afterwards. The isolated test harness required an explicit relaunch with the test parameter following an APK replacement.

## Residual limits

No completed 100 or 160 km export, full hardware matrix, battery drain benchmark, third-party delivery or locked-screen test. The three final short Samsung trials used one format per quality. Node checks cover all nine combinations with a simulated map. Real-world loading, memory use, codec availability and save destinations vary. Endpoint filtering can hide extra edges and leaves the basemap visible. Rendering remains foreground-only.

## V10 · Workout and replay interface

V10-A completed by lead. ProfileScreen, TrackerScreen and WorkoutMap provide direct replay and video actions and an overflow menu for secondary actions. ReplayActivity and ReplayOptions separate playback settings from video creation. VideoEditor and VideoPreview use collapsible settings, an adaptive summary and icon actions. Updated French resources, vector icons and README.

V10-B verified V10-A on a disposable Pixel emulator with a synthetic 3.48 km ride. Checked light and dark layouts, 1.6× text, overflow and deletion confirmation, direct editor and replay navigation, format changes and privacy recalculation (200 m reduced 18 s to 17 s). Cancelling a render restored the selected preset and expanded section. Debug build and 47 unit tests passed. Lint had 0 errors and 11 existing warnings including unavailable lifecycle checks. No physical device or full MP4 export retest for this interface change.

## V11 · Interactive replay

V11-A completed by lead. Replace duration presets with 1×, 2×, 3×, 5× and 10×. Apply sport estimates to playback only.

V11-B completed by lead. Updated ReplayActivity, WorkoutReplay, French resources, replay map assets, tests, README and product context. Kept fixed map positioning after an absolute layout produced a blank WebView. Placed the trace beneath attribution and reserved space for credits and the lower right recenter button. Verified the speed cycle during playback and inspected the dark overview and tracking view at 320 dp on a disposable emulator. Debug build, 47 unit tests, JS syntax and simulated map tests passed. Lint reported 0 errors and 11 existing warnings. No physical device or full MP4 retest.

## V12 · Named playback modes

V12-A completed by lead. Replaced multipliers with Auto, Rapide, Très rapide, Réel and Lent. ReplayActivity and WorkoutReplay reuse the distance formula from ReplayVideo with a five-second minimum for Très rapide. The menu includes three seconds per selected memory. Updated French resources, WorkoutReplayTest, README and product context.

V12-B completed. Verified tap, long press, checked mode, estimates, switching during playback and fresh Auto on reopening on a disposable 320 dp emulator. Debug build, 48 unit tests, JS syntax and simulated video checks passed. Lint had 0 errors and 11 existing warnings. No phone or full MP4 retest.

## Workout details · shared GPS statistics

Completed by the lead in WorkoutStatistics, TrackerScreen, WorkoutMap, WorkoutReplay and ReplayTimeline. The user chose a three-sample median for maximum speed and filtered altitude with a 3 m reversal threshold for the workout, replay and video. Recorded points and masked segment boundaries remain intact. No change to rendering or export settings.

Debug build and 51 unit tests passed, including spike, reversal, gap and pause cases. Lint reported 0 errors and 11 existing warnings. JS syntax and simulated video checks passed. Checked the summary, overflow menu, chart cursor, distance and time axes, dark untimed GPX view and play button opening the flyover on a disposable 360 dp emulator. The emulator stopped after the player screenshot. No phone, full MP4 export or end-to-end video editor retest.

## P1 · Interactive GPX preview baseline · 2026-12-27

Samsung SM-S947B, Android 17, 1080 × 2340. Built da54042 offline as a temporary separate debug app with timing probes and direct ReplayActivity launch. Removed it after testing. No changes to the installed app. Online, Auto, constant speed, default camera, fresh process per run, retained disk cache. Synthetic single-segment GPX with no timestamps. For nominal distance D and N points, t = iD/N for i from 0 through N−1. Latitude 46.25 + 0.006 sin(t), longitude 7.1 + 0.0115t (7 decimals), elevation 800 + 200 sin(t/4) m (1 decimal).

| km | Points | Data ready ms | First trace ms | Render intervals / elapsed ms | Renders/s | Longest gap ms | drawTrace share |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 4.96 | 500 | 268 | 909 | 300 / 9006 | 33.31 | 81 | 91.2% |
| 4.96 repeat | 500 | 237 | 742 | 185 / 9009 | 20.54 | 81 | 90.3% |
| 49.92 | 5000 | 478 | 1066 | 43 / 9107 | 4.72 | 267 | 93.5% |
| 149.81 | 30000 | 912 | 2254 | 10 / 9359 | 1.07 | 1502 | 97.3% |
| 299.74 | 100000 | 1550 | 4725 | 4 / 11796 | 0.34 | 4145 | 98.8% |

Android log times from onCreate through route preparation and receipt of the first completed trace draw. After tapping Lire, timed MapLibre render callbacks with performance.now() from first positive progress until the first callback at least 9 s later. Summed drawTrace wall time over completed intervals, excluding the last callback. This includes possible waits. Display presentation, tile completion and gesture latency were not measured.

Prioritize profiling projection and canvas work inside drawTrace before changing playback timing. Distance, point density and camera coverage vary together. Repeat runs varied substantially. Compare identical routes over multiple runs before claiming gains. No MP4 test.

## P2 · Interactive trace projection · 2026-12-27

Repeated P1 on the same Samsung using a separate instrumented debug app. Wrapped each trace call to MapLibre project with performance.now() and counted calls. The original renderer spent 99.2–99.4% of drawTrace wall time inside those calls across the four fixtures. This includes waits and probe overhead. The remaining work includes canvas submission, not GPU completion.

The interactive renderer caches a Douglas–Peucker selection of original vertex indices per visible chunk and estimated zoom level. It samples straight stretches for terrain, keeps the active edge and completed color transitions, and reduces distant detail with pitch. The one CSS pixel tolerance is approximate in map space. The underlying geometry, sampling, statistics, camera and export resolution are unchanged.

Same Auto playback window as P1. One fresh baseline run per route, then two final passes in ascending and descending distance order with disk cache retained. Projections are mean calls per render rounded to the nearest integer. Times run from onCreate to the first trace draw. Rates count MapLibre render intervals, not screen refreshes.

| km | Baseline renders/s | P2 renders/s | Projections before → P2 | First trace ms P2 | Longest gap ms P2 |
|---:|---:|---:|---:|---:|---:|
| 4.96 | 30.82 | 87.20 / 88.54 | 469 → 63 | 578 / 586 | 38 / 35 |
| 49.92 | 4.36 | 62.32 / 67.26 | 2438 → 100 | 839 / 825 | 38 / 45 |
| 149.81 | 0.95 | 51.14 / 50.29 | 9812 → 118 | 1404 / 1387 | 58 / 54 |
| 299.74 | 0.32 | 29.33 / 28.38 | 45898 → 135 | 2146 / 2190 | 60 / 58 |

The 100,000-point fixture remained below the proposed 30 renders/s target. Its longest gap dropped from 4500 ms, based on only three baseline intervals. Results cover the beginning of synthetic routes. Network, thermal state and tile cache were uncontrolled. Mountain camera occlusion remains a separate P3 issue.

JavaScript syntax and simulated trace and video tests passed. Debug APK built with the verified replay asset. Gradle reused 169 passing unit tests. Lint reported 0 errors and 12 warnings. No full MP4 retest.

P3 reproduction on the 4.96 km fixture near Pont-de-Nant, default Auto follow. Both original and P2 screenshots showed stretched terrain at 0.85 km and a blank-looking map at 1.08 km. The marker was still missing near 1.4 km and visible after double-tap zoom. The overview and zoomed trace rendered in both versions. Rendering rates include these frames. Check camera height and terrain visibility separately. Removed the temporary app and verified the original package remained installed.

## P3 · Terrain-aware interactive camera · 2026-12-27

Reproduced the P2 Pont-de-Nant failure on the Samsung SM-S947B. The automatic target stayed at 0 m at fractional zoom while displayed terrain reached 2035 m. The camera fell as much as 745 m below terrain in the samples. All 55 baseline samples put the marker above the visible area.

Interactive follow now sets the target elevation from the displayed terrain, including after seeks and terrain updates. Ten samples toward the camera limit pitch for ridges. The existing 550 ms lookahead anticipates changes, with a gradual return and an overhead fallback. Free exploration and the video camera remain independent. Sampling cannot guarantee detection of narrow ridges or missing terrain tiles.

Used the P1 fixtures in an isolated instrumented debug app on the same phone. Checked projected marker position during follow, excluding transitions and overviews. Recorded camera and ground height about every 180 ms, plus any marker outside the map area. Rates use the first nine seconds of movement as in P2.

| GPX km | Follow coverage | Marker outside / samples | Minimum sampled camera clearance (m) | Renders/s |
|---:|---|---:|---:|---:|
| 4.96 | Full playback | 0 / 114 | 1003 | 115.39 |
| 5.17 | Full switchback playback | 0 / 117 | 345 | 52.32 |
| 49.92 | Opening | 0 / 54 | 5003 | 75.85 |
| 149.81 | Opening | 0 / 54 | 6810 | 66.96 |
| 299.74 | Opening | 0 / 51 | 13604 | 29.26 |

The switchback GPX omitted altitudes. For t = i/1200, i from 0 through 1200, latitude = 46.25 − 0.018t and longitude = 7.119 + 0.003 cos(10πt). Tilt reached overhead and recovered. Pont-de-Nant screenshots confirmed visible terrain and marker at 0.85, 1.19 and 1.59 km and after zoom. A transient 202 m center elevation difference immediately after the 300 km intro kept the marker within the viewport. These are synthetic routes and single runs. Removed the test app and verified the original package remained installed.

JS syntax, simulated camera, trace and video checks, debug build and packaged JS comparison passed. Gradle reused 169 passing unit tests. Lint reported 0 errors and 12 warnings. The temporary emulator crashed at startup. Device checks used the Samsung. No full MP4 retest.

## P4 · Interactive playback clock · 2026-12-28

Starting from 759863d. Android owns playback controls, time, holds and seeks. Move per-frame sampling to the interactive renderer, retaining the P3 sightline checks. P5 will address progressive map loading and caching separately. Keep the MP4 clock and foreground-only export unchanged.

The player sends the timed fixes once instead of sending three coordinates per tick. Android refreshes metrics every 100 ms during motion and resynchronizes the renderer every 300 ms of playback, with immediate control updates. The renderer advances on animation frames for at most 600 ms without another sync. It holds at gaps and stops at memory boundaries. Reduced motion stays on native updates. Bearing messages change only at whole degrees.

Debug build, 170 unit tests, JS syntax, simulated playback, terrain, trace and video tests passed. Lint reported 0 errors and 12 warnings. The bundled MapLibre renderer played and sought an offline synthetic route in Chromium with explicit SwiftShader after a default graphics shader error. Physical checks pending while the phone is locked. No MP4 retest.

## P5 · Progressive map loading and reuse · 2026-12-28

Start interactive playback on a local map while requesting the public basemap style. Keep the route and clock when terrain arrives or the user retries. Limit explicit caching to the public style. Leave tile caching to the WebView and keep export readiness separate.

The route payload is prepared concurrently with WebView startup and reused in memory. The interactive WebView starts on a local background, applies the remote style after the first render and supports in-place retry. Cache only the unmodified public style for up to an hour where storage is available. No area downloads or new offline coverage. The exporter still waits for its full style.

Verified delayed style, offline playback, retry after failure, seeking and cached reopening in Chromium with bundled MapLibre and synthetic resources. Withheld the style until playback advanced. One successful style request covered two openings. Debug assembly, packaged asset comparison, 170 unit tests, JS syntax, simulated loading, playback and video tests passed. Lint reported 0 errors and 12 warnings.

The Samsung remained locked. The Medium Phone emulator crashed during boot. A read-only Pixel 10 Pro XL emulator booted with host graphics and cameras disabled. Used an isolated debug app, automatic playback on ready, the P1 fixtures and a nine-second window from first positive progress outside transitions. Each run used a fresh process with disk cache retained. Single runs, uncontrolled tiles and load, no phone speed claim.

| Version | km | First trace ms | Render intervals | Position updates from Android | Bearing messages to Android | Marker outside viewport / checks |
|---|---:|---:|---:|---:|---:|---:|
| P3 | 5 | 2608 | 394 | 188 | 394 | 0 / 40 |
| P4 | 5 | 1794 | 468 | 30 | 62 | 0 / 47 |
| P5 | 5 | 1719 | 454 | 30 | 62 | 0 / 46 |
| P5 | 300 | 3046 | 242 | 30 | 207 | 0 / 25 |

A screenshot confirmed the marker and loaded terrain at 1.47 km near Pont-de-Nant. The five-kilometer P4 and P5 runs recorded 15 and 18 intervals with unchanged progress. Check the timing of periodic corrections. No full MP4 retest.

### P4 timing follow-up after P5

Spread drift below 100 ms of playback over the next 300 ms instead of resetting the marker between animation frames. Keep immediate seeks, holds and larger corrections. Simulated timing checks confirm continued movement during a late update and convergence at the next sync.

On the same emulator, two 5 km runs recorded 11 / 493 and 5 / 531 intervals without movement. The 300 km run recorded 1 / 234. Each window lasted about nine seconds. All 128 projected marker checks stayed inside the viewport. The 300 km run averaged 25.9 renders/s, below 30. Remaining repeats may include independent map redraws. Screenshots confirmed a pause at 0.69 km and resumed playback in Rapide at 1.64 km. Stopped the disposable emulator. The locked Samsung was not modified.

Final JS syntax, simulated tests, debug assembly and packaged JS comparison passed. Gradle reused the 170 passing tests. Lint reported 0 errors and 12 warnings. No physical-device comparison or MP4 retest.

## P6–P8 · Interactive replay · 2026-12-28

P6 adjusts rendering load during playback. P7 anticipates tight turns in cinematic follow while preserving terrain clearance. Confirm P8 visual changes separately. Use the unlocked Samsung and an isolated instrumented app for synthetic route checks. Keep MP4 output unchanged.

P6 reduces the WebGL pixel ratio by 25% and the interactive trace detail by one zoom level below 35 animation callbacks/s over 1.5 seconds. The marker and native controls retain their resolution. Restore full detail when stopped or after three seconds with at least 50 callbacks/s. JS syntax, simulated quality transitions, replay and export tests and isolated debug build passed. P8 confirmed as a collapsible bottom panel and camera shortcut in the existing style.

On the Samsung, the 300 km fixture produced 366 render intervals in 9011 ms on P5 and 375 in 9002 ms on P6. P6 ended at a pixel ratio of 2.109 instead of 2.813. On 5 km, P5 and P6 produced 802 and 783 intervals in roughly nine seconds and P6 ended at full resolution. Single runs with variable cache and thermal conditions. No consistent speedup established.

P7 uses the two legs around the marker to estimate travel distance and curvature. In cinematic mode, widen the view and lower the tilt through tight turns while keeping the P3 ridge limit. Preserve overhead, reduced motion and export framing. JS syntax, simulated camera, playback and export tests and the isolated debug build passed.

P7 Samsung playback sampled the marker inside the viewport 98/98 times on 5 km and 30/30 on 300 km in the initial nine-second window. The first switchback launch after APK replacement did not load the fixture. A fresh launch with the GPX extra on P8 loaded the 5.17 km switchbacks without altitude and recorded 58/58 visible samples. The measurements cover synthetic routes and do not rule out occlusion elsewhere.

P8 keeps playback buttons visible when the user folds statistics and the timeline. Restore the summary at the finish. Place the camera menu below the overflow button to retain header width. Checked the dark Samsung player, folding and expanding, checked overhead choice, free camera, recenter, resume and final summary. Removed the temporary test app and verified the original package remained installed. No Android Studio preview, large-font or full MP4 retest.

Final debug APK, packaged JS comparison, JS syntax, simulated replay and video tests and 170 Android unit tests passed. Lint reported 0 errors and 12 warnings. The final Compose modifier cleanup was build-checked after the phone run.
