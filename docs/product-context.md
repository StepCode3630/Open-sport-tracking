# Product specifications

Use the [architecture guide](architecture.md#where-to-start) to select a section. See [open tasks and decisions](tasks.md) for release checks and backlog.

## Platform and navigation

- Build an open-source Android app in French and English, compatible with Android 10 and later. Store recorded activities and history on the device. Use an original interface.
- Default to French on French-language phones and English otherwise. Offer Français and English in Profile settings, apply the selection immediately and retain it offline. Localize accessibility labels, dates, numbers, recording notifications, replay and video overlays. Keep metric units, user content and interchange formats unchanged.
- Offer Community links at the bottom of Profile settings in English and French. Open GitHub only after the user taps to star the project, report a bug, request a feature or view the source. Show a localized message if Android cannot open the link. Add a donation link only when the owner supplies a verified destination.
- Share map appearance between Map, Record, Profile, workout analysis and interactive replay. Provide an independent map theme, app-wide enhanced contrast and outdoor mode. Keep export settings specific to each presentation.
- Use three bottom navigation tabs. Map supports online city and address search. In Carte, show zoom controls with the current level and a dynamic metric scale by default. Remember visibility for each independently. Record prioritizes the live map with recording controls in a bottom panel. Profile lists completed workouts and allows changing their sport or deleting them after confirmation.
- In Map and Record, draw the map behind the controls and keep the tab bar visible over it. The 3D player fills the screen with its own back, playback, and recenter controls.

## First launch

- Offer a skippable introduction on new installations. Resume an unfinished step even after a successful import. Open or interrupted activities, pending device actions and read failures take priority. Do not present the tour automatically on upgrades or after completion.
- Show language and welcome, recording favorites, discovery with optional 3D demo, then direct [archive imports](#local-activity-migration) and additive local restore. Keep the whole tour skippable offline. Ask for location and notifications only through the existing recording flow.
- Start the sport page with cycling checked. Save all checked sports as recording favorites at completion. Skipping on the welcome page leaves favorites untouched. Keep the single sport in Profile identity independent. Reviewing from Profile settings never changes sport preferences. Language changes and confirmed imports remain real.
- Load the synthetic GPX only on request. Keep the demo separate from recorded workouts and prepared routes. The cover is local, while interactive terrain needs available map data.

## Recording

- Record cycling, running, and walking without a destination or an internet connection. Support manual pause, resume, and finish. Keep recording when the screen is locked and exclude paused time. Show current speed, distance traveled, and active time by default, with configurable metrics.
- Prefill Record with the last sport started or resumed on this device, then the first remaining onboarding selection, then cycling. Explain precise location when requesting it. Distinguish following a GPX on Map from importing a completed workout in Profile.
- Use consistent pictograms alongside the labels for cycling, running and walking across the app. Reuse the cycling and walking pictograms for their routing profiles.
- Show GPS readiness and estimated accuracy before departure. Allow starting while the app is searching for a fix. Emphasize current speed during recording and keep distance and active time visible below it. Offer finish when paused or after an interruption, and confirm with distance and active time before saving.
- Warn after 15 seconds without a new GPS fix while the timer runs, once the current segment has received a fix. Clear the warning on recovery or pause. When reopening an interrupted workout, explain that recorded points are preserved and offer resume and finish.
- Provide haptic feedback on recording transitions, a touch lock with long-press release and opt-in automatic pause and resume per sport. Offer an explanation of automatic pause before departure. Manual pauses override motion detection. Start a new track segment after each pause.
- Share one draggable handle across departure, recording, pause and the metric editor. Offer two departure heights and compact, standard and expanded recording panels. Keep controls available at each height. Save three ordered metrics per sport and show other metrics in the expanded panel. Use pace for running and distance as the primary default for walking.
- Choose a saved itinerary or a completed workout with a usable track from Record before departure. Share the Profile library and support GPX route import. Rank up to ten distinct suggestions for the selected sport by nearby favorites, other nearby starts, remaining favorites and recent workouts. Use straight-line radii of 2 km walking, 5 km running and 15 km cycling. Include foot routes for walking and running and GPX routes for any sport. Display it as a separate dashed line beside the recorded trace, including offline. Keep the selection until it is changed or cleared.
- From the Map route card, prepare recording without starting the timer or replacing an open workout’s route. Disclose local saving for temporary or reversed routes. Show offline map coverage before departure. With a fresh position during recording, show remaining distance along the selected track or the same off-route indication as GPX following.
- During recording, show the current GPS position and draw the recorded track on a map alongside the live metrics. Display the track and metrics when the basemap is unavailable.
- In Record, allow folding departure settings while keeping GPS and start controls visible. Preview the three configured metrics. Make the dark basemap readable beside the panel.

## Workout details and analysis

- After recording, show the route on a real map and provide activity statistics and charts, including average speed, elevation gain, and where speed and elevation changed. Replay the route on a 3D map with terrain, place names, and changing metrics. Share an image of the route with optional statistics.
- Place the play button at the bottom right of the saved track preview. Move video creation into the workout overflow menu.
- Show distance, active time, average speed and elevation gain, with elevation loss, peak speed and interactive altitude and speed charts below. Filter the maximum speed with a three-sample median. Smooth isolated altitude spikes and require a 3 m reversal for elevation totals across the workout, replay and video.
- Use min/km for running and km/h for cycling and walking in workout details. Offer 500 m, 1, 2, 5 and 10 km splits and custom distances. Default to 5 km cycling and 1 km otherwise. Compare complete fixed intervals separately from the fastest continuous 1 and 5 km efforts. Use the replay grade window and a 3% threshold for the distance-weighted uphill average.
- Open full-screen analysis from either workout chart. Synchronize the curves, position marker, speed or pace, altitude and grade. Start with the entire route visible and let the user turn on camera follow. Do not interpolate across track breaks.
- Offer gold, speed, grade and altitude traces on both workout maps. Use blue, gold and orange with speed thresholds at 80% and 120% of average, grade thresholds at ±3% inclusive and altitude thirds. Optional pins mark departure, arrival, summit, fastest speed or pace and maximum smoothed grade.
- Show terrain by distance and speed or pace by active time. Use 10 km/h buckets for cycling, 2 km/h for walking and 1 min/km for running.
- Import a standalone GPX from Profile and save it on the device as a completed workout.
- Offer a constant-speed 3D flyover for GPX imports without usable timestamps. Identify recorded GPS speed and constant animation speed in the workout details and the player.

## Map and route following

- For the next trial, open a prepared GPX route and show its line and the current GPS position on the map. Preview and name a framed area or the area around a GPX before downloading. Show local thumbnails, storage per area, a coverage overview and GPX coverage across saved areas. Support renaming, refreshing and confirmed deletion.
- Show a place card with address and straight-line distance in Map. Plan a route from GPS, a place, or a map point, swap endpoints, and calculate online with Bike or On foot profiles during the trial. Save the route on the phone in Profile → Itineraries and reopen it for offline GPS following.

## Confirmed product direction

- License the app under the [GNU General Public License version 3](../LICENSE) (`GPL-3.0-only`).
- Load maps on demand when connected. Let users download a region before or after a ride for offline viewing. This supersedes the earlier trace-only map and no-network assumptions. Recorded activities stay on the device.
- Provide a compass on every interactive map, including route planning and following, live recording, workout details, full-screen analysis, and 3D replay. Label north with N and south with S. Tapping the compass puts north at the top of the map.
- Show distance, average speed, elevation gain, and other standard metrics by week, month, or custom date range.
- Export finished workouts as GPX 1.1 tracks from Profile using the Android document picker. Preserve track breaks and omit placeholder timestamps for untimed imports.
- Extend prepared-route following after the first personal trial. Changing destinations can trigger a recalculation during recording. Calculate routes on the phone after downloading regional routing data, with offline destination search and recalculation within coverage where feasible.

## Profile

See the [Profile specification](profile-spec.md) for the confirmed rules and deferred features.

## Local activity migration

- Offer English Strava ZIP import from onboarding and Profile settings. Process the selected [account archive](https://support.strava.com/en-us/articles/15401919-how-do-i-export-my-strava-data) locally without a backend, sign-in or OAuth.
- Group road, gravel and mountain bike activities with cycling, trail runs with running and hikes with walking. Show the original type in the preview. Exclude unsupported sports. Keep supported activities without GPS and flag unreadable or missing tracks. Read GPX and TCX in both builds, including gzip. Decode FIT and FIT.gz only on Google Play. On F-Droid, flag FIT tracks and keep the activity summary.
- Require explicit confirmation after showing the activities, unavailable files, unsupported sports and likely duplicates. Allow individual selection. Preselect valid activities except repeated IDs in the file and same-sport departures within one minute. Identify the matching saved workout or archive entry and allow explicit inclusion. Recheck before completing the atomic import. See [usage and limits](user-guide.md#import-a-strava-archive).

## Motion and accessibility

- **GPS banner:** on the map, before departure and during recording, reveal the banner smoothly, transition from dark blue to gold with a checkmark when a fix arrives, then collapse it after the four-second confirmation. The departure panel shows accuracy and any location action required.
- **recording controls:** briefly transition the controls and statistics between start, pause, and resume states. After finishing, close the panel before opening the workout. Keep actions responsive during transitions.
- **completed workout:** frame the route on the map and reveal its gold line from start to finish when the workout opens. Keep the statistics immediately accessible.
- **map search and location:** move the camera smoothly to a selected place or GPS position and briefly mark the destination. A map gesture interrupts the movement.
- **navigation:** move the gold selection indicator to the selected tab and briefly transition the content while keeping navigation in place.
- **3D replay:** move and tilt the camera towards the track when playback opens, and move smoothly to the current position on recenter. Keep the recorded-speed or constant-speed label visible.
- **favorites and import:** give the favorite star a brief scale change and show import progress followed by a short confirmation.

Respect Android's reduced-animation setting and verify map and 3D performance on a physical phone.

## Interactive replay

- Load the terrain for the initial replay over the internet. Recorded GPS points and playback statistics stay on the device.

- **Smooth cinematic camera.** Follow the route with smooth movement and anticipate turns. Anchor the view to the displayed terrain at the marker. Check for intervening ridges, tilt toward an overhead view to keep the marker visible, then gradually restore the usual angle. Leave free exploration under user control.
- **Progressive route line.** Distinguish the completed section from the remaining route and mark the start and finish.
- **Interactive elevation chart.** Sync the chart with playback and let users scrub to a point on the route.
- **Player layout.** Group live metrics, the timeline, and playback controls while keeping the map visible and the speed mode clear.
- **Adjustable playback speed.** Let users change the playback pace during the flyover. Start each replay in Auto. Tap to cycle through Auto, Rapide, Très rapide, Réel and Lent. Long press to see estimated durations and select a mode. Auto uses the export distance formula, Rapide takes half as long, Très rapide a quarter (at least five seconds) and Lent twice as long. In Réel, use recorded active time or estimate 5 km/h walking, 10 km/h running and 20 km/h cycling for untimed tracks.
- **Opening and closing sequences.** Preview the route before playback and return to an overview with a summary at the end. Respect Android's reduced-animation setting.
- **Customizable metrics.** Let users choose which available statistics to display during playback.
- **Camera modes.** Offer cinematic follow, an overhead view, and free exploration.
- **Route highlights.** Mark points of interest such as the highest elevation or the halfway point when the data supports them.
## Video export and memories

The [foreground exporter](replay-video.md#how-it-works) renders a silent MP4 and defines the duration formula and defaults. Offer Rapide, Équilibré (default) and Qualité with the [confirmed settings](user-guide.md#export-a-replay-video). Prioritize reliability on long rides, then speed at unchanged quality. Estimate file size before rendering and time remaining during rendering.

- Include an overview with sport, known date and distance, descent, follow with highlights, ascent and summary within the automatic duration. Scene timing and default settings were delegated. The [export notes](replay-video.md) document the choices.
- Support portrait, landscape and square. Provide customizable cinematic, performance, minimal and memories presets. Include map theme, line color and thickness, camera, transitions, metrics, highlights and an optional app logo.
- Keep optimized private photos per workout. Suggest with permission, confirm placement, allow manual placement, notes and a gallery. Use independent, opt-in markers and proximity previews on [Carte](user-guide.md#add-memories-to-a-workout). Open tapped markers in a map bubble and group overlapping hits in a swipeable carousel. Tapping a photo or its caption opens the photo alone full screen with the same zoom and pan gestures as gallery thumbnails. Swipe at original size or use Back to close. Confirm before discarding unsaved edits. Standalone notes have no tap action. Persist their settings and shared filters by workout, sport, date range, category and media type. Use the foreground GPS position for proximity. Anchor the preview to the memory and indicate its direction when off screen. Recenter only on request from the bubble or edge indicator. Zoom in to street level unless already closer, retain the selected page and place the pin slightly below center. Deleting a memory or workout removes the private copy. Keep originals intact.
- Start with no memories selected in the player or video. Select each individually. Reserve three seconds per memory within the automatic clip and show the limit.
- Create, edit, duplicate and delete named presentations per workout. Play the actual rendered MP4 before saving or sharing that same file.
- Optional privacy radii of 200, 500 or 1,000 m around both endpoints exclude every passage through either zone. Recalculate statistics, exclude all memories and keep the underlying basemap. Default off.
- Keep rendering in the foreground. See [replay tasks](tasks.md#replay-and-export) for paused device tests and deferred background work. Manual duration, audio, personal video clips and capture during recording remain outside this scope.
