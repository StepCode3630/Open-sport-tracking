# Edit the Android interface

Start with [ActivityCard.kt](screens/profile/ActivityCard.kt). Open it in Android Studio **Split** mode. In `LibraryCard`, change the title column's `padding(top = 10.dp, bottom = 4.dp)`. Refresh and compare `WorkoutCardPreview` and `ExpandedCardPreview` in the same file.

Edit the composable called by the preview to change the app. Functions ending in `Preview` and the [sample data](preview/DesignPreview.kt) only affect examples.

## Shared style

- [colors.xml](../../../../res/values/colors.xml) holds the shared application, map and chart colors. Android and replay also use this palette. Keep the resource names.
- [Colors.kt](theme/Colors.kt) assigns light and dark roles such as `primary`, `surface` and `onSurface`.
- [Spacing.kt](theme/Spacing.kt) defines shared gaps and padding. Use **Find Usages** to see which elements will move. Edit a local modifier for a single element.
- [Typography.kt](theme/Typography.kt) and [Shapes.kt](theme/Shapes.kt) define the regular and outdoor type scales and shared corners. [MapPreview.kt](theme/MapPreview.kt) tones cached daylight images before overlays. [Theme.kt](theme/Theme.kt) applies the theme. Each file previews the same dashboard block.

## Find a screen

| Area | Open in Split |
| --- | --- |
| Onboarding | [Pager and previews](screens/onboarding/OnboardingScreen.kt) · [Welcome](screens/onboarding/WelcomePage.kt) · [Sports](screens/onboarding/SportSelectionPage.kt) · [Discovery](screens/onboarding/DiscoveryPage.kt) · [History](screens/onboarding/HistoryPage.kt) |
| Shared controls | [Primary button](components/PrimaryButton.kt) · [Map appearance](components/MapSettings.kt) · [Navigation](components/Navigation.kt) · [Map controls](components/MapControls.kt) · [Metrics](components/Metrics.kt) · [Sport picker](components/SportPicker.kt) · [Sport icons](components/SportIcon.kt) |
| Recording | [Recording screen and controls](screens/recording/RecordingScreen.kt) · [Panel handle](screens/recording/ResizablePanel.kt) · [Interactive metric editor](screens/recording/MetricEditor.kt) · [Route picker and pause help](screens/recording/RecordingOptions.kt) |
| Map | [Map screen](screens/map/MapScreen.kt) · [Zoom and scale](screens/map/ZoomControls.kt) · [Offline cards](screens/map/OfflineCards.kt) · [Offline selection and overview](screens/map/OfflineOverlay.kt) · [Style previews](screens/map/MapStyleSheet.kt) · [Search](screens/map/PlaceSearchBar.kt) · [Itinerary](screens/map/ItineraryPanel.kt) · [GPX panel](screens/map/GpxPanel.kt) · [Memories](screens/map/MapMemoriesDialog.kt) |
| Profile | [Home and tabs](screens/profile/ProfileScreen.kt) · [Header](screens/profile/ProfileHeader.kt) · [Avatar](screens/profile/Avatar.kt) · [Identity](screens/profile/IdentityEditor.kt) · [Settings](screens/profile/ProfileSettings.kt) |
| Workouts, itineraries and favorites | [List](screens/profile/ActivityList.kt) · [Card](screens/profile/ActivityCard.kt) · [Trace](screens/profile/RouteTrace.kt) · [Filters](screens/profile/LibraryTools.kt) · [Display options](screens/profile/LibraryOptions.kt) · [Actions](screens/profile/WorkoutActions.kt) |
| Goals and records | [Goals](screens/profile/Goals.kt) · [Editor](screens/profile/GoalEditor.kt) · [Progress](screens/profile/Progress.kt) · [Records](screens/profile/Records.kt) |
| Statistics | [Dashboard](screens/statistics/StatisticsDashboard.kt) · [Charts](screens/statistics/DashboardCharts.kt) · [Analysis](screens/statistics/DashboardAnalysis.kt) · [Editor](screens/statistics/DashboardEditor.kt) · [Calendar](screens/statistics/ActivityCalendar.kt) |
| Workout | [Details](screens/workout/WorkoutDetails.kt) · [Statistics](screens/workout/WorkoutStatistics.kt) · [Breakdown](screens/workout/WorkoutBreakdown.kt) · [Explorer](screens/workout/WorkoutExplorer.kt) · [Map](screens/workout/WorkoutMapControls.kt) · [Track](screens/workout/TrackControls.kt) |
| Memories | [Gallery](screens/memories/MemoryGallery.kt) · [Photo viewer](screens/memories/PhotoViewer.kt) · [Editor](screens/memories/MemoryEditor.kt) · [Track](screens/memories/MemoryTrack.kt) |
| Replay | [Player](screens/replay/ReplayPlayer.kt) · [Options](screens/replay/ReplayOptions.kt) · [Timeline](screens/replay/ReplayTimeline.kt) |
| Video | [Editor](screens/video/VideoEditor.kt) · [Render progress](screens/video/RenderProgress.kt) · [Player](screens/video/VideoPlayer.kt) |

Keep the inputs, callbacks, accessibility semantics and French string references intact when editing the layout. The agent handles new data, actions, native views and preview fixtures. See the [Split setup and checks](../../../../../../../docs/design-guide.md).
