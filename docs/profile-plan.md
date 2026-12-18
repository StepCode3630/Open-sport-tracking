# Profile delivery plan and handoff

Read the [confirmed scope](profile-spec.md) and [open decisions](product-context.md#profile-decisions-still-open) first. This sequence and the estimates are engineering recommendations. They do not set release dates.

## Resume here

**P01–P04 complete. P05 is the suggested next lot.** Check Git and the current code before resuming. Preserve unrelated edits. Confirm summary metrics and test preview performance on a phone before committing to a map approach.

- `ProfileNavigation.kt` owns the collapsing bar, pager, settings and section editor. `ProfileScreen.kt` hosts the lists and opens detail above navigation. Local profile preferences store section names, including the last section reached through Plus. Sorties and Itinéraires are pinned initially. Favoris starts in Plus. Keep explicit user choices when expanding the defaults.
- `ProfileIdentity.kt` stores optional identity fields in local preferences. Birth date uses ISO format and age is derived on display. The collapsible header shows only name, nickname, biography and avatar.
- `ProfilePhoto.kt` stores the normalized source JPEG and crop together in a private atomic file. The viewer exports a separate cropped JPEG through MediaStore. The system picker supplies one selected image without new permissions. No Room schema changes.
- P01 debug APK built, 69 unit tests passed including `ProfileNavigationTest.kt`, Android Lint reported 0 errors and 8 warnings outside the changed files (including a skipped library lint check).
- Pixel 10 Pro XL emulator checks covered tap and swipe, collapse, selected labels, French accessibility labels, font scale 1.8, theme switching, reorder, move to and from Plus, back and restart. Verified GPX import and recording completion open detail and return to Sorties even under Plus. No physical-device or TalkBack session.

- P02 debug APK built, 72 unit tests passed, and Android Lint reported 0 errors and 8 existing warnings. The new tests cover birthday boundaries, optional decimal measurements and crop bounds.
- P02 emulator checks covered blank and persisted identity, age and decimal entry, collapse, photo picker cancellation and unreadable images, crop positioning, zoom, quarter-turn rotation, gallery export, replacement and removal. Verified source file checksums. No physical-device or TalkBack session.

- P03 uses `Workout.imported`, `activityTimeMillis`, `measuredActiveMillis` and `matchesPeriod` in `WorkoutDatabase.kt`. A period includes its start and excludes its end. With both bounds absent, undated finished workouts remain visible. For P06 only their all-time distance is confirmed. See `MapMemories.kt` for local date boundaries.
- `ProfileScreen.kt` separates undated imports and identifies GPX rows. `TrackerScreen.kt`, `WorkoutInsights.kt`, `WorkoutReplay.kt`, `GpxExport.kt` and `VideoRender.kt` share the date or timing rules.
- P03 debug APK built, 76 unit tests passed and Android Lint reported 0 errors and 8 existing warnings. `GpxWorkoutTest.kt`, `MapMemoriesTest.kt` and `GpxExportTest.kt` cover week and local day boundaries, midnight, daylight saving, missing timestamps, segment breaks and export. Replay JavaScript syntax and simulated-map tests passed.
- On the Pixel 10 Pro XL emulator, upgraded P02 to P03 with three GPX workouts (timed, partially timed and undated) and a separate prepared route. Verified all 3 workouts, 9 points and 1 itinerary were unchanged and SQLite integrity passed. Checked history, detail and deletion cancellation. The undated export kept all three points and elevations without timestamps or a date in the filename. No physical-device or MP4 export test.

- P04 uses `ProfileLibrary.kt` for the shared rows, metadata editor, monthly grouping and favorites. `LibraryTools.kt` and `LibraryQuery.kt` handle search, sort and filters per list. Search ignores case and accents. Missing durations sort last in either direction within their group. `ProfileScreen.kt` imports routes through `PreparedGpx.kt` and keeps workout imports separate.
- P04 debug APK built, 80 tests passed including `LibraryQueryTest.kt` and `ProfileNavigationTest.kt`. Android Lint reported 0 errors and 8 existing warnings. Replay JavaScript syntax and simulated-map tests passed.
- On the Pixel 10 Pro XL emulator, upgraded P03 to P04 and compared the stored fields of 3 workouts, 9 track points and 1 itinerary. SQLite integrity and foreign keys passed. Verified both GPX imports, map reopening with the follow action, edits and favorites after restart, pinning, removal, detail and return to Favoris, description search, sport filtering and duration sorting with undated rows. No physical-device or live GPS test.

Use the checklist below as the progress record. Check a lot only after its acceptance checks pass. At each stopping point, update this section with the lot, completed and remaining work, changed paths, tests and results, device evidence or blockers, and next action. Record new product decisions in the specification and remove resolved questions from product context. Keep replay work in its separate log.

## Existing implementation

Paths below are relative to [the Kotlin package](../app/src/main/java/org/ssmap/).

- `TrackerScreen.kt` handles app tabs and selected workouts. Preserve the existing flows when adding preview modes to `ProfileLibrary.kt`.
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
- [ ] **P05 · List modes and maps · XL · P04**
  Add per-sport metrics and all three modes to both lists. Test default Dépliable, exclusive expansion, direct detail taps and independent mode restoration. Compare preview approaches on a phone with a long history. Record scrolling, memory, offline behavior and map attribution. Check recycled rows never show another route.
- [ ] **P06 · Period and sport calculations · XL · P03**
  Implement the first ten families in the specification, excluding records and goals. Test period boundaries, pauses, gaps, repeated active days, missing altitude, mixed sports, streaks and cumulative series. Compare single-workout results with detail. Measure repeated queries on large histories.
- [ ] **P07 · Configurable dashboard · XL · P01, P06**
  Add Statistiques with automatic sizing, block editing, drag order, duplicates, displays and period overrides. Verify that two distance blocks can use different periods, multisport shares the general layout, and copying or resetting one sport leaves other layouts intact.
- [ ] **P08 · Interactive analysis and calendar · L · P07**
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
