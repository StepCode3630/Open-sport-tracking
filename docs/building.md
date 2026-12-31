# Build and test Open Sport Tracking

Open the [design folder and screen index](../app/src/main/java/org/ssmap/design/README.md) to edit the interface. See the [Compose design guide](design-guide.md) for Android Studio Split setup and checks.

- Open the repository in Android Studio with Android SDK Platform 37 and SDK Build-Tools 36.0.0. Use a JDK supported by Gradle 9.6.0, such as Android Studio's bundled JDK.
- Run `./gradlew :app:assembleDebug` to build both debug APKs under `app/build/outputs/apk/<store>/debug/`.
- Run `./gradlew :app:testFdroidDebugUnitTest :app:testPlayDebugUnitTest :app:lintFdroidDebug :app:lintPlayDebug` to check GPS segment accounting and run Android Lint.

For a GPS smoke test, open **Enregistrer**, grant precise location access, and check that the status changes from searching to **GPS prêt** with an estimated accuracy. Start a ride with the network disabled. Lock the screen and move, then unlock and pause. Move while paused and resume. Pause again, tap **Terminer**, and verify that dismissing the confirmation keeps the ride paused. Confirm to save, then reopen the app and check that the activity is in the history and that its distance and active time exclude the pauses.

## Store builds

| Store | Build command | Output directory | Strava GPS tracks |
| --- | --- | --- | --- |
| F-Droid | `./gradlew :app:assembleFdroidRelease` | `app/build/outputs/apk/fdroid/release/` | GPX, TCX |
| Google Play | `./gradlew :app:bundlePlayRelease` | `app/build/outputs/bundle/playRelease/` | GPX, TCX, FIT |

The [F-Droid recipe](../fdroid/metadata/io.github.stepcode3630.opensporttracking.yml) selects the `fdroid` flavor in `app`. Only the `play` flavor depends on the Garmin FIT SDK. Both use `io.github.stepcode3630.opensporttracking`. Release signing is separate.

The [English](../fastlane/metadata/android/en-US) and [French](../fastlane/metadata/android/fr-FR) listings describe the F-Droid build. Keep the FIT limitation specific to F-Droid when preparing a separate Play listing. Name each changelog after the Android version code.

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

Icon files for previewing outside Android are available as [SVG](branding/open-sport-tracking.svg), [ICO](branding/open-sport-tracking.ico), and [PNG](branding/open-sport-tracking.png).

## Third-party credits

The bottom navigation uses the Linear icons from the official Iconsax npm package. [Iconsax](https://iconsax.io) · [MIT notice](../app/src/main/assets/licenses/iconsax.txt)

The [third-party notices](../app/src/main/assets/licenses/THIRD_PARTY_NOTICES.md) ship in both builds. The [Garmin FIT agreement reference](../app/src/play/assets/licenses/garmin-fit.txt) ships only in Play builds. Check redistribution rights under the FIT agreement and GPL-3.0-only before publishing that build.

When dependencies change, compare the inventory with both release runtime classpaths and refresh the corresponding license texts. MapLibre provides the [Android and native notices](https://github.com/maplibre/maplibre-native/blob/android-v13.5.5/platform/android/LICENSE.md) and the [Gestures license](https://github.com/maplibre/maplibre-gestures-android/blob/0.0.4/LICENSE.md).
