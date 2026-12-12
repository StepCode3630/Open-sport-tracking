# Open sport tracking

Open sport tracking is a local GPS activity recorder for Android 10 and later. Choose cycling, running, or walking, record with the screen locked, and review saved sessions on the device. The app uses Kotlin, Jetpack Compose, and Room.

## Development

- Open the repository in Android Studio with Android SDK Platform 37 and SDK Build-Tools 36.0.0. Use a JDK supported by Gradle 9.4.1, such as Android Studio's bundled JDK.
- Run `./gradlew :app:assembleDebug` to build the debug APK in `app/build/outputs/apk/debug/`.
- Run `./gradlew :app:testDebugUnitTest :app:lintDebug` to check GPS segment accounting and run Android Lint.

For a GPS smoke test, grant precise location access and start a ride with the network disabled. Lock the screen and move, then unlock and pause. Move while paused and resume. After finishing, reopen the app and check that the activity is in the history and that its distance and active time exclude the pause.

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
./gradlew :app:assembleDebug
adb devices
adb -s SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
adb -s SERIAL shell am start -n org.ssmap/.MainActivity
```

On either device, open the app drawer and look for **Open sport tracking** to see the launcher icon. The launcher can change its shape or tint. Switch the system theme in display settings to preview the light and dark interface. [Android adaptive icons](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive)

Icon files for previewing outside Android are available as [SVG](docs/branding/open-sport-tracking.svg), [ICO](docs/branding/open-sport-tracking.ico), and [PNG](docs/branding/open-sport-tracking.png).

### Follow a GPX route offline

1. In **Carte**, open **Outils de carte**, select **Ouvrir un GPX**, and choose a GPX track or route from the Android file picker.
2. While connected, pan and zoom to frame the area you want to save. In **Outils de carte**, choose **Télécharger cette zone** and wait for **Zone disponible hors ligne**. Zoom in or save multiple areas for longer routes.
3. Switch to airplane mode and use **Outils de carte → Cartes hors ligne** to jump to a saved area. Press **Me localiser**, allow precise location, and follow the gold line using the GPS marker.

The last opened GPX is stored on the phone. Downloaded areas can be removed from **Cartes hors ligne**. The basemap uses MapLibre with OpenFreeMap tiles derived from OpenStreetMap. [Map data and attribution](https://openfreemap.org/quick_start/) · [Offline download terms](https://openfreemap.org/tos/)

In **Carte**, submit a city or address to **Rechercher un lieu** and select a result to center the map. Searches require internet access. Only the entered text is sent to the [Photon search service](https://github.com/komoot/photon#demo-server).

To plan a route, select a place, open **Itinéraire**, and choose a GPS location, a search result, or a point on the map for either endpoint. Use **Inverser les points** to swap them and choose **Vélo** or **À pied** before calculating. Online calculation sends the two coordinates to the [FOSSGIS routing service](https://routing.openstreetmap.de/about.html). A saved route can be reopened from **Profil → Itinéraires** and followed by GPS without a new calculation. Download the relevant map area to see the basemap offline.

### Export a GPX workout

In **Profil**, open a finished workout, tap **Exporter en GPX**, and choose a filename and destination. The GPX 1.1 file includes the track, sport, available elevations, and recorded timestamps. Pauses and GPS gaps start new segments. Constant-speed imports are exported without timestamps.

### Import a GPX workout

In **Profil**, tap **Importer un GPX**, pick a local file, and choose its sport. The app saves it as a completed workout with its track and distance. GPX timestamps provide active time and speed when the track has usable timing.

### Replay a saved workout

Open a workout from **Profil → Sorties** and tap **Voir le replay 3D** below its map. Press **Lire** or drag the timeline. Distance, speed, and elevation gain update as the route plays. Elevation gain uses the recorded GPS altitudes when available. From the workout details, you can also change its sport or confirm deletion of the workout and its GPS points.

The replay map fills the screen. Use map gestures to explore during playback and tap **Recentrer** to resume following the position marker.

For GPX tracks without usable timestamps, **Voir le survol 3D** moves along the track at a constant animation speed. It shows distance and available elevation gain. The workout details and the player label the playback mode.

The route stays on the device. An internet connection loads the basemap and terrain. The player bundles MapLibre GL JS 5.24.1 under its [upstream license](app/src/main/assets/replay/vendor/LICENSE.txt). [OpenFreeMap basemap](https://openfreemap.org/quick_start/) · [Mapterhorn terrain and data credits](https://mapterhorn.com/attribution/)

### Export a replay video

In **Profil → Sorties**, open a workout and enter the 3D replay or flyover. Open **Options du replay → Vidéo du parcours**. Check the automatic duration, choose a mode, then tap **Exporter en MP4**.

| Mode | Portrait resolution | Frames per second | Target bitrate |
| --- | --- | ---: | ---: |
| Rapide | 540 × 960 | 24 | 2 Mbit/s |
| Équilibré (default) | 720 × 1280 | 30 | 5 Mbit/s |
| Qualité | 1080 × 1920 | 30 | 10 Mbit/s |

Duration depends on route distance and ranges from 15 to 120 seconds. A 10 km route produces a 30-second clip and a 40 km route produces a 60-second clip in every mode. The silent video shows the entire route, including both endpoints, with a progressive line and distance.

Internet access is required for the map and terrain. Rendering can take much longer than the video duration. Keep the player open until Android asks where to save the file. Choose local storage to keep it on the phone. **Annuler** stops rendering. See the [technical notes and verification procedure](docs/replay-video.md).

## License

The project's source code is licensed under the [GNU General Public License version 3](LICENSE) (`GPL-3.0-only`).

The bottom navigation uses the Linear icons from the official Iconsax npm package. [Iconsax](https://iconsax.io) · [MIT notice](app/src/main/assets/licenses/iconsax.txt)
