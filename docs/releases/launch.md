# Public launch checklist

The owner approves publication and handles the push, release and F-Droid submission. The [0.1.0 preview notes](v0.1.0.md) record the original release.

## Prepare the candidate

- [ ] Confirm the 0.1.1 candidate and distribution channels. Version 0.1.0 is already available from GitHub and the developer-run F-Droid beta repository. Use version code 2 and a new `v0.1.1` tag for the source that includes Community links and the updated store listings. Keep the published `v0.1.0` tag at its original revision.
- [ ] Match the Android version, tag, recipe commit, and Fastlane changelog filename for the chosen candidate. Check the English, French and German text and the existing screenshots in the candidate checkout. F-Droid reads the listing from the release revision.
- [ ] Run the [Android and documentation checks](../architecture.md#verification) and the [F-Droid build and scanner](../building.md#validate-an-f-droid-release) against the candidate. Test a fresh install and a same-key upgrade. On a physical phone, exercise locked-screen recording, offline GPX following, workout analysis, replay and a short MP4 export. Check Community links in English and French, including TalkBack and large text. See the [remaining release checks](../tasks.md#first-release).
- [ ] Confirm the [license and notices](../../LICENSE), corresponding source for the shipped binary and authorized use of dependencies. Use the F-Droid flavor for the GitHub preview. Keep Play distribution pending the [Garmin FIT redistribution review](../building.md#third-party-credits).
- [ ] Use the established release key for the GitHub APK. Back up the key and password separately. Verify the APK's signer with `apksigner verify --print-certs`, generate `SHA256SUMS` and test the exact signed APK. Include the signed APK, checksum, release notes and source tag together. Document the archive and signing limits for users switching channels. [0.1.0 install notes](v0.1.0.md#install-and-update)

## Publish after approval

- [ ] Push the approved source and tag. Enable [private vulnerability reporting](https://docs.github.com/en/code-security/how-tos/report-and-fix-vulnerabilities/configure-vulnerability-reporting/configure-for-a-repository). From a contributor account, open the advisory form, both issue forms and a pull request draft to confirm GitHub loads the templates.
- [ ] Publish the GitHub preview. Verify the download, checksum, installation notes, privacy policy and project links from a public session. Use the published release link in announcements.
- [ ] Submit the verified recipe to [F-Droid](https://f-droid.org/en/docs/Submitting_to_F-Droid_Quick_Start_Guide/). Add an official listing link after verifying the live page. If an existing developer-run F-Droid repository is used, verify its published URL, signing fingerprint and update path separately.
- [ ] Announce the preview with an existing screenshot, tested install link and support links. Triage feedback through Issues and handle vulnerability reports privately.

## GitHub release copy

**Open Sport Tracking 0.1.1 public preview**

Record rides, runs and walks on Android 10 or later, follow routes offline and review your workouts on your phone. This update adds Community links in Profile settings and improves the English and French store listings. A German store listing is now available.

Download `OpenSportTracking-0.1.1.apk` and `SHA256SUMS` from this release. Run `sha256sum -c SHA256SUMS` in the download directory to verify the APK. Update in place from an APK signed with the same key. Before switching signing channels, export your library and save any photos or videos separately. See the [archive contents and limits](https://github.com/StepCode3630/Open-sport-tracking/blob/main/docs/user-guide.md#local-library-archive).

Share feedback through the Community links or [GitHub Issues](https://github.com/StepCode3630/Open-sport-tracking/issues).
