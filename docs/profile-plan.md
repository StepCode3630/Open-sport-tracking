# Profile delivery plan and handoff

Read the [confirmed scope](profile-spec.md) and [open decisions](product-context.md#profile-decisions-still-open) first. This sequence and the estimates are engineering recommendations. They do not set release dates.

## Resume here

**P01–P08 complete. P09 is the suggested next lot.** Check Git and preserve unrelated edits. Resolve the [open record decisions](product-context.md#profile-decisions-still-open) before implementing the affected rules. Keep record eligibility separate from ordinary dashboard statistics.

- `ProfileNavigation.kt` owns the collapsing bar, pager, settings and section editor. `ProfileScreen.kt` hosts the dashboard and lists and opens detail above navigation. Local profile preferences store section names, including the last section reached through Plus. Statistiques, Sorties and Itinéraires are pinned initially. Favoris starts in Plus. Keep explicit user choices when expanding the defaults.
- `ProfileIdentity.kt` stores optional identity fields in local preferences. Birth date uses ISO format and age is derived on display. The collapsible header shows only name, nickname, biography and avatar.
- `ProfilePhoto.kt` stores the normalized source JPEG and crop together in a private atomic file. The viewer exports a separate cropped JPEG through MediaStore. The system picker supplies one selected image without new permissions. No Room schema changes.
- P01 debug APK built, 69 unit tests passed including `ProfileNavigationTest.kt`, Android Lint reported 0 errors and 8 warnings outside the changed files (including a skipped library lint check).
- Pixel 10 Pro XL emulator checks covered tap and swipe, collapse, selected labels, French accessibility labels, font scale 1.8, theme switching, reorder, move to and from Plus, back and restart. Verified GPX import and recording completion open detail and return to Sorties even under Plus. No physical-device or TalkBack session.

- P02 debug APK built, 72 unit tests passed, and Android Lint reported 0 errors and 8 existing warnings. The new tests cover birthday boundaries, optional decimal measurements and crop bounds.
- P02 emulator checks covered blank and persisted identity, age and decimal entry, collapse, photo picker cancellation and unreadable images, crop positioning, zoom, quarter-turn rotation, gallery export, replacement and removal. Verified source file checksums. No physical-device or TalkBack session.

- P03 uses `Workout.imported`, `activityTimeMillis`, `measuredActiveMillis` and `matchesPeriod` in `WorkoutDatabase.kt`. Timestamp filters include the start and exclude the end. With both bounds absent, undated finished workouts remain visible. Only their distance contributes to all-time statistics. See `MapMemories.kt` for local date boundaries.
- `ProfileScreen.kt` separates undated imports and identifies GPX rows. `TrackerScreen.kt`, `WorkoutInsights.kt`, `WorkoutReplay.kt`, `GpxExport.kt` and `VideoRender.kt` share the date or timing rules.
- P03 debug APK built, 76 unit tests passed and Android Lint reported 0 errors and 8 existing warnings. `GpxWorkoutTest.kt`, `MapMemoriesTest.kt` and `GpxExportTest.kt` cover week and local day boundaries, midnight, daylight saving, missing timestamps, segment breaks and export. Replay JavaScript syntax and simulated-map tests passed.
- On the Pixel 10 Pro XL emulator, upgraded P02 to P03 with three GPX workouts (timed, partially timed and undated) and a separate prepared route. Verified all 3 workouts, 9 points and 1 itinerary were unchanged and SQLite integrity passed. Checked history, detail and deletion cancellation. The undated export kept all three points and elevations without timestamps or a date in the filename. No physical-device or MP4 export test.

- P04 uses `ProfileLibrary.kt` for the shared rows, metadata editor, monthly grouping and favorites. `LibraryTools.kt` and `LibraryQuery.kt` handle search, sort and filters per list. Search ignores case and accents. Missing durations sort last in either direction within their group. `ProfileScreen.kt` imports routes through `PreparedGpx.kt` and keeps workout imports separate.
- P04 debug APK built, 80 tests passed including `LibraryQueryTest.kt` and `ProfileNavigationTest.kt`. Android Lint reported 0 errors and 8 existing warnings. Replay JavaScript syntax and simulated-map tests passed.
- On the Pixel 10 Pro XL emulator, upgraded P03 to P04 and compared the stored fields of 3 workouts, 9 track points and 1 itinerary. SQLite integrity and foreign keys passed. Verified both GPX imports, map reopening with the follow action, edits and favorites after restart, pinning, removal, detail and return to Favoris, description search, sport filtering and duration sorting with undated rows. No physical-device or live GPS test.

- P05 uses `LibraryDisplay.kt` and `LibraryTools.kt` for separate local modes and per-sport metric selections. `ProfileScreen.kt` shares preferences and a basemap cache between lists. `ProfileLibrary.kt` keys rows by kind and ID. `LibraryPreview.kt` loads geometry on demand, reuses workout and GPX measurements and keeps track breaks. No schema change.
- `LibraryMap.kt` draws each local path over a static MapLibre image. Wait 180 ms before requesting tiles, serialize renders and keep up to eight 720 × 336 basemaps by camera in memory. A missing image leaves the trace visible. Credits below the image name OpenFreeMap, OpenMapTiles and OpenStreetMap.
- P05 debug APK built, 85 tests passed including `LibraryPreviewTest.kt`. Android Lint reported 0 errors and 8 existing warnings. Replay JavaScript syntax and simulated-map tests passed.
- Pixel 10 Pro XL emulator checks covered both lists, default collapsed rows, exclusive expansion, tapping a map for workout detail and itinerary following, per-sport editing and cancellation, independent modes after restart, mixed Favoris, unavailable timing and GPS, recycled rows with distinct paths and font scale 1.6. Verified trace-only previews in airplane mode, recovery when reconnected and a real basemap after downloading the area, restarting and opening the preview offline.
- On a Samsung SM-S947B, used an isolated debug package with 1,000 synthetic workouts, 118,499 points and 300 itineraries. Removed the package after the run. After warmup, scrolled 2,100 dp in 2.1 s per pass. The 95th percentile Compose frame interval was 8.46 ms for Compact, 8.41 ms for trace only, 8.36 ms for static maps and 8.36 ms on the repeat with seven cache hits. Process PSS 650 ms after each pass was about 176, 179, 269 and 232 MiB respectively. Chose static maps with a bounded cache. These short samples precede the final spacing and compact label adjustments. They do not measure sustained memory use, GPU presentation or performance on older phones. No live GPS or TalkBack session.

- P06 implements the first ten statistics families in `ProfileStatistics.kt`. Collect `WorkoutDao.observeStatistics()` once for the dashboard and share each `StatisticsHistory` across blocks. Call `calculate` for each distinct period and sport selection. Refresh relative periods when the local date or time zone changes. Results include dated workouts with running totals, daily and grouped values, per-sport performance and separate undated distances. No UI or schema change.
- Calculations run off the main thread and reuse `WorkoutReplay` and `WorkoutInsights.kt` for measurements, including filtered altitude bounds. Read one qualifying track at a time. Keep only derived numbers per finished ID while observing history. Carry them across edits and drop removed IDs. Revisit this cache if finished tracks ever become editable.
- P06 debug APK built, 95 unit tests passed including 10 in `ProfileStatisticsTest.kt`. Android Lint reported 0 errors and 8 existing warnings. Replay JavaScript syntax and simulated-map tests passed.
- On the Pixel 10 Pro XL emulator, a temporary debug package used Room with 1,000 synthetic workouts, 118,499 points and 300 itineraries. Verified distance, active time, 999 dated days, one undated import, streaks, a sport correction and deletion. The first all-time calculation after receiving history took 1.86 s. Across 30 repeats per selection, median and 95th percentile were 14.4 and 33.8 ms for all time, 2.3 and 4.9 ms for the last 30 days, and 3.1 and 6.3 ms for all runs. The all-time calculation after the sport correction took 7.4 ms. Removed the test package. No physical-device or UI measurement.

- P07 adds Statistiques to the default bar. Existing saved orders keep it in Plus unless pinned. `ProfileScreen.kt` shares one lazy statistics stream. `StatisticsDashboard.kt` calculates each distinct period once per selection and refreshes for local date and zone changes. The shared calendar uses the French context from `ProfileIdentity.kt`. On an English emulator Android still formats the selected date header in English.
- `DashboardLayout.kt` stores the filters and independent layouts in local profile preferences. Preserve block IDs, enum names and period keys. `DashboardEditor.kt` saves immediately. The drag handle also offers tap actions. See [dashboard controls](../README.md#customize-statistics). No Room changes.
- `DashboardData.kt` and `DashboardCharts.kt` render figures and static charts. The workout count chart groups by active day. Other timelines use successive departures and leave gaps for missing measurements. P08 extends these views with selection and drill-down.
- P07 debug APK built, 102 tests passed including seven in `DashboardTest.kt` and updated navigation coverage. Android Lint reported 0 errors and 8 existing warnings. Replay JavaScript syntax and simulated-map tests passed.
- Pixel 10 Pro XL emulator checks used 1,000 synthetic workouts and 300 itineraries. Verified the default layout, two distance blocks with weekly and monthly results, drag order, adding and deleting blocks, chart-only hourly counts, the pie chart, mixed performance units, custom dates and invalid range handling. Verified the shared multisport layout and independent copying and resetting for running. Checked restoration from Plus after restart, light and dark themes and font scale 1.65 at 360 dp. No physical-device or TalkBack session.

- P08 adds chart taps and full-screen gestures in `DashboardCharts.kt` and `DashboardAnalysis.kt`. `DashboardData.kt` resolves selections by workout ID, local epoch day or distribution key. `StatisticsDashboard.kt` saves the selection across rotation and detail navigation. `ProfileScreen.kt` preserves the source section. Returning after removal of a point falls back to the summary.
- `ActivityCalendar.kt` pages by month with a shared intensity scale for the selected period. `DashboardLayout.kt` accepts P07 streaks with a blank measure and defaults to active time. `ProfileStatistics.kt` retains undated workouts for all-time distance detail only. No Room change. Figure-only analysis uses bars for counts, duration, elevation change, terrain and distributions, lines for distance, performance and altitude, and a calendar for streaks.
- P08 debug APK built and 110 unit tests passed, including eight in `DashboardAnalysisTest.kt` covering hit testing, tied values, day boundaries, distribution groups, missing data, cumulative selection and stale points. Android Lint reported 0 errors and 8 existing warnings including skipped library checks. Replay syntax and simulated-map tests passed.
- Pixel 10 Pro XL emulator with an empty database and 60 synthetic workouts, including an undated import and a dated import without duration. Verified tab swiping, bar and line selection, arrow navigation, dragging across a line, pie and calendar, cumulative contributors, numeric drill-down, month changes, rest days, changing the calendar measure, portrait/landscape rotation and return from workout detail. Checked light and dark themes and font scale 1.65 at 360 dp. No physical-device or TalkBack session.

Use the checklist below as the progress record. Check a lot only after its acceptance checks pass. At each stopping point, update this section with the lot, completed and remaining work, changed paths, tests and results, device evidence or blockers, and next action. Record new product decisions in the specification and remove resolved questions from product context. Keep replay work in its separate log.

## Existing implementation

Paths below are relative to [the Kotlin package](../app/src/main/java/org/ssmap/).

- `TrackerScreen.kt` handles app tabs and selected workouts. `ProfileLibrary.kt` dispatches row and preview taps through the same detail actions.
- Room v5 adds name, description and favorite to both tables via automatic migration from v4. `WorkoutDatabase.kt` lists finished workouts. `Itinerary.kt` lists summaries without geometry or a saved date. Fetch geometry only when needed.
- Since Room v2, `GpxWorkout.kt` stores the earliest valid point time in `startedAt` or the import time if no point is dated. In the latter case `finishedAt` is null. An imported workout with zero active time has no usable timing. P03 reads these fields without a migration.
- Review `WorkoutStatistics.kt`, `WorkoutBreakdown.kt` and `WorkoutInsights.kt` before adding calculations. Trace deletion from `ProfileScreen.kt` through `MainActivity.kt` to `WorkoutDatabase.kt`, including private file cleanup.

## Lots and acceptance checks

M = bounded change using existing behavior. L = several screens or persistent data changes. XL = substantial calculation, performance or data integrity risk. Estimates include verification. Dependencies refer to finished lots. Keep unfinished sections out of navigation.

- [x] **P01 · Profile navigation and settings · L · No dependency**
  Build the collapsing header, app settings entry, configurable slots, Plus, swiping and section restoration. Register sections as they become usable. Verify reorder and restart, selected labels, accessible icons, large text, back navigation, theme change and automatic opening of saved workouts.
- [x] **P02 · Local identity and photo · L · P01**
  Add optional fields, derived age, generic image, viewer, gallery save and editing. Test blank profile, birthday boundary, persistence, canceled edits, picker failure, crop, zoom, rotation, replacement and removal without damaging the original.
- [x] **P03 · Activity dates and eligibility · L · No dependency**
  Separate source, known dates and usable metrics. Test native, timed, partial, undated and interrupted tracks, including existing stored data. Verify an old import never inflates this week and a prepared route never counts. Leave unresolved goal validity to P10.
- [x] **P04 · Libraries and favorites · L · P01, P03**
  Add editable metadata, search, filters, sorting, workout groups, favorites and both GPX destinations. Verify metadata survives restart, unknown dates stay separate, both favorites entry points agree, and a prepared GPX opens for following without creating a workout.
- [x] **P05 · List modes and maps · XL · P04**
  Add per-sport metrics and all three modes to both lists. Test default Dépliable, exclusive expansion, direct detail taps and independent mode restoration. Compare preview approaches on a phone with a long history. Record scrolling, memory, offline behavior and map attribution. Check recycled rows never show another route.
- [x] **P06 · Period and sport calculations · XL · P03**
  Implement the first ten families in the specification, excluding records and goals. Test period boundaries, pauses, gaps, repeated active days, missing altitude, mixed sports, streaks and cumulative series. Compare single-workout results with detail. Measure repeated queries on large histories.
- [x] **P07 · Configurable dashboard · XL · P01, P06**
  Add Statistiques with automatic sizing, block editing, drag order, duplicates, displays and period overrides. Verify that two distance blocks can use different periods, multisport shares the general layout, and copying or resetting one sport leaves other layouts intact.
- [x] **P08 · Interactive analysis and calendar · L · P07**
  Finish chart interaction, distributions, heatmap and full-screen drill-down. Verify each selection leads to the correct workouts. Exercise empty periods, day boundaries, screen rotation and chart gestures alongside tab swiping.
- [ ] **P09 · Record calculations and history · XL · P06**
  Calculate successive personal bests, including continuous distance and timed efforts. Test a best effort between fixed splits, sport corrections, disjoint segments and imported GPX exclusion. Resolve retention identity before persisting detached records.
- [ ] **P10 · Monthly goal rules and history · XL · P06**
  Implement monthly eligibility, progress, recurrence and frozen outcomes. Resolve GPX validity first. Test December to January, missed app launches across month boundaries, locked current targets, one-off deletion, future edits and late imports.
- [ ] **P11 · Deletion and retention · XL · P09, P10**
  Integrate independent retention choices with deletion. Test cancellation, all four combinations, deletion failure, shared active days and next-best records. Verify frozen months, removal of tracks and private copies, preservation of originals and no broken detail links.
- [ ] **P12 · Records and goals in Profile · L · P07, P08, P11**
  Expose both sections and dashboard blocks with history, goal management and detail. Verify the same values in both entry points before and after deletion, reordering and restart. Ensure no premature notifications.

## Verification for each lot

Follow [repository checks](../AGENTS.md#development-and-testing). Add focused tests for changed logic. Run the debug build, unit tests and lint for implementation changes. For schema changes verify upgrades from existing [Room schemas](../app/schemas/org.ssmap.WorkoutDatabase/) with stored workouts and itineraries. Report emulator and physical-device checks separately. Before release exercise recording → detail → Profile, both GPX flows, offline route reopening, analysis, replay, export and deletion.
