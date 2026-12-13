# Replay video handoff

Read the [execution plan](docs/replay-plan.md), [product decisions](docs/product-context.md) and [export checks](docs/replay-video.md) on resume. The lead owns this log. Update it on assignment, decisions, test results, interruptions and before each checkpoint. Use stable IDs and split new work into subtasks as needed.

## Current checkpoint · 2026-12-13

Base `29f43ee` on main. Preserve existing local changes in `app/build.gradle.kts`, `gradle/wrapper/gradle-wrapper.properties` and `ItineraryPanel.kt`. No push. Review `git status --short --branch`, `git log -6 --oneline`, staged and unstaged diffs and new files before resuming. Verify completed work against code, tests and recorded evidence. Reconcile partial edits before restarting any agent or device run. Resume the first unmet dependency. Ask about unresolved decisions before dependent work.

| ID | State | Owner | Depends on | Work and evidence |
|---|---|---|---|---|
| V0 | Done | Lead | — | Foreground MP4, overlap and adaptive modes through `29f43ee`. Build passed, 29 unit tests passed, lint 0 errors / 16 warnings, JS syntax passed. Short device benchmark in export checks. |
| V0-P | Done | Lead | V0 | Approved plan in docs/replay-plan.md, this log and restart instructions in AGENTS.md. |
| V1-A | Done | A (video_a) | V0 | Read-only review of replay timing, pauses, GPX and cancellation. Confirmed stopped camera inherited player target. |
| V1-E | Done | Lead | V0-P (8d8cf8c) | Estimated size in ReplayOptions, remaining time in ReplayActivity, calculations and tests in ReplayVideo and ReplayVideoTest, French strings. Use target bitrate and elapsed time after the first frame to exclude setup. Build and 31 tests passed, lint 0 errors / 16 warnings. |
| V1-D | Long tests stopped | Lead | V0-P | Isolated Samsung tests and MP4 verification. Temporary package `org.ssmap.videoevalxrvukis6`, workspace `/tmp/ost-v1.XrVukis6`. Verify installation before resuming and remove this package after testing. |
| V1-R | Active | Lead + A | V1-A, V1-D | Fixed stopped camera in replay.js, Node test scripts/test-replay-video.cjs passed. V1-E checkpoint b4332a8. Verify interruptions, cache, saving and player recovery. |
| V2/V3 | Implemented | Lead + A | V1-R camera | Isolate video map, use frame-driven scenes and dimensions. A owns JS, CSS and Node test. Lead owns Kotlin and Compose. |
| V4 | Implemented | Lead | V3 | Four customizable presets. |
| V5A–D | Implemented | B (memories_b) | V1 baseline | Memory*.kt, memories.xml, Room v4. Private bounded JPEG in DB with cascade deletion and no gallery edits. |
| V5E | Implemented | C (map_c) | V5 data contract | RouteMapController, RouteMapScreen, MapMemories*, map_memories.xml. |
| V5F/V6 | Implemented | Lead + B | V3, V5D | Named presentation settings in Room, photo selection, preview. |
| V7 | Implemented | Lead | V6 | Filter before any render and share the reviewed file. |
| V8A/V8B | Assessed, deferred | Lead | V1-D | Evaluate lifecycle separately. Implementation conditional on feasibility and user approval. |

## Decisions and next action

The user approved the eight-lot plan and incremental handoffs. V1 prioritizes reliability on long rides, then speed at unchanged quality. Show approximate size before export and remaining render time during export. Full Samsung campaign authorized for this lot only, separate temporary app, synthetic data, map network and performance measurements, uninstall afterwards. Never change the user's app, workouts or network settings.

First campaign stopped by user and test app removed. User resumed and reauthorized the campaign and isolated synthetic follow-up tests including backgrounding, never lock the phone. Reinstalled for V1-D. B1 passed cancellation, cleanup and MP4 probe (450 frames, 40.642 s). B1 is the reference with cancellation, B10 untimed GPX, B40 a pause and GPS gap, B100 and B160 long tracks. F10 and H10 cover other modes. Check completed MP4 files and logs before repeating. Device results still pending.

### Integration checkpoint after interruption

