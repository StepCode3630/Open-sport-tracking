# SSMAP product context

## Confirmed first release

- Build an open-source Android app in French, compatible with Android 10 and later. Store recorded activities and history on the device. Use an original interface.
- Record cycling, running, and walking without a destination or an internet connection. Support manual pause, resume, and finish. Keep recording when the screen is locked and exclude paused time. Show current speed, distance traveled, and active time by default, with configurable metrics.
- After recording, show the route on a real map and provide activity statistics and charts, including average speed, elevation gain, and where speed and elevation changed. Replay the route on a 3D map with terrain, place names, and changing metrics. Share an image of the route with optional statistics.

## Confirmed product direction

- License the app under the [GNU General Public License version 3](../LICENSE) (`GPL-3.0-only`).
- Load maps on demand when connected. Let users download a region before or after a ride for offline viewing. This supersedes the earlier trace-only map and no-network assumptions. Recorded activities stay on the device.
- Show distance, average speed, elevation gain, and other standard metrics by week, month, or custom date range. The release for the period dashboard is open.
- Add Strava migration and standalone GPX import after the first personal trial. The accepted Strava scope is an English-language archive, including activities without GPS and available GPX, FIT, and TCX traces. GPX export was agreed earlier. Its release timing is open.
- Add route guidance after the first personal trial. Show the user's position and the route line. Changing destinations can trigger a recalculation during recording. Calculate routes on the phone after downloading regional routing data, with offline destination search and recalculation within coverage where feasible.

## Survey evidence and hypotheses

The [survey](FormsBesoin.csv) has four responses from frequent cyclists. Three use iPhones and one uses Android. All four selected following a prepared route offline, three selected viewing a downloaded map, and two selected offline destination search and recalculation. Two included 3D replay among their top three. Two preferred sharing an image with statistics and one preferred GPX.

Prioritizing offline route following for a broader release is a hypothesis from the survey. Confirm it with more Android users before changing the personal release plan. iOS demand remains open.

## Open decisions before implementation

- Choose the map and terrain sources, confirm download and attribution terms, and verify Android 3D playback and offline coverage.
- Confirm whether regional downloads must ship with the first trial and when to add the period dashboard, route following, and GPX export.
- Evaluate local routing and place search. BRouter is a candidate for cycling routes. The Android implementation stack is open.
