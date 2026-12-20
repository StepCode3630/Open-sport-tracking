# Editing the Android interface

Open the repository root in Android Studio, sync Gradle, select the app's debug variant and build once. Open [ProfileLibrary.kt](../app/src/main/java/org/ssmap/ProfileLibrary.kt) in **Split** mode. Find `WorkoutCardPreview`, then jump to `LibraryCard` in the same file. Change the padding around the title and refresh the preview. Check the collapsed and expanded versions before keeping the change.

Edit the composable called by the preview. Changes inside a function ending in `Preview` or in [DesignPreview.kt](../app/src/main/java/org/ssmap/DesignPreview.kt) only affect examples. The preview annotations request French, light and dark variants at 390 dp and a 320 dp variant with 150% text. Search for `@ScreenPreview` or `@ComponentPreview` to find the whole collection.

## Where to edit

Use **Navigate → File** with these names under [org/ssmap](../app/src/main/java/org/ssmap/).

| Area | Files and entry points |
| --- | --- |
| Shared style | [colors.xml](../app/src/main/res/values/colors.xml) for the palette, [TrackingTheme.kt](../app/src/main/java/org/ssmap/TrackingTheme.kt) for roles, typography, shapes and spacing |
| Bottom navigation, recording, workout detail | [TrackerScreen.kt](../app/src/main/java/org/ssmap/TrackerScreen.kt) · AppNavigation, RecordingMap, StartControls, CurrentWorkout, WorkoutDetails |
| Sport selection | SportPicker.kt |
| Map, search, directions, GPS and compass | RouteMapScreen.kt, PlaceSearch.kt, ItineraryPanel.kt, MapViewport.kt |
| Profile home, tabs, settings, identity and photo | [ProfileNavigation.kt](../app/src/main/java/org/ssmap/ProfileNavigation.kt) · ProfileTop, ProfileHeader, ProfileTabs, ProfileEditor. Also ProfileIdentity.kt and ProfilePhotoViewer.kt |
| Workouts, itineraries and favorites | ProfileLibrary.kt · LibraryCard. LibraryTools.kt, LibraryDisplay.kt and LibraryMap.kt cover filters, metrics and traces. ProfileScreen.kt shows retention controls |
| Dashboard | StatisticsDashboard.kt · DashboardContent. DashboardCharts.kt, DashboardAnalysis.kt, DashboardEditor.kt and ActivityCalendar.kt cover the blocks |
| Goals and records | ProfileGoals.kt, GoalEditor.kt, ProfileRecords.kt and ProfileTargets.kt |
| Workout analysis | WorkoutStatistics.kt, WorkoutBreakdown.kt, WorkoutExplorer.kt, WorkoutMap.kt and WorkoutOverlay.kt |
| Memories | MemoryGallery.kt, MemoryEditor.kt, MemoryTrack.kt and MapMemoriesDialog.kt |
| Replay | ReplayActivity.kt · ReplayHeader, ReplayPanel and PlaybackButtons. ReplayOptions.kt and ReplayTimeline.kt cover metrics and playback |
| Video | VideoEditor.kt and VideoPreview.kt |

## Local and shared changes

Change a single modifier for a local adjustment. To change repeated spacing, use **Find Usages** on a Spacing value first. Directional insets, custom shapes, chart geometry and touch targets can have their own dimensions. The palette also supplies colors outside Compose. Check both themes on the phone after a shared change.

Keep the inputs, callbacks, semantics and French resources intact when changing layout. Ask the agent to add any new data, actions, states or fixtures. The agent maintains the preview setup and integration tests.

## Preview boundaries

Previews use synthetic data. Actions can be inert. Some examples isolate one state of a screen. The preview gallery does not connect to a workout database. MapLibre, the replay WebView and video playback use stand-ins. Check positioning, gestures, keyboard, system bars, live data and native rendering in the running app before shipping.

If Split is empty, check the debug variant, sync Gradle, rebuild and refresh. Run the [Android checks](../AGENTS.md#development-and-testing) after editing. Compilation checks the preview code but cannot verify the Android Studio renderer.