- V1-D B10 decoded header 900 frames / 30 s, 133.279 s render, 18,733,629 bytes. B40 stopped without output, reason unknown, renderer restored and cache clean. B040 retry started, then B100/B160/F10/H10. Do not repeat completed exports. Device app still to remove.
- A, B and C resumed their exclusive files after quota interruption. V1 camera committed 8e20995. Partial Room v4, memory photos, map layer and JS present. Lead added VideoSettings, VideoTimeline, VideoPrivacy and tests. Integration pending.
- Use a dedicated render page scoped to filtered geometry and selected IDs, with camera transitions and holds determined by frame index. Masking drops crossing edges even if both samples are visible. Never silently revert to the original trace on failure. Default cinematic, portrait, light, gold, Équilibré. User choices in product context.
- V2/V3/V5F JS/CSS now use ten frame fields and route.video. A completed mock tests. B added Room DAO and photo matching, gallery in progress. C completed V5E and is reviewing V7. Lead integrating VideoRender and gallery entry in TrackerScreen. Build must wait for Kotlin and JS contracts to match.

### V5 data checkpoint

V5A–D and Room persistence for V6 integrated. MemoryDao, MemoryPhotos, MemoryTrack, MemoryEditor, MemoryGallery, WorkoutDatabase, schema 4, manifest, TrackerScreen, memories.xml, MemoryPhotosTest. Room schema generation, debug APK, all 46 tests and JS checks passed. Lint has 0 errors and 20 warnings (including framework ExifInterface). Verified v3 to v4 generated SQL and cascades on synthetic SQLite data. Device migration, UI and export checks pending. B finished. C fixed off-grid holds, distinct points at equal timestamps and Mercator crossings. A completed JS and prepared isolated Android fixture under newtest. No agents currently writing code.
- V5E map integration follows bda6453. MapMemories*, RouteMapController and RouteMapScreen, map_memories.xml, MapMemoriesTest. Three filter tests passed. On-device map taps pending.

### Resume after interrupted session

V5E committed cb42b77. Verified existing V1-D B1, B10 and retry B040 with FFprobe decoded counts 450, 900 and 1,800. B040 on the baseline APK took 516.599 s for 60 s of video, 37,471,639 bytes. The interrupted monitor was no longer running. Lead restarted only new trials. Two temporary phone packages to remove: org.ssmap.videoevalxrvukis6 (baseline), org.ssmap.videonewtestxrvu (newtest). V9-D P/L/S/B logs and files under /tmp/ost-v1.XrVukis6/newtest. C assigned V9-UI on the read-only emulator only. V1-D B100, B160, F10, H10 still pending. A and B finished. No push.
- V9-D Samsung P passed actual Room v3 to v4 migration, reopen, deletion cascade, two presentations and two memories. MP4 720×1280, H.264, 540 frames, 18 s, 63.055 s render. Visual sample confirmed intro, title, logo, highlighted ride, synthetic JPEG with caption, note and summary. V9-UI emulator checks in progress.

### Device checkpoints and scope change

- V1-D: user explicitly cancelled long exports. Stopped the 100 km job and the queue before 160 km, then uninstalled both temporary Samsung packages successfully. Do not restart long exports. Only short validation remains in scope. No complete phone data at 100/160 km.
- V9-D: L (landscape, performance, dark, masked 200 m, no memories) 360 decoded frames, 960×540, 15 s in 29.842 s. S (square, overhead) 450 frames 1080² in 32.666 s. P decoded 540 frames. L/S had empty basemap on initial frames. A assigned first-frame fix. B assigned read-only review of editor and export paths. C's emulator editor check confirmed independent copies and 200 m masking.
- V8A done, V8B deferred by user. Test package only: bypassing onStop cancellation did not permit rendering. App moved to background at frame 25, onStop observed at 36, then no next image within 15 s. The harness assertion expecting a file failed. Keep production foreground cancellation. No locked-screen test.

### V9-R integration

Resumed at 27b7863. No pending staged changes. Previous agents stopped after leaving the V1-R cold-map regression test failing as expected (JPEG emitted before sources loaded). Lead owns the fix, repeated still frames, editor state and final short checks. Independent read-only reviewer assigned to V9-R for lifecycle and privacy. Only the Samsung is attached, both temporary packages absent. Preserve cancellation of long trials and foreground-only scope.
- V9-R review finished. Lead fixed presentation state retention, protected unresolved memory IDs when loading, kept selections on redundant taps, reset interactive playback memory scheduling on seek, and bounded thumbnail composition. A single initial idle event now gates capture. Reuse pixels only during identical overview and memory stills. The camera and transitions continue to receive moving frames.
- V9-T local Gradle debug build, 47 tests and Node syntax/mock tests passed. Lint reported 0 errors, 11 warnings including skipped lifecycle checks. V9-UI assigned to preview_check for emulator-only checks. Previous screenshots confirm gallery, denied access with manual fallback, five map filters and photo/note taps.
- V9-D new isolated Samsung short trials started. Landscape 360 decoded frames in 27.357 s, square 450 in 29.067 s. Both show the basemap on frames 0 and 1. Portrait pending. Uninstall the temporary test app after the trials.
