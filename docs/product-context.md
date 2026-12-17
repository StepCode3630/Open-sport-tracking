# Open sport tracking product context

## Confirmed first release

- Build an open-source Android app in French, compatible with Android 10 and later. Store recorded activities and history on the device. Use an original interface.
- Record cycling, running, and walking without a destination or an internet connection. Support manual pause, resume, and finish. Keep recording when the screen is locked and exclude paused time. Show current speed, distance traveled, and active time by default, with configurable metrics.
- During recording, show the current GPS position and draw the recorded track on a map alongside the live metrics. Display the track and metrics when the basemap is unavailable.
- After recording, show the route on a real map and provide activity statistics and charts, including average speed, elevation gain, and where speed and elevation changed. Replay the route on a 3D map with terrain, place names, and changing metrics. Share an image of the route with optional statistics.
- Place the play button at the bottom right of the saved track preview. Move video creation into the workout overflow menu.
- Show distance, active time, average speed and elevation gain, with elevation loss, peak speed and interactive altitude and speed charts below. Filter the maximum speed with a three-sample median. Smooth isolated altitude spikes and require a 3 m reversal for elevation totals across the workout, replay and video.
- Use min/km for running and km/h for cycling and walking in workout details. Offer 500 m, 1, 2, 5 and 10 km splits and custom distances. Default to 5 km cycling and 1 km otherwise. Compare complete fixed intervals separately from the fastest continuous 1 and 5 km efforts. Use the replay grade window and a 3% threshold for the distance-weighted uphill average.
- Open full-screen analysis from either workout chart. Synchronize the curves, position marker, speed or pace, altitude and grade. Start with the entire route visible and let the user turn on camera follow. Do not interpolate across track breaks.
- Offer gold, speed, grade and altitude traces on both workout maps. Use blue, gold and orange with speed thresholds at 80% and 120% of average, grade thresholds at ±3% inclusive and altitude thirds. Optional pins mark departure, arrival, summit, fastest speed or pace and maximum smoothed grade.
- Show terrain by distance and speed or pace by active time. Use 10 km/h buckets for cycling, 2 km/h for walking and 1 min/km for running.
- Load the terrain for the initial replay over the internet. Recorded GPS points and playback statistics stay on the device.
- For the next trial, open a prepared GPX route and show its line and the current GPS position on the map. Download the area currently visible on the map for offline use.
- Use three bottom navigation tabs. Map supports online city and address search. Record prioritizes the live map with recording controls in a bottom panel. Profile lists completed workouts and allows changing their sport or deleting them after confirmation.
- In Map and Record, draw the map behind the controls and keep the tab bar visible over it. The 3D player fills the screen with its own back, playback, and recenter controls.
- Import a standalone GPX from Profile and save it on the device as a completed workout.
- Offer a constant-speed 3D flyover for GPX imports without usable timestamps. Identify recorded GPS speed and constant animation speed in the workout details and the player.
- Show a place card with address and straight-line distance in Map. Plan a route from GPS, a place, or a map point, swap endpoints, and calculate online with Bike or On foot profiles during the trial. Save the route on the phone in Profile → Itineraries and reopen it for offline GPS following.
- Animate GPS banner transitions and the recording controls, including closing the recording panel after a workout is saved.

## Confirmed product direction

- License the app under the [GNU General Public License version 3](../LICENSE) (`GPL-3.0-only`).
- Load maps on demand when connected. Let users download a region before or after a ride for offline viewing. This supersedes the earlier trace-only map and no-network assumptions. Recorded activities stay on the device.
- Provide a compass on every interactive map, including route planning and following, live recording, workout details, full-screen analysis, and 3D replay. Label north with N and south with S. Tapping the compass puts north at the top of the map.
- Show distance, average speed, elevation gain, and other standard metrics by week, month, or custom date range. The release for the period dashboard is open.
- Export finished workouts as GPX 1.1 tracks from Profile using the Android document picker. Preserve track breaks and omit placeholder timestamps for untimed imports.
- Extend prepared-route following after the first personal trial. Changing destinations can trigger a recalculation during recording. Calculate routes on the phone after downloading regional routing data, with offline destination search and recalculation within coverage where feasible.

## Profile redesign

The [Profile specification](profile-spec.md) records confirmed decisions for identity, navigation, libraries, statistics, records, goals and deletion. The [delivery plan](profile-plan.md) tracks dependencies, estimates and verification. The dashboard scope is confirmed. Release timing remains open.

### Profile decisions still open

Resolve each question before implementing the dependent behavior. Keep independent lots moving.

- **P03/P06** — Agree on week start, time zone and workouts crossing midnight. Define average frequency, best pace window and handling of partial timestamps. Only all-time distance is confirmed for undated GPX totals.
- **P04/P05** — Choose itinerary grouping, sort fields, filters and available summary metrics. Saved routes lack a creation date at baseline. Check real basemap performance before choosing a preview technique.
- **P09/P11** — Confirm record presets, ties, continuity across pauses and fallback after removal. Retained records have only value, date and sport. Decide how to distinguish events such as 5 km and 10 km without retaining workout data.
- **P10** — Invalid GPX imports are excluded from goals. Define validity per metric. Matching month, coherent timing, sufficient data and duplicate checks are proposed criteria. Performance plausibility checks have not been agreed. Confirm goal sport selection and treatment of late imports before closing a month.
- **P11** — Confirm retention checkbox defaults and how to preserve distinct active days when only some contributions are retained.

## Planned local activity migration

