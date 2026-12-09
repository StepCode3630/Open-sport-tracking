# Open sport tracking

Open sport tracking is a local GPS activity recorder for Android 10 and later. Choose cycling, running, or walking, record with the screen locked, and review saved sessions on the device. The app uses Kotlin, Jetpack Compose, and Room.

## Development

- Open the repository in Android Studio with Android SDK Platform 37 and SDK Build-Tools 36.0.0. Use a JDK supported by Gradle 9.4.1, such as Android Studio's bundled JDK.
- Run `./gradlew :app:assembleDebug` to build the debug APK in `app/build/outputs/apk/debug/`.
- Run `./gradlew :app:testDebugUnitTest :app:lintDebug` to check GPS segment accounting and run Android Lint.

For a GPS smoke test, grant precise location access and start a ride with the network disabled. Lock the screen and move, then unlock and pause. Move while paused and resume. After finishing, reopen the app and check that the activity is in the history and that its distance and active time exclude the pause.

## License

The project's source code is licensed under the [GNU General Public License version 3](LICENSE) (`GPL-3.0-only`).
