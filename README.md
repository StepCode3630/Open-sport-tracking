# Open Sport Tracking

Record rides, runs and walks on Android 10 or later. Download a map before you leave, follow a route offline and review your workout when you get back. Your history stays on your device. No account or ads.

[User guide](docs/user-guide.md) · [Privacy policy](app/src/main/res/raw/privacy.md) · [Politique de confidentialité](app/src/main/res/raw-fr/privacy.md)

# Architecture

Open Sport Tracking is a Kotlin app with a Jetpack Compose interface. Recorded and imported activities share the same local database, so both can feed the workout charts and 3D replay.

```mermaid
flowchart TD
    GPS[Android GPS] -->|Location updates| Service[RecordingService]
    UI[Jetpack Compose] -->|Start, pause, resume| Service
    UI -->|Display map| Map[MapLibre Native]
    Service -->|Workouts and GPS points| DB[(Room database)]
    Import[GPX and Strava imports] --> DB
    DB --> Analysis[Workout analysis]
    Analysis -->|Charts and statistics| UI
    DB --> Replay[WorkoutReplay]
    Replay --> Player[3D replay in WebView]
    Replay --> Export[MP4 video export]
```

- **Recording.** A foreground service receives GPS positions and tracks active time and distance across pauses.
- **Storage.** Room stores workouts, GPS points and saved routes locally. The app uses these records to calculate statistics and personal bests.
- **Maps and replay.** MapLibre Native displays interactive maps. MapLibre GL JS renders 3D replays in an Android WebView.

See the [architecture guide](docs/architecture.md#where-to-start) for source files and verification steps.

## Key Features

- Record with the screen locked and customize live metrics for each sport.
- Plan walking and cycling routes, import GPX files and download offline maps.
- Explore speed and elevation charts, set monthly goals and track personal records.
- Attach photos and notes to your route. Export a replay video with the option to hide areas around the start and finish.
- Import a Strava archive, export GPX tracks or back up your library to a local file.
- Switch between English and French offline.

## Build Variants

Choose a store flavor for the track formats you need, then a build type for development or distribution. The [Gradle configuration](app/build.gradle.kts) combines the two flavors in the `store` dimension with `debug` and `release` to produce four variants.

| Store | Debug | Release | GPS tracks in Strava archives |
| --- | --- | --- | --- |
| F-Droid | `fdroidDebug` | `fdroidRelease` | GPX, TCX |
| Google Play | `playDebug` | `playRelease` | GPX, TCX, FIT |

Only the Play variants include the Garmin FIT SDK. For a FIT activity, the F-Droid variants import the summary without the GPS track.

All four variants use `io.github.stepcode3630.opensporttracking`. Android cannot install them side by side.

## Setup & Building

Open the project in Android Studio with Android SDK Platform 37, Build-Tools 36.0.0 and a compatible JDK such as Android Studio’s bundled JDK. The Gradle wrapper uses version 9.6.0.

From the repository root, build the F-Droid debug APK and run its tests and Android Lint.

```sh
./gradlew :app:assembleFdroidDebug
./gradlew :app:testFdroidDebugUnitTest :app:lintFdroidDebug
```

The APK is in `app/build/outputs/apk/fdroid/debug/`.

For distribution, run the command for your store and sign the resulting artifact separately.

| Output | Release command |
| --- | --- |
| F-Droid APK | `./gradlew :app:assembleFdroidRelease` |
| Google Play App Bundle | `./gradlew :app:bundlePlayRelease` |

See the [build guide](docs/building.md) for installation, device testing and F-Droid validation.

## Permissions

| Permission | Why the app uses it |
| --- | --- |
| Approximate and precise location | Show your position on the map. Recording a GPS track requires precise location. |
| Location foreground service | Keep recording when you lock the screen. |
| Notifications | Show recording status and let you reopen the app. |
| Photos and media | Suggest photos taken during a workout. You can decline and pick an individual photo instead. |
| Internet and network state | Load maps and terrain, search for places and calculate routes. |

GPS recording works offline. Online search sends your query to Photon. Route planning sends the start and end coordinates to FOSSGIS. See the [privacy policy](app/src/main/res/raw/privacy.md) for details.

## License

The source code is licensed under the [GNU General Public License v3.0 only](LICENSE). Both builds include [third-party notices](app/src/main/assets/licenses/THIRD_PARTY_NOTICES.md).

Before distributing the Play build, review the [Garmin FIT agreement](app/src/play/assets/licenses/garmin-fit.txt) for compatibility with GPL-3.0-only.

## Contributing

[Report an issue](https://github.com/StepCode3630/Open-sport-tracking/issues) with your Android version, app version and steps to reproduce the problem. Keep personal details, GPS tracks, photos and archives out of public reports.

For code changes, follow the [design guide](docs/design-guide.md), keep user-facing text in English and French, and run the [checks for the affected area](docs/architecture.md#verification). In your pull request, describe what changed and how you tested it.