- After the first personal trial, offer an optional Strava history import on first launch. The user downloads their [Strava account archive](https://support.strava.com/en-us/articles/15401919-how-do-i-export-my-strava-data) from Strava, then selects the ZIP on the phone. The app imports the archive offline without a backend, an app account, or OAuth. This is a one-time transfer of the selected archive.
- The confirmed scope covers the English-language archive, its activity metadata, activities without GPS, and available GPX, FIT, and TCX tracks.
- The proposed flow lets users skip onboarding import and return to it from Profile. Before saving, it previews the activities and reports duplicates or entries that cannot be imported. Activities without GPS appear in the history with their available statistics.
- Consider file-based imports from other providers later. The next provider, additional archive languages, and duplicate handling are open decisions.

## Animation proposals

These ideas are saved for later consideration. The priorities are suggestions.

- **High — GPS banner (implemented):** reveal the banner smoothly, transition from dark blue to gold with a checkmark when a fix arrives, then collapse it after the existing four-second confirmation.
- **High — recording controls (implemented):** briefly transition the controls and statistics between start, pause, and resume states. After finishing, close the panel before opening the workout. Keep actions responsive during transitions.
- **Medium — completed workout (implemented):** frame the route on the map and reveal its gold line from start to finish when the workout opens. Keep the statistics immediately accessible.
- **Medium — map search and location (implemented):** move the camera smoothly to a selected place or GPS position and briefly mark the destination. A map gesture interrupts the movement.
- **Medium — navigation (implemented):** move the gold selection indicator to the selected tab and briefly transition the content while keeping navigation in place.
- **Medium — 3D replay (implemented):** move and tilt the camera towards the track when playback opens, and move smoothly to the current position on recenter. Keep the recorded-speed or constant-speed label visible.
- **Low — favorites and import (implemented):** give the favorite star a brief scale change and show import progress followed by a short confirmation.

The suggested starting point is the GPS banner, recording controls, and map framing. Respect Android's reduced-animation setting and verify map and 3D performance on a physical phone.

## 3D replay development order

Items 1–9 are available in the interactive player. Item 10 builds on the [foreground prototype](replay-video.md) introduced in commit `6bbc562`.

1. **Smooth cinematic camera.** Follow the route with smooth movement, anticipate turns, and adjust framing as the route changes.
2. **Progressive route line.** Distinguish the completed section from the remaining route and mark the start and finish.
3. **Interactive elevation chart.** Sync the chart with playback and let users scrub to a point on the route.
4. **Player layout.** Group live metrics, the timeline, and playback controls while keeping the map visible and the speed mode clear.
5. **Adjustable playback speed.** Let users change the playback pace during the flyover. Start each replay in Auto. Tap to cycle through Auto, Rapide, Très rapide, Réel and Lent. Long press to see estimated durations and select a mode. Auto uses the export distance formula, Rapide takes half as long, Très rapide a quarter (at least five seconds) and Lent twice as long. In Réel, use recorded active time or estimate 5 km/h walking, 10 km/h running and 20 km/h cycling for untimed tracks.
6. **Opening and closing sequences.** Preview the route before playback and return to an overview with a summary at the end. Respect Android's reduced-animation setting.
7. **Customizable metrics.** Let users choose which available statistics to display during playback.
8. **Camera modes.** Offer cinematic follow, an overhead view, and free exploration.
9. **Route highlights.** Mark points of interest such as the highest elevation or the halfway point when the data supports them.
10. **Local video export.** The [foreground exporter](replay-video.md) renders a silent MP4. Round `30 × √(visible distance in km / 10)` to whole seconds and clamp to 15–120 seconds. Offer Rapide, Équilibré (default) and Qualité with the [confirmed settings](../README.md#export-a-replay-video).

### Video and memories beyond the prototype

The [execution plan](replay-plan.md) and [handoff](../PROGRESS.md) track the approved work. Prioritize reliability on long rides, then speed at unchanged quality. Estimate file size before rendering and time remaining during rendering.

- Include an overview with sport, known date and distance, descent, follow with highlights, ascent and summary within the automatic duration. Scene timing and default settings were delegated. The [export notes](replay-video.md) document the choices.
- Support portrait, landscape and square. Provide customizable cinematic, performance, minimal and memories presets. Include map theme, line color and thickness, camera, transitions, metrics, highlights and an optional app logo.
- Keep optimized private photos per workout. Suggest with permission, confirm placement, allow manual placement, notes and a gallery. Filter map memories by workout, sport, date range, category and media type. Deleting a memory or workout removes the private copy. Keep originals intact.
- Start with no memories selected in the player or video. Select each individually. Reserve three seconds per memory within the automatic clip and show the limit.
- Create, edit, duplicate and delete named presentations per workout. Play the actual rendered MP4 before saving or sharing that same file.
- Optional privacy radii of 200, 500 or 1,000 m around both endpoints exclude every passage through either zone. Recalculate statistics, exclude all memories and keep the underlying basemap. Default off.
- Keep rendering in the foreground. The user deferred background rendering to a separate feasibility study after the Samsung test stalled. The user stopped long device tests. Manual duration, audio, personal video clips and capture during recording remain outside this scope.

## Survey evidence and hypotheses

The [survey](forms/FormsAnswers.csv) has four responses from frequent cyclists. Three use iPhones and one uses Android. All four selected following a prepared route offline, three selected viewing a downloaded map, and two selected offline destination search and recalculation. Two included 3D replay among their top three. Two preferred sharing an image with statistics and one preferred GPX.

Prioritizing offline route following for a broader release is a hypothesis from the survey. Confirm broader priorities with more Android users. iOS demand remains open.

## Open decisions before implementation

- Decide whether to add terrain downloads for offline 3D playback in a later release.
- Confirm when to add the period dashboard and offline route calculation.
- Evaluate local routing and place search. BRouter is a candidate for cycling routes.
