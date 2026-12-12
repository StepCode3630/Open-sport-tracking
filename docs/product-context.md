# Open sport tracking product context

## Confirmed first release

- Build an open-source Android app in French, compatible with Android 10 and later. Store recorded activities and history on the device. Use an original interface.
- Record cycling, running, and walking without a destination or an internet connection. Support manual pause, resume, and finish. Keep recording when the screen is locked and exclude paused time. Show current speed, distance traveled, and active time by default, with configurable metrics.
- During recording, show the current GPS position and draw the recorded track on a map alongside the live metrics. Display the track and metrics when the basemap is unavailable.
- After recording, show the route on a real map and provide activity statistics and charts, including average speed, elevation gain, and where speed and elevation changed. Replay the route on a 3D map with terrain, place names, and changing metrics. Share an image of the route with optional statistics.
- Show the saved track before the replay button. Load the terrain for the initial replay over the internet. Recorded GPS points and playback statistics stay on the device.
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
- Show distance, average speed, elevation gain, and other standard metrics by week, month, or custom date range. The release for the period dashboard is open.
- Export finished workouts as GPX 1.1 tracks from Profile using the Android document picker. Preserve track breaks and omit placeholder timestamps for untimed imports.
- Extend prepared-route following after the first personal trial. Changing destinations can trigger a recalculation during recording. Calculate routes on the phone after downloading regional routing data, with offline destination search and recalculation within coverage where feasible.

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

Items 1–9 are available in the interactive player. Item 10 builds on the [foreground prototype](replay-video.md) introduced in commit `6bbc562`. The exported clip includes only the features listed in item 10.

1. **Smooth cinematic camera.** Follow the route with smooth movement, anticipate turns, and adjust framing as the route changes.
2. **Progressive route line.** Distinguish the completed section from the remaining route and mark the start and finish.
3. **Interactive elevation chart.** Sync the chart with playback and let users scrub to a point on the route.
4. **Player layout.** Group live metrics, the timeline, and playback controls while keeping the map visible and the speed mode clear.
5. **Adjustable playback speed.** Let users change the playback pace during the flyover. Offer real-time playback when timestamps are available.
6. **Opening and closing sequences.** Preview the route before playback and return to an overview with a summary at the end. Respect Android's reduced-animation setting.
7. **Customizable metrics.** Let users choose which available statistics to display during playback.
8. **Camera modes.** Offer cinematic follow, an overhead view, and free exploration.
9. **Route highlights.** Mark points of interest such as the highest elevation or the halfway point when the data supports them.
10. **Local video export.** The [foreground exporter](replay-video.md) renders the entire track with a progressive line and distance, then saves a silent portrait MP4 through the Android document picker. Round `30 × √(distance in km / 10)` to whole seconds and clamp to 15–120 seconds. Offer Rapide, Équilibré (default) and Qualité with the [confirmed settings](../README.md#export-a-replay-video).

### Video and memories beyond the prototype

- Confirmed direction: support Android sharing, fully customizable presets, multiple independent presentations per workout, an optional logo, and optional endpoint hiding (off by default). Background or locked-screen generation depends on performance tests. Audio may follow later.
- Add photos after a workout, suggest photos with permission, and store optimized local copies. Support text-only memories, show memories on the main map with filters, and make them optional in both interactive playback and exported videos. Personal video clips and capture during recording are deferred.

**Proposals and open questions**

- Compare cinematic, performance, minimal and memories presets. Possible controls include a manual duration override, landscape or square output, map theme, camera, line color, metrics, highlights and transitions. An overview, descent, follow sequence and closing summary were proposed. Presentation presets remain open.
- Match photo capture time and time zone to `TrackPoint.recordedAt`. Active time excludes pauses. Untimed GPX imports may contain placeholder timestamps. Consider GPS matching and manual placement, with user review for pauses, loops and repeated locations. Keep gallery originals untouched and reuse private copies across presentations.
- Possible filters include workout, sport, date range, category and media type. Confirm photo display duration, how it affects total clip length, and the scope of masking across overview frames, captions and memories.

**Suggested sequence.** Repeat the [initial phone comparison](replay-video.md#phone-comparison) on longer routes. Then consider local memory management, suggestions and placement, gallery and notes, map filters, interactive replay, saved presentations and the editor. Revisit background generation after profiling. Confirm the next scope with the user before implementation.

## Survey evidence and hypotheses

The [survey](forms/FormsAnswers.csv) has four responses from frequent cyclists. Three use iPhones and one uses Android. All four selected following a prepared route offline, three selected viewing a downloaded map, and two selected offline destination search and recalculation. Two included 3D replay among their top three. Two preferred sharing an image with statistics and one preferred GPX.

Prioritizing offline route following for a broader release is a hypothesis from the survey. Confirm broader priorities with more Android users. iOS demand remains open.

## Open decisions before implementation

- Decide whether to add terrain downloads for offline 3D playback in a later release.
- Confirm when to add the period dashboard and offline route calculation.
- Evaluate local routing and place search. BRouter is a candidate for cycling routes.

### Approved replay video milestones

The [execution plan](replay-plan.md) and [handoff](../PROGRESS.md) supersede the suggested order above. Prioritize reliability on long rides, then speed without reducing quality. Show estimated size and remaining render time.

- Include overview with sport, known date and distance, descent, follow with highlights, ascent and summary within the automatic duration. Timing and transitions are delegated.
- Offer portrait, landscape and square, theme, line color and thickness, camera, transitions, metrics, highlights, optional app logo and the four customizable presets above. Defaults are delegated.
- Store optimized private photos per workout. Suggest with permission, confirm placement, allow manual placement, notes, gallery and all five proposed filters. Remove copies with the workout or memory. Memories are off by default and individually selected. Reserve three seconds each within the automatic clip and show the selection limit.
- Create, edit, duplicate and delete named presentations per workout. Play the actual rendered MP4 before saving or sharing that same file.
- Optional privacy radii of 200, 500 or 1,000 m around both endpoints exclude every passage through either zone. Recalculate statistics, exclude all memories, and keep the underlying basemap. Default off.
