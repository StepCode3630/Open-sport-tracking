# Profile redesign

This is the agreed product scope for the Android Profile redesign. See the [Profile tasks](tasks.md#profile) for release checks.

## Identity and navigation

Keep Carte, Enregistrer and Profil in the main navigation. The Profile header collapses on scroll. A gear at the top opens app-wide settings, including access to appearance. Prefer recognizable action icons with French accessibility labels. Keep the app usable without entering any personal information.

- Place the sparkle button immediately left of the settings gear. It opens Assistant IA with an animated gradient. Without a connection, replace the composer with a notice and a settings link. The chat gear opens the same settings. Back returns to chat, then Profile.
- Show first name, last name, nickname and biography with the photo on the right. All fields are optional. Use a generic picture when none is set.
- Also allow date of birth (derive age), height, current weight and favorite sport. Keep only the current weight. Store everything locally. Allow future migration without requiring an account, server or sync now.
- Tapping the photo opens a large viewer with two bottom actions, save to the phone gallery and edit. Support replacement, cropping, zoom, rotation and removal.
- Start with Statistiques, Sorties, Itinéraires and Plus. Users choose and reorder three visible sections. Plus stays fourth and lists the other available sections. Favoris, Records and Objectifs start under Plus and can occupy any of the same three positions. Show only available destinations. Do not expose placeholder tabs for future galleries.
- Show icons on all tabs and the text label only on the selected tab. Allow horizontal swipes and restore the last visited section. Preserve access to finished workouts after recording and import, including when Sorties is under Plus.

## Assistant IA

The Aurora background fades in with slowly shifting blue, violet and cyan waves. Focus lights the area above the composer, sending a question accelerates the flow, and a new reply triggers one passing wave. Reduce intensity behind conversation bubbles. Respect disabled system animations. Use a grain-textured shader on Android 13+ and simplified gradients on earlier releases.

The assistant is optional. Support an HTTPS provider with a user key or a personal server with an optional key, both using OpenAI-compatible Chat Completions. In personal mode allow HTTP for localhost, 127.0.0.1 and literal RFC 1918 IPv4 addresses. Require acknowledgement of the cleartext warning before discovery, testing or saving a LAN HTTP connection. Persist consent through the saved connection. Discover Ollama models automatically without credentials at /api/tags. Support manual refresh with the optional key, manual model entry and pasted tags URLs. Show the destination and model. Testing sends a short prompt without user context. Never switch endpoints automatically.

Before saving, explain the destination, data categories and potential cost of multiple requests. Send the question and up to four prior exchanges (up to 2,000 characters for the latest answer and 400 each for older answers). First ask for up to three read-only lookups. If tools are rejected or omitted, select a category and common French dates and sports locally. Send the selected results with the question for the final answer. Never accept executable queries, writes or endpoint changes from the model.

- Profile fields include identity, biography (first 1,000 characters), birth date, age, current measurements and favorite sport.
- Filter completed dated workouts across the full history by date, sport and optional name before returning up to 30 recent matches per lookup (names limited to 120 characters). Include undated distance only in all-time totals. Exclude GPS tracks, photos and descriptions. Free text can contain personal information.
- Compute totals, speed, pace, streaks, rates, distance changes and standard personal records locally. Label periods, units and missing measurements. Compare against an explicit reference or the preceding interval of equal length.
- Return up to 30 matching monthly goals closest to this month per lookup with progress, amount remaining and a linear projection for ongoing goals.

Show the outgoing question, current task and incremental text. Support a single complete response when streaming is unavailable. Persist only completed exchanges.

Encrypt the connection and conversation locally. Allow clearing history and disconnecting. Confirm before replacing settings or disconnecting when this will delete history. Keep a failed question available for retry.

## Sorties, Itinéraires and Favoris

Keep completed workouts separate from prepared routes. The plus icon imports GPX into the current list. In Sorties it creates a completed workout. In Itinéraires it saves a route for following. A prepared route contributes nothing to activity totals.

Both lists support custom names, descriptions, favorites, search, filters, sorting and a favorites filter. Favoris also provides direct access to favorites from both lists. Group workout history chronologically. Show sport, known date and time and two or three user-selected metrics per sport. Use only available route information for itineraries. Preserve workout detail, sport correction, deletion, analysis, replay, memories, video, GPX export and route reopening for offline following.

- Keep Favoris in Plus by default and allow pinning. Search names and descriptions in both lists and support a distance range in kilometers.
- Sort workouts by date, name, distance or measured duration in either direction. Default to newest first, grouped by month and year. Show month headings only for date order. Keep undated workouts separate in every order. Filter by sport, date range and origin (in-app or GPX).
- Keep itineraries ungrouped, latest addition first. Sort by order of addition, name or distance in either direction. Filter by type (bike, on foot or GPX).

| French mode | Behavior |
| --- | --- |
| Dépliable | **Initial default for each list.** Start collapsed. Only the chevron toggles the preview with map and more details. Opening another closes the first. Tapping the rest of the row opens the item, except for other controls. |
| Compact | Dense summaries without maps. |
| Carte | Show the route on a real basemap directly in each preview when available. |

Remember each list's mode separately. In Favoris, use the mode of the item's original list. Use static previews on a real basemap for Carte and expanded rows. Keep the track and data visible without map tiles. Tapping the map opens the item.

- Choose two or three workout metrics per sport. Default to distance, active time and average speed (average pace for running). Also offer ascent, descent and maximum speed (best pace for running). Use the same measurements as workout detail.
- Hide unavailable selections. If none are available, show distance. In expanded and Carte previews, show the remaining available metrics as well.
- Itineraries show distance. Open previews also show the endpoints or GPX file name and any available elevation totals. Never estimate duration or speed for a prepared route.

## Statistics dashboard

Start with all sports and this week. Remember the selected sports and global period on the device. Each individual sport has its own layout. All-sport and multiple-sport selections share the general layout. Combine compatible totals. Use a single **Vitesse et allure** block with separate values and charts per sport, in min/km for running and km/h for cycling and walking.

Offer this week, this month, this year, last 7 days, last 30 days, all time and custom dates. Ordinary statistics blocks can follow the global period, track their own relative period or stay on fixed dates. For example, an annual calendar can stay visible while browsing weekly totals.

The default layout shows active time as a total and bars, distance as a total and a line, activities and elevation change as numbers, and active time by sport as a pie chart.

Add Records and Objectifs on demand. These summaries have fixed scopes, independent of the period selector. Keep them visible even when no ordinary workout matches the selected period. Each summary opens the same detail as the full section and links to that section.

- Records shows the three most recently established current personal bests per selected sport across all time.
- Objectifs shows the current month for selected sports and every combined goal. Preserve all contributions to a combined goal even when the dashboard filters out some sports.

Tap the pencil or long-press a block to edit the live dashboard. Keep the same drag active on entry. Provide brief motion and haptic feedback, edge scrolling, a compact ordering view and tap alternatives. Show the current rendering while changing settings. Support one-step undo within the editor and preview layout replacements with the current filters.

Add blocks at the end or after another block from an illustrated catalog. Remove, duplicate, hide, restore and reorder blocks. Keep hidden blocks in the saved order and show them only in the editor. Save changes immediately and size blocks from content. Choose multiple figures and an optional chart of one measure per block. Allow figures alone or a chart alone. Support bars, lines and pie charts for distributions. Offer individual and cumulative values where meaningful. Copy a layout from another sport or the general layout and reset each independently.

Allow optional custom block titles and section headings. Each heading starts a collapsible group through the next boundary. Remember folds with the layout and expose all groups while editing. Simple figure blocks can share a row in pairs when space and text size allow. Keep the original default and offer Essential, Performance, Regularity and Multisport layouts through the same preview, confirmation and undo flow as copying.

Tap a figure or chart value for full-screen analysis with a summary, an appropriate chart even for figure-only blocks, and the contributing workouts. Keep horizontal swipes on the dashboard for tab navigation. In analysis, allow taps and dragging to select a point, bar, pie slice or calendar day. Return from workout details to the same analysis and keep the selection on rotation.

- A single point identifies one departure even if several workouts start together. A cumulative point includes every eligible contributor through that point. A daily count, calendar cell or distribution bucket includes the workouts contributing to that day or group for the selected measure.
- For an extreme value, include all tied workouts. For the longest active-day streak, include all workouts in every tied streak. Keep all workouts in the current streak when inspecting that figure.
- Offer the activity calendar in the active-day streaks block, with Monday first. Use active time by default and also offer distance and workout count. Keep missing measurements distinct from rest days.

| Family | Measures and views |
| --- | --- |
| Duration | Total active time, average and longest workout duration |
| Distance | Total, average and longest distance |
| Activities | Workout count, distinct active days and average frequency |
| Speed | Average and maximum |
| Pace | Average and best |
| Elevation change | Total ascent and descent, average and maximum ascent per workout |
| Altitude | Minimum and maximum |
| Terrain | Uphill, downhill and flat distances |
| Distribution | Group by sport, weekday or hour, using time, distance, count or ascent |
| Consistency | Activity heatmap by time, distance or count, current and longest active-day streaks |
| Records | Personal bests and progression |
| Goals | Progress toward monthly goals |

Use the existing [workout measurement rules](product-context.md#workout-details-and-analysis) where applicable. Exclude pauses, preserve track breaks and distinguish continuous efforts from fixed splits. Keep missing values distinct from zero.

### Calculation rules

- Use local calendar days in the phone's time zone. Weeks start on Monday and end on Sunday. Include today in the last 7 and 30 days. Include both custom dates and stop ongoing periods at today.
- Count each workout once on its departure day, weekday and hour. Use 24 hourly groups from 00 to 23. Count an active day once even when several workouts start that day.
- Average frequency is workouts per week. Multiply the workout count by seven and divide by elapsed calendar days including rest days. Three workouts in 14 days give 1.5 per week. For all time, start on the first dated workout among the selected sports.
- Limit both streaks to the selected period. The current streak must reach the last day, except that a streak ending yesterday remains current if the period ends today and today is still empty.
- Calculate average speed separately for each sport from total distance divided by total active time. Include only workouts with positive measured time in both sums. Running pace is the inverse ratio. Use the peak speed filtered by the same three-sample median as workout detail for maximum speed and best running pace.
- Average duration and ascent over workouts with the corresponding measurement. Keep unclassified terrain separate from flat distance. Order cumulative values by departure.

## Eligibility

| Source | Statistics | Personal records | Monthly goals |
| --- | --- | --- | --- |
| Finished in-app recording | Available measures | Eligible | Eligible for matching goals |
| Imported GPX with usable date | Available measures for the activity date | Never | Only valid imports with sufficient data for the goal |
| GPX without a usable date | Only the all-time distance total for the selected sports. Exclude from counts, averages, extremes, distributions, calendar and cumulative series | Never | Never |
| Prepared itinerary | None | None | None |

Assign the entire workout to its departure day in the phone's time zone, even when it crosses midnight. For a GPX, use the earliest valid point timestamp across all segments. A partially timed GPX keeps this date for history and filters. Replay uses constant speed and measured duration and speed remain unavailable.

Group undated activities under « Date inconnue ». Exclude them whenever either date bound is set. Never substitute import time or synthetic replay timing for activity data. No manual date or duration entry. See [monthly goals](#monthly-goals) for GPX eligibility. Future provider imports require their own decision.

## Records

Offer both dashboard blocks and a customizable Records section. Show successive personal bests separately for cycling, running and walking. Allow opening the source workout while it exists. Only finished in-app recordings qualify, including for custom events.

In Records, choose one sport at a time. Start with the profile's favorite sport or cycling and remember the last selection. Group events by type. Open the dated progression for an event and label retained results without a source link. Add custom distances or durations per sport. Confirm removal before stopping tracking for a custom event. Removing the event leaves retained results intact. Adding the same event again restores them alongside results from existing workouts.

| Event | Comparison | Presets |
| --- | --- | --- |
| Whole workout | Greatest distance, longest active time, greatest ascent, each independently | All sports |
| Fixed distance | Lowest time over a continuous distance | 1, 5 and 10 km, half marathon (21,097.5 m) and marathon (42,195 m) for all sports. Also 20, 50 and 100 km for cycling. Allow custom distances. |
| Fixed duration | Greatest distance over a continuous duration | 15, 30 and 60 minutes for all sports. Allow custom durations. |

- Use only available positive measurements. A duration record for a whole workout also requires a positive distance. Whole-workout totals span all segments, exclude paused time and use the same filtered ascent as workout detail.
- Search the whole track for a complete effort. Either endpoint can fall between GPS fixes. A manual pause, a GPS gap over 30 seconds or non-increasing active time breaks the attempt. Do not count time before the first fix or after the last fix toward a continuous effort. Fixed splits remain separate.
- Compare results rounded to the nearest second for times or nearest metre for distances and ascent. Keep the exact event target when checking completion. In departure order, keep the first qualifying result and each strict improvement. A tie leaves the earlier record in place.
- Rebuild the progression from all remaining candidates after deletion without retention or a sport correction. A previous runner-up can become the record. A sport correction affects both sports.

## Monthly goals

Offer both dashboard blocks and a customizable Objectifs section. Each goal covers one sport or all sports combined. Support distance, active time, workout count, distinct active days and ascent. Count a local day once across all matching workouts. Use measured ascent from workout detail. A month succeeds when progress reaches or exceeds its positive target.

Group goals into current, upcoming and history by month. Show progress, outcome and the other months of the same series. For current goals, group contributions by day. Open existing workouts and identify retained contributions without a link. Keep pending months distinct from final results.

- Default to a one-off goal next month. Allow any future start month and optional monthly recurrence. Edit the measure, amount or sport of a future goal. Manage a running series from the current or scheduled occurrence, always applying changes to the scheduled successor. Confirm removal or stopping a series.
- Use kilometres with a comma or decimal point and durations in hours, minutes and seconds for both goals and custom records. Use metres for ascent and whole numbers for workouts and days.
- Limit a one-off active-day target to the actual days in its month. Allow up to 31 recurring days and warn above 28 that shorter months can make the target unreachable. Keep the target unchanged in those months.

- Creation takes effect no earlier than next month. An active target cannot be edited. A custom one-off goal may be deleted after it starts.
- Editing or stopping recurrence changes only future months. For example, reducing 500 km to 300 km in March leaves March at 500 km and applies 300 km from April.
- Close every calendar month, including months when the app never ran. Preserve the target, final amount and outcome, including failures with zero progress. Later edits, imports and deletions leave completed months frozen.
- Assign the entire workout to its local departure day. If an in-app recording is still open at midnight on the last day, lock the other contributions at the month boundary and wait for this recording to finish. Only its completion can change that month's result. The next month proceeds independently.
- An in-app workout with zero distance and positive active time contributes to time, workout count and active days. Ignore an empty recording with neither time nor distance.
- A GPX must have positive distance and measured duration, with all points dated in chronological order across segments. Exclude a trace with any future timestamp at import, even after that date passes. Apply no speed or performance thresholds. Missing elevation only prevents an ascent contribution.
- Accept eligible imports until the end of the local departure month, even several weeks after the workout. An import after that deadline stays excluded even if a recording is delaying closure.
- Count identical sequences of coordinates and timestamps once per month before filtering by sport. Prefer the native recording, then the first eligible import, regardless of name or sport. Keep the individual entries in ordinary history.

## Deleting a workout

Confirm deletion from workout detail. Show independent checkboxes for records and contributions to current goals. Show each only when applicable, with its count, and check both by default on every new confirmation. Clearing both removes both. Canceling discards the choices. Completed goal results and contributions already locked at a month boundary stay frozen.

- Retain every personal best that the workout established, including those beaten since. Store only the event (including its exact target where applicable), value, date and sport. Keep retained results in the progression without a link to workout detail.
- A retained contribution counts only toward current goals. Count an active day once per goal if any eligible workout or retained contribution covers that day. Removing another workout that day leaves the retained day active.
- Only the workout that currently counts among duplicate traces can retain a contribution. Retention preserves its priority. Full removal lets the next eligible duplicate count under the usual rules.
- Remove the workout from history, favorites and ordinary dashboard totals. Delete its GPS points and video presentations. Apply retention and deletion together so a failed deletion can be retried safely.
- Keep the existing [memory deletion policy](product-context.md#video-export-and-memories). Remove associated notes and private photo copies, preserve original media. No extra retention option for memories.

## Deferred

Backend and sync, profile cover and accent customization, period comparisons, goal and record notifications or celebrations, and dedicated future Photos and Souvenirs sections are outside this delivery. Preserve existing per-workout memories.
