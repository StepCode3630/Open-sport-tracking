# Android architecture

Start in the [manifest](../app/src/main/AndroidManifest.xml) and the [Kotlin package](../app/src/main/java/org/ssmap/). Use the [product context](product-context.md) for requirements and the [README](../README.md) for setup and usage.

## Entry points and state

- [MainActivity](../app/src/main/java/org/ssmap/MainActivity.kt) hosts [TrackerScreen](../app/src/main/java/org/ssmap/TrackerScreen.kt), which coordinates tabs and workout selection. Follow callbacks from the [Compose screen index](../app/src/main/java/org/ssmap/design/README.md) to the host for device and storage work. See the [design guide](design-guide.md) for previews.
- [WorkoutDatabase.kt](../app/src/main/java/org/ssmap/WorkoutDatabase.kt) contains TrackingApp, the Room database and migrations. Compare [exported schemas](../app/schemas/org.ssmap.WorkoutDatabase/) before changing storage. [ProfileRoute](../app/src/main/java/org/ssmap/ProfileRoute.kt) connects the libraries and dashboard. [ProfileIdentity](../app/src/main/java/org/ssmap/ProfileIdentity.kt) stores optional identity separately in preferences.

## Recording and routes

- [RecordingGps](../app/src/main/java/org/ssmap/RecordingGps.kt) checks GPS readiness while the departure panel is open in the foreground.
- [RecordingMetrics](../app/src/main/java/org/ssmap/RecordingMetrics.kt) defines the ordered display preferences and visible readings for live recording and the interactive editor. [RecordingPreferences](../app/src/main/java/org/ssmap/RecordingPreferences.kt) defines per-sport auto-pause lookup. [Appearance](../app/src/main/java/org/ssmap/Appearance.kt) stores application and map preferences. [MapAppearance](../app/src/main/java/org/ssmap/MapAppearance.kt) styles interactive 2D maps. [RecordingRoutes](../app/src/main/java/org/ssmap/RecordingRoutes.kt) ranks local departures and resolves typed library keys for the shared Profile picker. TrackerScreen loads the selected route locally and passes its geometry separately to the recording map.
- [RecordingService](../app/src/main/java/org/ssmap/RecordingService.kt) receives GPS fixes and persists workout data. Check [RecordingSegment](../app/src/main/java/org/ssmap/RecordingSegment.kt) for active time and distance across pauses and [WorkoutAnalysis](../app/src/main/java/org/ssmap/WorkoutAnalysis.kt) for derived metrics.
- Follow [PreparedGpx](../app/src/main/java/org/ssmap/PreparedGpx.kt) for the temporary route, [Itinerary](../app/src/main/java/org/ssmap/Itinerary.kt) for saved routes and online directions, and [GpxWorkout](../app/src/main/java/org/ssmap/GpxWorkout.kt) for completed imports.
- [RouteMapController](../app/src/main/java/org/ssmap/RouteMapController.kt) handles map interactions. [MapPresets](../app/src/main/java/org/ssmap/MapPresets.kt) applies styles and [OfflineMaps](../app/src/main/java/org/ssmap/OfflineMaps.kt) manages MapLibre regions. [OfflineArea](../app/src/main/java/org/ssmap/OfflineArea.kt) handles metadata and coverage. [OfflineViewport](../app/src/main/java/org/ssmap/OfflineViewport.kt) projects selections and saved bounds. [OfflineThumbnails](../app/src/main/java/org/ssmap/OfflineThumbnails.kt) persists private snapshots using the library renderer. OpenFreeMap supplies basemap tiles and Mapterhorn supplies terrain. [PlaceSearch](../app/src/main/java/org/ssmap/PlaceSearch.kt) sends search text to Photon. Online directions send endpoints to FOSSGIS. See [offline usage](../README.md#follow-a-gpx-route-offline).

## Replay and export

[WorkoutReplay](../app/src/main/java/org/ssmap/WorkoutReplay.kt) prepares playback data. [ReplayActivity](../app/src/main/java/org/ssmap/ReplayActivity.kt) connects Android controls to the [WebView renderer](../app/src/main/assets/replay/replay.js). Android controls playback time, pace, seeks and memory holds. The interactive renderer interpolates coordinates and edge progress from local timed samples between Android updates. It stops at the next hold or end of the route and freezes if synchronization stops.

Interactive route serialization overlaps WebView startup. The player draws the local trace first, then replaces the background style on the same map. Where WebView storage permits, it reuses the public OpenFreeMap style for up to an hour before applying appearance settings. Tile requests use normal HTTP caching. The private payload stays in memory and bypasses that cache.

For export, trace [VideoEditorRoute](../app/src/main/java/org/ssmap/VideoEditorRoute.kt), [privacy filtering](../app/src/main/java/org/ssmap/VideoPrivacy.kt) and [ReplayVideo](../app/src/main/java/org/ssmap/ReplayVideo.kt), which encodes frames with MediaCodec and writes MP4 with MediaMuxer. Read the [export notes](replay-video.md) and [handoff](../PROGRESS.md) before device tests.
