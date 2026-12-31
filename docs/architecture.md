# Android architecture

## Where to start

Pick the row for the request. Use the source entry for implementation questions and the linked specification section for behavior questions. For handoffs or release status, read the matching [task section](tasks.md). Open historical records when you need prior evidence.

| Area | Source navigation | Behavior or workflow |
| --- | --- | --- |
| App host, navigation and Room | [Entry points and state](#entry-points-and-state) | [Platform and navigation](product-context.md#platform-and-navigation) |
| Onboarding | [Entry points and state](#entry-points-and-state) | [First launch](product-context.md#first-launch) |
| Recording, GPS and route selection | [Recording and routes](#recording-and-routes) | [Recording rules](product-context.md#recording) |
| Map, offline coverage and GPX | [Map and GPX](#map-and-gpx) | [Map and route following](product-context.md#map-and-route-following) · [Offline usage](user-guide.md#follow-a-gpx-route-offline) |
| Profile, libraries and dashboard | [Profile and workout details](#profile-and-workout-details) | [Profile specification](profile-spec.md) |
| Workout details and charts | [Profile and workout details](#profile-and-workout-details) | [Workout measurements and analysis](product-context.md#workout-details-and-analysis) |
| Interactive replay | [Replay and export](#replay-and-export) | [Interactive replay](product-context.md#interactive-replay) |
| Video export and memories | [Replay and export](#replay-and-export) | [Video export and memories](product-context.md#video-export-and-memories) · [Exporter internals](replay-video.md#how-it-works) |
| Compose layout or previews | [Compose screen index](../app/src/main/java/org/ssmap/design/README.md) | [Design ownership and constraints](design-guide.md#ownership-and-layout) |
| Community links in Profile settings | [Entry points and state](#entry-points-and-state) | [Get help or contribute](user-guide.md#get-help-or-contribute) |
| Setup, app usage and checks | [Verification](#verification) | [Build guide](building.md) · [User guide](user-guide.md) |
| Product direction or release scope | [Product overview](../PRODUCT.md) | [Product direction](product-context.md#confirmed-product-direction) · [Open tasks and decisions](tasks.md) |

## Architecture overview

Open Sport Tracking is a Kotlin app with a Jetpack Compose interface. Recorded and imported activities share the same local database, so both can feed the workout charts and 3D replay.

```mermaid
flowchart TD
    GPS[Android GPS] -->|Location updates| Service[RecordingService]
    UI[Jetpack Compose] -->|Start, pause, resume| Service
    UI -->|Display map| Map[MapLibre Native]
    Service -->|Workouts and GPS points| DB[(Room database)]
    Import[GPX and Strava imports] --> DB
    DB --> Analysis[Workout analysis]
    Analysis -->|Charts and statistics| UI
    DB --> Replay[WorkoutReplay]
    Replay --> Player[3D replay in WebView]
    Replay --> Export[MP4 video export]
```

- **Recording.** A foreground service receives GPS positions and tracks active time and distance across pauses.
- **Storage.** Room stores workouts, GPS points and saved routes locally. The app uses these records to calculate statistics and personal bests.
- **Maps and replay.** MapLibre Native displays interactive maps. MapLibre GL JS renders 3D replays in an Android WebView.

## Entry points and state

- The [manifest](../app/src/main/AndroidManifest.xml) declares Android entry points. [MainActivity](../app/src/main/java/org/ssmap/MainActivity.kt) hosts [TrackerScreen](../app/src/main/java/org/ssmap/TrackerScreen.kt), which coordinates tabs and workout selection. Follow callbacks from Compose to the host for device and storage work.
- [OnboardingRoute](../app/src/main/java/org/ssmap/OnboardingRoute.kt) decides whether to compose the tracker or the introduction before recording GPS starts. [OnboardingPreferences](../app/src/main/java/org/ssmap/OnboardingPreferences.kt) keeps the ordered draft and commits favorites together. Profile settings can reopen the tour without saving sports. Both paths use ProfileRoute archive actions and the demo source in ReplayActivity.
- [AppLanguage.kt](../app/src/main/java/org/ssmap/AppLanguage.kt) uses Android app locales on Android 13+ and a saved preference with localized contexts on older devices. Keep English resources in `values` and French in `values-fr`. Both ship together for offline switching.
- [ProfileNavigation](../app/src/main/java/org/ssmap/ProfileNavigation.kt) opens Community links through Android when tapped. [ProfileSettings](../app/src/main/java/org/ssmap/design/screens/profile/ProfileSettings.kt) presents the links below the privacy policy.
- [WorkoutDatabase.kt](../app/src/main/java/org/ssmap/WorkoutDatabase.kt) contains TrackingApp, the Room database and migrations. Compare [exported schemas](../app/schemas/org.ssmap.WorkoutDatabase/) before changing storage.

## Recording and routes

- [RecordingGps](../app/src/main/java/org/ssmap/RecordingGps.kt) checks GPS readiness while the departure panel is open in the foreground.
- [RecordingMetrics](../app/src/main/java/org/ssmap/RecordingMetrics.kt) defines the ordered display preferences and visible readings for live recording and the interactive editor. [RecordingPreferences](../app/src/main/java/org/ssmap/RecordingPreferences.kt) defines per-sport auto-pause lookup. [Appearance](../app/src/main/java/org/ssmap/Appearance.kt) stores application and map preferences. [MapAppearance](../app/src/main/java/org/ssmap/MapAppearance.kt) styles interactive 2D maps. [RecordingRoutes](../app/src/main/java/org/ssmap/RecordingRoutes.kt) ranks local departures and resolves typed library keys for the shared Profile picker. TrackerScreen loads the selected route locally and passes its geometry separately to the recording map.
- [RecordingService](../app/src/main/java/org/ssmap/RecordingService.kt) receives GPS fixes and persists workout data. Check [RecordingSegment](../app/src/main/java/org/ssmap/RecordingSegment.kt) for active time and distance across pauses and [WorkoutAnalysis](../app/src/main/java/org/ssmap/WorkoutAnalysis.kt) for derived metrics.

## Map and GPX

- Follow [PreparedGpx](../app/src/main/java/org/ssmap/PreparedGpx.kt) for the temporary route, [Itinerary](../app/src/main/java/org/ssmap/Itinerary.kt) for saved routes and online directions, and [GpxWorkout](../app/src/main/java/org/ssmap/GpxWorkout.kt) for completed imports.
- [RouteMapController](../app/src/main/java/org/ssmap/RouteMapController.kt) handles map interactions. [MapPresets](../app/src/main/java/org/ssmap/MapPresets.kt) applies styles and [OfflineMaps](../app/src/main/java/org/ssmap/OfflineMaps.kt) manages MapLibre regions. [OfflineArea](../app/src/main/java/org/ssmap/OfflineArea.kt) handles metadata and coverage. [OfflineViewport](../app/src/main/java/org/ssmap/OfflineViewport.kt) projects selections and saved bounds. [OfflineThumbnails](../app/src/main/java/org/ssmap/OfflineThumbnails.kt) persists private snapshots using the library renderer. OpenFreeMap supplies basemap tiles and Mapterhorn supplies terrain. [PlaceSearch](../app/src/main/java/org/ssmap/PlaceSearch.kt) sends search text to Photon. Online directions send endpoints to FOSSGIS.

## Profile and workout details

- [StravaArchive](../app/src/main/java/org/ssmap/StravaArchive.kt) checks the ZIP and English CSV, groups sports and compares departures. [StravaTracks](../app/src/main/java/org/ssmap/StravaTracks.kt) reads GPX and TCX and delegates FIT to the store source set. Only [Play](../app/src/play/java/org/ssmap/FitTrack.kt) uses Garmin. [F-Droid](../app/src/fdroid/java/org/ssmap/FitTrack.kt) triggers the unreadable-track fallback. ProfileRoute manages confirmation and private file cleanup.
- [LibraryArchive](../app/src/main/java/org/ssmap/LibraryArchive.kt) streams versioned local snapshots through private cache files. [ProfileRoute](../app/src/main/java/org/ssmap/ProfileRoute.kt) handles the document pickers. Restore validates the snapshot before merging through Room and MonthlyGoalStore in one transaction.

- [ProfileRoute](../app/src/main/java/org/ssmap/ProfileRoute.kt) connects the libraries and dashboard. [ProfileIdentity](../app/src/main/java/org/ssmap/ProfileIdentity.kt) stores optional identity separately in preferences. [ProfileLibrary](../app/src/main/java/org/ssmap/ProfileLibrary.kt) connects library rows and previews to detail actions.
- [WorkoutStatistics](../app/src/main/java/org/ssmap/design/screens/workout/WorkoutStatistics.kt) renders the workout summary. [WorkoutInsights](../app/src/main/java/org/ssmap/WorkoutInsights.kt) supplies [WorkoutBreakdown](../app/src/main/java/org/ssmap/design/screens/workout/WorkoutBreakdown.kt). Trace deletions from ProfileRoute through [MonthlyGoalStore](../app/src/main/java/org/ssmap/MonthlyGoalStore.kt) to Room and [MemoryDao](../app/src/main/java/org/ssmap/MemoryDao.kt) cascades.

## Replay and export

[WorkoutReplay](../app/src/main/java/org/ssmap/WorkoutReplay.kt) prepares playback data. [ReplayActivity](../app/src/main/java/org/ssmap/ReplayActivity.kt) connects Android controls to the [WebView renderer](../app/src/main/assets/replay/replay.js). Android controls playback time, pace, seeks and memory holds. The interactive renderer interpolates coordinates and edge progress from local timed samples between Android updates. It stops at the next hold or end of the route and freezes if synchronization stops.

Interactive route serialization overlaps WebView startup. The player draws the local trace first, then replaces the background style on the same map. Where WebView storage permits, it reuses the public OpenFreeMap style for up to an hour before applying appearance settings. Tile requests use normal HTTP caching. The private payload stays in memory and bypasses that cache.

For export, trace [VideoEditorRoute](../app/src/main/java/org/ssmap/VideoEditorRoute.kt), [privacy filtering](../app/src/main/java/org/ssmap/VideoPrivacy.kt) and [ReplayVideo](../app/src/main/java/org/ssmap/ReplayVideo.kt), which encodes frames with MediaCodec and writes MP4 with MediaMuxer. It uses a separate WebView and an export clock. See [memories and storage](replay-video.md#memories-and-storage) for private photo handling and cascade ownership.

## Verification

- For Android implementation changes, follow [SDK and JDK setup](building.md). Run `./gradlew :app:assembleDebug` and `./gradlew :app:testFdroidDebugUnitTest :app:testPlayDebugUnitTest :app:lintFdroidDebug :app:lintPlayDebug`. Unit tests live in [app/src/test](../app/src/test/). Compare [exported Room schemas](../app/schemas/org.ssmap.WorkoutDatabase/) and verify upgrades with stored workouts and itineraries before changing the database version.
- For replay asset changes, run `node --check app/src/main/assets/replay/replay.js` and `node scripts/test-replay-video.cjs`. These checks use a simulated map. Consult [replay tasks](tasks.md#replay-and-export) before device export checks.
- For the [survey generator](forms/sondage-google-forms.gs), run `node --check < docs/forms/sondage-google-forms.gs`. Use Google Apps Script to run the generator.
- For documentation changes, run `node scripts/check-docs.cjs` and review factual consistency. Use the README for the public overview and the user and build guides for detailed instructions. Product behavior belongs in specifications. Use the task register for the current handoff and archive dated evidence.

## Historical records

- [Profile delivery](history/profile-plan.md#delivery-checkpoints) covers P01–P12, later dashboard changes, migrations and emulator evidence.
- [Replay checkpoints](history/replay-progress.md) cover foreground export integration and interactive P1–P8 measurements. The [original export plan](history/replay-plan.md#dependencies-and-acceptance) records its milestones and acceptance gates.
- [MP4 device evidence](history/replay-export-checks.md#presentation-verification-on-2026-12-13) has decoded frame counts, timings and hardware limits.
- [Initial survey findings](history/product-research.md) link to the survey responses.
