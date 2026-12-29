# Editing the Android interface

Open the repository root in Android Studio, sync Gradle, select the app's debug variant and build once. In the Project view, open [design/](../app/src/main/java/org/ssmap/design/README.md) under `app/src/main/java/org/ssmap/`. The folder index links to every screen, shared component and theme file.

Use **Navigate → File** to open [ActivityCard.kt](../app/src/main/java/org/ssmap/design/screens/profile/ActivityCard.kt) in **Split** mode. Change the title padding in `LibraryCard`, refresh and check both collapsed and expanded cards. The layout renders in the app and the examples. Edits inside preview functions only affect the examples.

Search for `@ScreenPreview` or `@ComponentPreview` to find all previews. [DesignPreview.kt](../app/src/main/java/org/ssmap/design/preview/DesignPreview.kt) requests French, light and dark variants at 390 dp and a 320 dp variant with 150% text.

## Ownership and layout

The user owns visual decisions. Preserve existing edits and get approval before changing an existing design unless the user requested it. Flag accessibility concerns. Agents maintain data, actions, platform integration, previews and checks.

Keep Compose layouts under `design/theme`, `design/components` and `design/screens`. Pass state, callbacks and native content into layouts. Keep business logic, persistence, device access and platform integrations outside `design`. Use [colors.xml](../app/src/main/res/values/colors.xml) for the shared palette.

Give each main surface and reusable visual component a same-file `@ScreenPreview` or `@ComponentPreview`. Show internal elements in their parent preview. Reuse production composables, the app theme and [synthetic data](../app/src/main/java/org/ssmap/design/preview/DesignPreview.kt). Keep storage, GPS, network and media out of previews. Render real controls over stand-ins for native maps, WebView and video. Update the screen index and this guide when entry points change.

## Local and shared changes

Open [AssistantScreen.kt](../app/src/main/java/org/ssmap/design/screens/profile/AssistantScreen.kt) for the disconnected chat and AI settings previews. Check both settings entry points. Verify [Aurora](../app/src/main/java/org/ssmap/design/screens/profile/AssistantGradient.kt) on device during typing, waiting and reply arrival in both themes. Previews show the simplified gradient.

For the [statistics editor](../app/src/main/java/org/ssmap/design/screens/statistics/DashboardEditor.kt), check long-press entry, handle dragging, auto-scroll, undo, compact ordering and tap alternatives. Verify configuration previews and copy/reset previews against the live dashboard. Include hidden blocks, empty periods, Records and Objectifs. Verify renamed blocks, section boundaries, template replacement and the two-column fallback below 360 dp or above 1.15 font scale.

For [recording controls](../app/src/main/java/org/ssmap/design/screens/recording/RecordingScreen.kt), check the [shared handle](../app/src/main/java/org/ssmap/design/screens/recording/ResizablePanel.kt) at both departure heights and all three heights during recording, pause and editing. Verify slow dragging, flings, taps, haptics and TalkBack expand and collapse actions. At a large text size, verify that the detail area scrolls and Démarrer, Pause, Reprendre and Terminer stay reachable. Check the route line, recorded trace and GPS marker together on the map in both themes and in higher contrast. [MetricEditor](../app/src/main/java/org/ssmap/design/screens/recording/MetricEditor.kt) previews the recording panel with sample values. Check long-press swaps, tap selection, all heights, undo and per-sport drafts. See the [panel backlog](tasks.md#recording-panel-backlog) for follow-up work. [RecordingOptions](../app/src/main/java/org/ssmap/design/screens/recording/RecordingOptions.kt) previews automatic pause help and the route picker. Check Suggestions, Itinéraires and Sorties with and without GPS, then verify selection, clearing and framing on the recording map. [MapSettings](../app/src/main/java/org/ssmap/design/components/MapSettings.kt) provides the same appearance controls in Profile, Map and Record. Check outdoor mode with large text and verify the previous contrast setting is restored on exit.

The [map style picker](../app/src/main/java/org/ssmap/design/screens/map/MapStyleSheet.kt) uses bundled WebP previews. When changing [map presets](../app/src/main/java/org/ssmap/MapPresets.kt), refresh both appearances in [drawable-nodpi](../app/src/main/res/drawable-nodpi). The reference view is Kirchenfeld, Bern (46.9425, 7.4495, zoom 14.4, north up). Capture the same area for all five styles without user overlays. The current 540 × 300 previews use a 1332 × 740 crop at (6, 1100) from a 1344 × 2992 map snapshot at 480 dpi.

For [zoom and scale controls](../app/src/main/java/org/ssmap/design/screens/map/ZoomControls.kt), check the vertical and horizontal layouts with a GPX panel open. Verify tap, hold, pinch and scale changes on Android.

For downloaded areas, open [OfflineCards](../app/src/main/java/org/ssmap/design/screens/map/OfflineCards.kt) and [OfflineOverlay](../app/src/main/java/org/ssmap/design/screens/map/OfflineOverlay.kt). The preview uses a stand-in for the map. Check the projected frame, route alignment and saved images on Android.

For map memories, [MapMemoriesDialog](../app/src/main/java/org/ssmap/design/screens/map/MapMemoriesDialog.kt) previews the settings sheet content, anchored carousel and list. [PhotoViewer](../app/src/main/java/org/ssmap/design/screens/memories/PhotoViewer.kt) is shared with the gallery. Check pinch, double-tap, pan and swipe dismissal at original size. Tap a caption to check that only the photo appears on black. Swipe to return to the same page. Verify that tapping a standalone note does nothing. Check the bubble above and below the pin, the compact layout and the off-screen direction indicator while moving the map on Android. Swipe between notes and photos at the same point to check that the frame stays still. Check the pin-in-target control on both the bubble and the edge indicator. The close button should stay fixed during swipes. Recenter from a distant region and from a close street view to check the minimum zoom, selected page and bubble clearance.

Change a single modifier for a local adjustment. To change repeated spacing, use **Find Usages** on a Spacing value first. Directional insets, custom shapes, chart geometry and touch targets can have their own dimensions. The palette also supplies colors outside Compose. Check both themes on the phone after a shared change.

Keep the inputs, callbacks, semantics and French resources intact when changing layout. Ask the agent to add any new data, actions, states or fixtures. The agent maintains the preview setup and integration tests.

## Preview boundaries

Previews use synthetic data. Actions can be inert. Some examples isolate one state of a screen. The preview gallery uses placeholders for stored photos, MapLibre, the replay WebView and video playback. Check positioning, gestures, keyboard, system bars, live data and native rendering in the running app before shipping.

If Split is empty, check the debug variant, sync Gradle, rebuild and refresh. Run the [Android checks](architecture.md#verification) after editing. Compilation checks the preview code but cannot verify the Android Studio renderer.
