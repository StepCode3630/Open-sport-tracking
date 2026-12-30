# Open sport tracking

Open sport tracking is a local GPS activity recorder for Android 10 and later. Choose cycling, running, or walking, record with the screen locked, and review saved sessions on the device. The app uses Kotlin, Jetpack Compose, and Room.

Choose **Profile → Settings → Language** or **Profil → Paramètres → Langue** to switch between English and Français offline. The app starts in French on French-language phones and English elsewhere. Both languages use metric units. The examples below use French labels.

Read the privacy policy in [English](app/src/main/res/raw/privacy.md) or [French](app/src/main/res/raw-fr/privacy.md). It is also available offline under **Profile → Settings → Privacy policy** or **Profil → Paramètres → Politique de confidentialité**.

For repository navigation, see the [architecture guide](docs/architecture.md#where-to-start).

## Development

Open the [design folder and screen index](app/src/main/java/org/ssmap/design/README.md) to edit the interface. See the [Compose design guide](docs/design-guide.md) for Android Studio Split setup and checks.

- Open the repository in Android Studio with Android SDK Platform 37 and SDK Build-Tools 36.0.0. Use a JDK supported by Gradle 9.4.1, such as Android Studio's bundled JDK.
- Run `./gradlew :app:assembleDebug` to build both debug APKs under `app/build/outputs/apk/<store>/debug/`.
- Run `./gradlew :app:testFdroidDebugUnitTest :app:testPlayDebugUnitTest :app:lintFdroidDebug :app:lintPlayDebug` to check GPS segment accounting and run Android Lint.

For a GPS smoke test, open **Enregistrer**, grant precise location access, and check that the status changes from searching to **GPS prêt** with an estimated accuracy. Start a ride with the network disabled. Lock the screen and move, then unlock and pause. Move while paused and resume. Pause again, tap **Terminer**, and verify that dismissing the confirmation keeps the ride paused. Confirm to save, then reopen the app and check that the activity is in the history and that its distance and active time exclude the pauses.

## Store builds

| Store | Build command | Output directory | Strava GPS tracks |
| --- | --- | --- | --- |
| F-Droid | `./gradlew :app:assembleFdroidRelease` | `app/build/outputs/apk/fdroid/release/` | GPX, TCX |
| Google Play | `./gradlew :app:bundlePlayRelease` | `app/build/outputs/bundle/playRelease/` | GPX, TCX, FIT |

The [F-Droid recipe](fdroid/metadata/io.github.stepcode3630.opensporttracking.yml) selects the `fdroid` flavor in `app`. Only the `play` flavor depends on the Garmin FIT SDK. Both use `io.github.stepcode3630.opensporttracking`. Release signing is separate.

The [English](fastlane/metadata/android/en-US) and [French](fastlane/metadata/android/fr-FR) listings describe the F-Droid build. Keep the FIT limitation specific to F-Droid when preparing a separate Play listing. Name each changelog after the Android version code.

### Validate an F-Droid release

For 0.1.0, tag the revision pinned in the recipe as `v0.1.0`. The recipe lives in a later commit. If the app or listing changes before release, update the pinned commit and repeat the checks before tagging. Publish the source revision and tag before submitting the recipe.

Copy the YAML file into `metadata/` in a checkout of [fdroiddata](https://gitlab.com/fdroid/fdroiddata). With fdroidserver and the Android build tools configured, run these checks from that checkout.

```sh
id=io.github.stepcode3630.opensporttracking
fdroid rewritemeta "$id"
fdroid lint "$id"
fdroid build --test --scan-binary --stop "$id:1"
```

Review the unsigned test APK in `tmp/`. Submit the YAML to fdroiddata for review. Future releases need a higher Android version code and a matching version tag for update detection.

## Preview on Android

### Emulator

1. In Android Studio, open **View > Tool Windows > Device Manager**.
2. Create a virtual phone with Android 10 (API 29) or later, then start it. [Android Emulator setup](https://developer.android.com/studio/run/managing-avds.html)
3. Select the emulator in the device menu and click **Run** for the `app` configuration.

### Physical phone

1. Enable **Developer options** and **USB debugging** on your phone.
2. Connect the unlocked phone with a USB data cable and accept the debugging prompt. [Set up a hardware device](https://developer.android.com/studio/run/device/)
3. Select the phone in Android Studio and click **Run** for the `app` configuration.

### Install from the terminal

With the emulator running or the phone connected, run these commands from the repository root. Use `adb` from Android SDK Platform-Tools and replace `SERIAL` with the ID shown beside the target in `adb devices`. [ADB reference](https://developer.android.com/tools/adb)

```sh
./gradlew :app:assembleFdroidDebug
adb devices
adb -s SERIAL install -r app/build/outputs/apk/fdroid/debug/app-fdroid-debug.apk
adb -s SERIAL shell am start -n io.github.stepcode3630.opensporttracking/org.ssmap.MainActivity
```

On either device, open the app drawer and look for **Open sport tracking** to see the launcher icon. The launcher can change its shape or tint. Switch the system theme in display settings to preview the light and dark interface. [Android adaptive icons](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive)

Icon files for previewing outside Android are available as [SVG](docs/branding/open-sport-tracking.svg), [ICO](docs/branding/open-sport-tracking.ico), and [PNG](docs/branding/open-sport-tracking.png).

### First launch

Choose Français or English and check your favorite sports. The first checked sport sets up your first recording. After that, the last sport you started or resumed takes precedence. You can change favorites in the sport picker. **Passer** skips the remaining steps.

The discovery page opens an optional 3D flight over a sample GPX. It does not add a workout or replace your route. Map data may require a connection. The final page lets you [import from Strava](#import-a-strava-archive) or [restore an archive](#local-library-archive) before entering **Enregistrer**. You can finish the tour offline without importing anything.

Open **Profil → Paramètres → Revoir la présentation** to review the tour. Your sport preferences stay unchanged. Changing language and confirming an import still take effect.

### Set up a recording

In **Enregistrer**, choose a sport and open **Personnaliser les statistiques** to change the three metrics listed in the departure panel. The editor shows sample values in the recording panel. Tap a reading or its pencil to replace it. Choosing another visible primary reading swaps their positions. You can also hold a reading and drag it onto another. Drag the centered handle to preview all three heights. Pause is disabled in the preview.

Switch sports to edit each layout independently. The curved arrow undoes the last change for the current tab until you switch sports. The circular arrow restores that sport’s defaults. **Enregistrer** saves all three layouts together. **Annuler** or Back discards the draft. During a workout, open the editor from the expanded panel. Recording continues while you edit.

The app remembers the order separately for each sport. Running shows pace in min/km. Tap or drag the centered handle to fold or reopen the departure settings. The GPS search appears in the same banner as in **Carte**. GPS accuracy, once available, stays visible in the panel along with the sport selector and **Démarrer**. During recording, while paused and in the editor, drag the header to resize the panel. Release near the desired height or swipe quickly to go straight to compact or expanded. Tap the handle to switch between compact and standard or to return from expanded to standard. The expanded panel adds the other metrics, including average, altitude, elevation gain and time of day.

Tap **Choisir un parcours**. **Suggestions** ranks up to ten routes for the selected sport, including favorites and recent workouts. With GPS, nearby starts appear first. **Itinéraires** lets you choose a saved route or import a GPX with **+**. **Sorties** lets you follow a previous workout with a usable GPS trace. Use the same search, filters, sorting and previews as in Profile. Tap a row to select it and return to the departure panel. Back keeps the previous selection.

The panel shows distance, available elevation totals and straight-line distance to the start when GPS is ready. Tap **Voir le tracé** to fold the panel and frame the route, **Changer** to replace it or the minus button to clear it. **Continuer sans parcours** also clears the selection. The app remembers the selected route and draws it as a dashed blue line alongside the gold recorded track. The trace is available offline. Download the basemap beforehand for offline use.

Tap the map layers button in **Enregistrer** to open **Apparence de la carte** before or during a workout. The map follows the app theme by default. Choose **Clair** or **Sombre** to set it independently and **Contraste renforcé** to make text, outlines and roads more prominent across the app.

The same map settings are available in **Carte → Outils de carte → Style de carte** and **Profil → Paramètres**. They apply to recording, exploration, workout analysis, map thumbnails and interactive 3D replay. **Mode extérieur** increases contrast, enlarges text and controls, thickens tracks and hides minor labels. Turning it off restores the previous contrast choice. Video exports use the presentation’s own map settings.

Enable **Pause automatique** for the selected sport before departure to exclude stops. Tap the information button next to the switch for an explanation. The setting defaults to off for a new installation. On upgrade, each sport inherits the former global setting until changed. With reliable GPS speed, the app pauses after 10 seconds at or below 0.3 m/s and resumes after 3 seconds at or above 0.8 m/s. The GPS stays active during an automatic pause. Tap **Reprendre** for an immediate restart or **Passer en pause manuelle** to stay paused and access **Terminer**. Manual pauses always require an explicit restart.

Tap the padlock in the recording header to block touches on the map, recording controls and tabs. Hold **Maintiens pour déverrouiller** to restore touch input. Recording transitions use Android’s haptic feedback setting.

### Customize Profile

In **Profil**, swipe horizontally or tap a section icon. The default bar shows **Statistiques**, **Sorties**, **Itinéraires** and **Plus**. Existing custom arrangements keep their order. Scroll up to collapse the header and down to bring the gear back. Open the gear for **Paramètres**. Under **Thème de l’application**, choose **Système**, **Clair** or **Sombre**.

Use **Plus → Personnaliser les onglets** or the same option in settings. The arrows reorder sections, **−** moves a section to **Plus**, and **+** brings it back. The order and last visited section persist on this device. If a section mentioned below is missing from the bar, open **Plus**.

Open **Paramètres → Informations personnelles** to fill any optional profile fields. Tap the avatar to view it, choose or edit a photo, or save the cropped image to the gallery. Drag to reframe and pinch or use the zoom slider. The app keeps an editable copy on the device and leaves the selected image in place.

### Customize statistics

Open **Profil → Statistiques** and use the two selectors to change the period and sports. The app remembers both. Each sport has its own layout. Selecting two or more sports uses **Général**.

Use **Comparer les mois** to see workout counts, distances and active times side by side for each selected sport. Both months start on the first day and stop at the same day number, including today when the previous month is long enough.

Tap the pencil or hold a block to start editing. Keep dragging to move it, or drag its handle. Tap the handle or the block menu for move actions, duplication, hiding, **Ajouter après** and removal. Hidden blocks stay in the editor in their original position. Choose **Afficher** to restore them. Use **+** for the illustrated catalog.

Tap an ordinary block to preview changes to its figures, chart and period. Changes save immediately. The undo button reverses the last change, including a whole drag, until you leave editing with **Terminé** or Back. To compare weekly and monthly distances, leave the global period on **Cette semaine**, duplicate **Distance** and set the copy to **Ce mois**. To show only the chart, enable it before clearing the last figure.

Use **Renommer** in the block menu to set a title. Clear it to restore the original label. **Commencer une section** adds a heading before that block and groups everything up to the next heading. Tap the heading outside editing to collapse or expand it. In the editor, move the first block to move the boundary or clear its section title to remove the boundary.

Choose **Demi-largeur** on adjacent figure-only blocks to place them side by side. Charts, per-sport performance, distributions and summaries stay full width. The editor keeps one block per row for reordering. Narrow screens and large text automatically use one column.

The bottom menu offers **Vue compacte**, **Modèles**, copy and reset. Choose **Essentiel**, **Performance**, **Régularité** or **Multisport** to start from an editable preset. Preview the replacement with the active filters before confirming. Only the current layout changes. Copying creates an independent layout. Missing measurements leave gaps in charts. See the [calculation rules](docs/profile-spec.md#calculation-rules) for GPX eligibility, averages and streaks.

Tap a figure, chart point, pie slice or distribution row to open full-screen analysis. Even figures without a chart open with a graph. Drag across the graph or use the arrows to inspect individual values. The circular arrow restores the period summary. Tap a contributing workout to see its details and go back to resume the analysis. Swiping across the dashboard itself still changes tabs.

For a heatmap, edit **Séries de jours actifs** and choose **Calendrier d’activité**. Pick active time (default), distance or workout count. Use the month arrows within the block’s period. Tap a day to see its value and contributing workouts. A day with an unavailable measurement has an outline.

### Review records and monthly goals

Open **Profil → Plus → Records** or **Objectifs**. Pin either under **Personnaliser les onglets**. In **Statistiques**, use the pencil and **Ajouter un bloc** to add either summary. Their periods stay fixed when you change the dashboard period.

- **Records** shows up to three recent personal bests per selected sport across the entire history. Tap one for the progression chart, step through the improvements with the arrows and tap a workout to review it. Under **Tous les records**, choose a sport and use **+** to track a distance in kilometres or a duration. Removing a custom event stops tracking it. Adding it again restores retained records. Imported workouts never set records.
- **Objectifs** shows the current month for the selected sports plus combined goals with their full progress. Tap a goal to see contributing workouts by day and other months of the same series. **Tous les objectifs** also shows upcoming goals and past results. Use **+** to set a goal starting next month or later. Select **Répéter chaque mois** for a series.
- Edit a scheduled goal with the pencil. From a running series, the pencil changes the next target and the bin stops future months. A one-off goal can be deleted during its month. Completed months stay frozen. See the [eligibility and timing rules](docs/profile-spec.md#monthly-goals).

### Organize workouts and routes

In **Sorties** or **Itinéraires**, tap the pencil to edit a name or description. Clear the name to restore the default title. Tap a row's star to mark it as a favorite. The star above the list shows only favorites. **Plus → Favoris** brings both lists together, and you can pin it in **Personnaliser les onglets**.

Use the magnifier to search names and descriptions. The sliders filter by distance in kilometers and either sport, dates and origin for workouts, or route type for itineraries. The arrows open the sort menu. Change the order or choose a field. Workouts initially appear by month, newest first. Itineraries initially appear in reverse order of addition.

Use the display icon next to **+**. Both lists start in **Dépliable**. Tap a chevron to expand one preview at a time. **Compact** hides the maps and **Carte** shows them directly. Tap the row or its map to open the item. Each list remembers its mode. **Favoris** follows each item's original list.

In **Sorties**, open the same menu and select **Statistiques par sport**. Choose two or three values for each sport and tap **Enregistrer**. If three are already checked, uncheck one to choose another. Missing measurements are omitted. When none of your choices are available, the row shows distance. Open previews include the other available values and keep the track visible when the basemap cannot load.

The **+** button in **Itinéraires** saves a GPX for following. Tap the saved route to open it in **Carte** and select **Suivre le parcours**. Only **+** in **Sorties** imports the file as a completed workout.

### Locate yourself on the map

With precise location access enabled, **Carte** requests a live GPS fix when opened. On the initial view it can frame Android’s last known GPS position while waiting. A subdued marker shows the age of a position less than 15 minutes old. Moving the map cancels automatic centering. Tap the location button to center again.

### Choose a map style

In **Carte**, open **Style de carte** to choose Standard, Sport, Vélo, Randonnée or Minimaliste. The [map previews](app/src/main/assets/licenses/THIRD_PARTY_NOTICES.md#map-previews-and-terrain) work offline. Randonnée uses [Mapterhorn](https://mapterhorn.com/attribution) elevation tiles for hillshading. An offline preview does not guarantee terrain coverage for your route.

In **Carte**, tap **+** or **−** for one zoom level, or hold either button for continuous zoom. The number follows pinches and camera moves. The scale bar adjusts to the zoom and latitude. In **Outils de carte**, toggle **Contrôles de zoom** and **Échelle métrique** independently. Both start visible and the app remembers your choices.

### Follow a GPX route offline

1. In **Carte**, open **Outils de carte**, select **Ouvrir un GPX à suivre**, and choose a GPX track or route from the Android file picker.
2. Use the chevron or swipe the header to resize the GPX card. Tap the gold line to reopen it. Drag across the elevation chart to locate a point on the map. **Inverser** changes direction, including the chart and start distance. **Sauvegarder** saves the displayed direction in **Profil → Itinéraires**. **Aperçu 3D** opens the constant-speed player without adding a workout.
3. While connected, tap **Hors ligne** to preview the area around the entire GPX. For a smaller area, choose **Outils de carte → Télécharger cette zone** and pan or zoom inside the highlighted frame. Check the dimensions, edit the suggested name and tap **Télécharger**. Wait for **Zone disponible hors ligne**. The expanded GPX panel checks the continuous route against all completed areas, respecting track breaks. Save multiple areas for longer routes.
4. Switch to airplane mode and use **Outils de carte → Cartes hors ligne** to jump to a saved area. On the GPX card, press **Suivre le parcours** and allow precise location to center the map on the GPS marker. The card collapses and shows estimated route progress and remaining distance when a fix is within 50 m of the track. Reopen it and press **Arrêter le suivi** to stop centering.

The last opened GPX is stored on the phone. **Retirer de la carte** removes the displayed route and clears any matching temporary copy. Tap **Annuler** to restore it. The source GPX and saved itineraries are kept. In **Cartes hors ligne**, tap a thumbnail to open it or choose **Carte** to see all areas together. The menu on each card lets you rename, refresh or delete the area after confirmation. Sizes count shared resources in each area. The 45 MB transfer limit is separate from the stored size. The selection warns about overlaps and blocks fully covered areas.

Thumbnails stay on the phone. A GPX download keeps its name and a reduced drawing of the route in the map metadata until you delete the area, even if you remove the GPX. Existing areas keep their original number until renamed and have no download date. Open their cards while connected to generate any missing previews.

The basemap uses MapLibre with OpenFreeMap tiles derived from OpenStreetMap. [Map data and attribution](https://openfreemap.org/quick_start/) · [Offline download terms](https://openfreemap.org/tos/)

In **Carte**, tap **Rechercher un lieu** and enter a city or address. From three characters onward, a short pause in typing sends the current text to the [Photon search service](https://github.com/komoot/photon#demo-server). The keyboard search key hides the keyboard and searches immediately with the same minimum length. Select a result to center the map. Searches require internet access.

To plan a route, select a place, open **Itinéraire**, and choose a GPS location, a search result, or a point on the map for either endpoint. Use **Inverser les points** to swap them and choose **Vélo** or **À pied** before calculating. Online calculation sends the two coordinates to the [FOSSGIS routing service](https://routing.openstreetmap.de/about.html). A saved route can be reopened from **Profil → Itinéraires** and followed by GPS without a new calculation. Download the relevant map area to see the basemap offline.

### Export a GPX workout

In **Profil → Sorties**, open a finished workout, tap **⋮ → Exporter en GPX**, and choose a filename and destination. The GPX 1.1 file includes the track, sport, available elevations, and recorded timestamps. Pauses and GPS gaps start new segments. Constant-speed imports are exported without timestamps.

### Local library archive

In **Profil → Paramètres → Archive locale**, use **Exporter une archive** and choose a private location. The unencrypted `.ost` file contains finished workouts (including GPX imports), GPS samples, track breaks, saved itineraries, names, descriptions and favorites. It excludes open workouts, memories, videos, personal settings, offline maps, goals and retained records.

**Restaurer une archive** checks the format, checksum, geometry and recording data and shows additions and skipped duplicates separately for workouts and routes. Confirm to add items in one transaction or cancel without changes. Identical entries are skipped. Edited versions remain separate. A failed restore leaves existing data unchanged. The app needs temporary private space for one file, up to 512 MiB. Version 1 accepts up to 100,000 entries per library, 300,000 points per track and 8 MiB per route geometry.

### Import a Strava archive

On the last onboarding page or in **Profil → Paramètres → Import Strava**, choose the English ZIP from Strava. Keep it zipped. Review the list and confirm or cancel. No data is uploaded. The app uses a temporary private copy and needs enough free space for it.

- The preview shows the original type and date, mapped sport, distance, duration and track status. Select the activities to import. Potential duplicates (repeated ZIP IDs or same-sport starts within 60 seconds) show the matching saved workout or ZIP entry and start unchecked. You can select them to add a separate copy. Unsupported sports and invalid rows cannot be selected.
- History stores the name, description, mapped sport, start date (UTC), elapsed and moving times when available, distance and usable GPS samples. The importer prefers the detailed distance in metres and assumes kilometres for the display-only distance. The original ZIP remains the source for other fields such as gear, heart rate and power.
- Supported activities without GPS remain in history. Missing or unreadable tracks are flagged and only the activity summary is imported. Both builds read GPX and TCX. Google Play also reads FIT. F-Droid flags FIT tracks and imports only the summary. Supported files may be gzip-compressed.
- Limits: 512 MiB ZIP, 100,000 entries, 50,000 CSV rows, 8 MiB per CSV or track before and after gzip, 100,000 points per track and 1 GiB total decoded track data.

### Import a GPX workout

In **Profil → Sorties**, tap **+**, pick a local GPX file, and choose its sport. The app saves it as a completed workout with its track and distance. The **Importée** label identifies imported workouts.

The earliest valid point timestamp gives the workout date. Even if the workout crosses midnight, date filters use the departure day in the phone's time zone. Partially timed tracks keep this date and play at constant speed without measured duration or speed. Tracks without any valid timestamps appear under **Date inconnue**. Date filters exclude them, and their suggested GPX export filenames omit the date.

### Review a saved workout

Open a workout from **Profil → Sorties**. The summary shows distance, active time, average speed and elevation gain. Tap or drag on the altitude and speed charts to inspect a value. Choose **Distance** or **Temps actif** to change the horizontal axis. Untimed GPX tracks only show distance and available elevation data.

Tap **Analyser** on either chart to inspect the selected point full screen. Drag on either curve to move both cursors and the map marker. The map starts with the entire track visible. Tap **Suivre** to center the camera on the marker and **Vue d’ensemble** to fit the route again. Moving the map manually stops following. A GPS gap hides the marker and unavailable readings. Use the back arrow to return to the workout with the selection intact.

Running shows pace in min/km with faster values higher on the chart. Cycling and walking use km/h. Expand **Temps intermédiaires** for fixed splits of 500 m, 1, 2, 5 or 10 km, or enter a positive whole number of metres in **Autre**. Cycling defaults to 5 km, running and walking to 1 km. Bars compare average speeds. The last partial split is shown but cannot win. Split times use active time and gains are interpolated at distance boundaries.

Expand **Statistiques détaillées** for available times, altitude, gradients and best continuous 1 km and 5 km averages. Pause duration is only reported for native recordings. Rolling efforts cannot cross pauses or GPS breaks. Mean altitude and uphill grade are distance-weighted. Grade uses the replay’s 20–50 m window and includes slopes of at least 3% in the uphill average.

The speed chart and maximum use the median of three consecutive measurements. Fewer than three consecutive speeds cannot establish a peak. Altitude uses a three-point median where possible, keeping section endpoints. A reversal must reach 3 m from the last extreme before it counts toward ascent or descent. Pauses, GPS breaks and missing measurements interrupt filtering. These calculations leave stored points and GPX exports unchanged.

Use the **Tracé** menu on the workout map or in full-screen analysis. The two maps share the same display settings. The default route is gold. For speed, grade and altitude, blue marks the low range, gold the middle range and orange the high range. Gray indicates missing measurements. Speed boundaries are 80% and 120% of the workout average. Grade counts as climbing from +3% and descending from −3%. Altitude uses thirds of the recorded range. Enable **Points remarquables** to see numbered pins and their key in the menu. The steepest point uses the same smoothed grade as the workout details.

Expand **Répartition du terrain** for distance by grade. **Répartition des vitesses** shows active time in 10 km/h cycling or 2 km/h walking intervals. **Répartition des allures** uses 1 min/km intervals for running, with stops listed separately. Each connected interval uses the ending sample’s filtered speed, falling back to its recorded speed when the three-point median is unavailable. Unmeasured time and distance are shown separately. Untimed tracks never use flyover speed for these statistics.

### Delete a workout

In workout detail, use **⋮ → Supprimer la sortie** to delete the workout, its GPS track, memories and video presentations. When applicable, the confirmation offers to keep the personal records it set and its contributions to current monthly goals. Each option starts checked. Clear either or both before confirming. The workout disappears from history and ordinary statistics. Completed months stay frozen. See the [retention rules](docs/profile-spec.md#deleting-a-workout).

### Replay a saved workout

Tap the play button at the bottom right of the workout map. Press **Lire** or drag the timeline. Distance, speed, and elevation gain update as the route plays. Elevation gain uses the recorded GPS altitudes when available. From the workout details, you can also change its sport.

Each replay opens in **Auto**. Tap the mode to cycle through **Auto → Rapide → Très rapide → Réel → Lent → Auto** without restarting. Hold it to see estimated durations including selected memories and choose a mode. Auto uses the same distance formula as video export. Rapide halves that time, Très rapide quarters it with a five-second minimum, and Lent doubles it. Réel follows recorded active time. The replay map fills the screen. Use map gestures to explore during playback and tap **Recentrer** to resume following the position marker.

For GPX tracks without usable timestamps, **Voir le survol 3D** moves along the track at a constant estimated speed (5 km/h walking, 10 km/h running or 20 km/h cycling in Réel). It shows distance and available elevation gain. The workout details and the player label the playback mode.

Use the chevron beside reset to fold the statistics and timeline while keeping the playback controls visible. The final summary opens automatically. The layers button below the menu switches between **Cinématique**, **Vue du dessus** and **Libre**.

In cinematic follow mode, the camera widens the view through tight bends. It uses the terrain under the marker and tilts toward an overhead view as ridges approach. It gradually returns to the usual angle when the view clears. During sustained slow rendering, playback temporarily reduces map resolution and line detail. Pausing restores full detail.

The interactive player simplifies distant sections of the line to keep long routes responsive. Zoom in to see more detail. The marker follows the original track, and the display adjustment leaves statistics and MP4 exports unchanged.

The route stays on the device. Playback can start with just the trace while the basemap and terrain load over the internet. If loading fails, use **Réessayer** to reload the map without restarting playback. A cached map style does not guarantee offline terrain coverage. The player bundles MapLibre GL JS 5.24.1 under its [upstream license](app/src/main/assets/replay/vendor/LICENSE.txt). [OpenFreeMap basemap](https://openfreemap.org/quick_start/) · [Mapterhorn terrain and data credits](https://mapterhorn.com/attribution/)

### Add memories to a workout

Open a finished workout under **Profil → Sorties**. In **⋮ → Souvenirs**, add a note, choose a photo or tap **Suggérer des photos** to search accessible images taken during the workout. Suggestions require permission. You can still choose a single photo or write a note if you decline. Check the suggested position or select a point on the trace, then confirm. Use manual placement for GPX files without reliable timestamps.

In the gallery, tap a thumbnail to view the photo or the rest of the row to edit the memory. Leaving an edited draft asks for confirmation before discarding changes.

The app keeps an optimized private copy. Deleting the memory or workout removes that copy and leaves the original photo intact.
On **Carte**, open **⋮ → Souvenirs**. Expand **Filtres** to narrow the list by workout, sport, dates, category or media type. The count and **Voir la liste** reflect the filters. Choose either or both options, then tap **Appliquer** to save the settings and filters without moving the map.

- **Afficher sur la carte** shows tappable markers. Tap a marker to preview it on the map, even without GPS. If several markers overlap, swipe horizontally in the bubble to browse them. **Afficher et cadrer les souvenirs** also turns on markers and fits all matches in view.
- **Aperçu à proximité** uses precise GPS while Carte is open. Choose photos, notes or both and an entry distance of 50, 100, 150 or 250 m. Only memories with the selected content can appear. The photo or note appears in a bubble pointing to its saved location. The bubble follows the map as you pan, zoom or rotate. A small directional indicator replaces it when the location is outside the visible area or space is too tight. Tap the pin-in-target button next to the close button or tap the off-screen indicator to return to the selected memory. The map zooms in to street level (zoom 16) or keeps a closer zoom. It keeps the selected carousel page, pauses camera following and leaves space for the bubble above the marker. Close the bubble to hide it for this visit.

In either bubble, tap the photo or its caption to see only the photo full screen. Tapping a note without a photo does nothing.

In the full-screen viewer, pinch or double-tap to zoom. Drag a magnified photo to pan. At the original size, swipe in any direction to close. Back closes the viewer at any zoom and returns to the gallery or the same map bubble and carousel page.

Both options start off. By default the nearest matching memory appears within 100 m and stays selected until you move beyond 150 m. The exit distance is always 1.5 times the entry distance to avoid flicker. A lost GPS fix hides the preview.

In **⋮ → Options du replay**, choose the memories to show during playback. Video selection is separate. Both start empty.

### Export a replay video

From the workout, replay or flyover, open **⋮ → Créer une vidéo**. Expand a section to edit it. Choose **Cinématique**, **Performance**, **Minimaliste** or **Souvenirs** and adjust the camera, map, trace, statistics, highlights, transitions and optional logo. Give your presentation a name to save the settings for this workout. You can reopen, update, duplicate or delete it.

| Mode | Portrait resolution | Frames per second | Target bitrate |
| --- | --- | ---: | ---: |
| Rapide | 540 × 960 | 24 | 2 Mbit/s |
| Équilibré (default) | 720 × 1280 | 30 | 5 Mbit/s |
| Qualité | 1080 × 1920 | 30 | 10 Mbit/s |

Landscape swaps the dimensions. Square uses the shorter dimension for both sides. The automatic duration is 15–120 seconds based on visible distance. A 10 km route produces a 30-second clip and a 40 km route produces a 60-second clip. The overview, transitions, summary and three seconds per selected memory fit within this time. The editor shows the selection limit and estimated size.

**Privacy.** Both endpoints are visible by default. **Masquer les extrémités** removes all passages within 200, 500 or 1,000 m of either endpoint, recalculates statistics and excludes every memory. The underlying map and place names stay visible. Check the preview before sharing.

Tap **Créer et prévisualiser le MP4**. Keep the player open and connected to the internet for map and terrain tiles. Rendering can take longer than the clip. The app estimates remaining time. **Annuler** or leaving the player stops the render. Watch the silent MP4, then tap **Enregistrer** or **Partager** to use that same file. See the [technical notes and verification procedure](docs/replay-video.md).

## License

The project's source code is licensed under the [GNU General Public License version 3](LICENSE) (`GPL-3.0-only`).

The bottom navigation uses the Linear icons from the official Iconsax npm package. [Iconsax](https://iconsax.io) · [MIT notice](app/src/main/assets/licenses/iconsax.txt)

The [third-party notices](app/src/main/assets/licenses/THIRD_PARTY_NOTICES.md) ship in both builds. The [Garmin FIT agreement reference](app/src/play/assets/licenses/garmin-fit.txt) ships only in Play builds. Check redistribution rights under the FIT agreement and GPL-3.0-only before publishing that build.

When dependencies change, compare the inventory with both release runtime classpaths and refresh the corresponding license texts. MapLibre provides the [Android and native notices](https://github.com/maplibre/maplibre-native/blob/android-v13.5.5/platform/android/LICENSE.md) and the [Gestures license](https://github.com/maplibre/maplibre-gestures-android/blob/0.0.4/LICENSE.md).
