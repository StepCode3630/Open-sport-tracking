# Open tasks and decisions

Read the section for the current request. Record decisions in the owning specification and link dated evidence from [history](architecture.md#historical-records). Update this register when status, blockers or next actions change. Backlog items require prioritization.

## First release

The [0.1.0 preview](releases/v0.1.0.md) is available from [GitHub Releases](https://github.com/StepCode3630/Open-sport-tracking/releases/tag/v0.1.0) and the [developer-run F-Droid beta repository](https://stepcode3630.github.io/Open-sport-tracking/fdroid/repo/). The developer-signed GitHub APK for that preview passed installation and launch on an Android 37 emulator. The 0.1.1 candidate adds Community links and updated listings. Signing, publication, official F-Droid submission and the remaining device checks are tracked in the [public launch checklist](releases/launch.md).

## Profile

P01–P12 and the dashboard are implemented. The release date is open. The dashboard layout checkpoint passed debug assembly and 169 unit tests with 0 lint errors and 12 warnings. Before release, exercise recording → detail → Profile, both GPX flows, offline route reopening, analysis, replay, export and deletion. Check TalkBack, large text, outdoor mode, cached previews, physical haptics and Android Studio previews as applicable. See the [Profile specification](profile-spec.md) and [delivery evidence](history/profile-plan.md#delivery-checkpoints).

The Profile AI assistant is deferred with no target release. Its implementation remains on `feature/assistant-ia`. Keep it out of `main` until it is prioritized again. See the [Ollama test checkpoint](history/profile-plan.md#ai-assistant-checkpoint--2026-12-29).

## Replay and export

Foreground export and interactive P1–P8 are implemented. The P6–P8 checkpoint reports Samsung checks with synthetic routes and passing debug assembly, 170 unit tests and simulated replay and export checks. Lint reported 0 errors and 12 warnings. Android Studio previews, large-font playback and a full MP4 retest were outside that checkpoint. See [interactive replay evidence](history/replay-progress.md#p6p8--interactive-replay--2026-12-28) and [short export checks](replay-video.md#reproduce-the-check).

The user stopped long device exports and deferred background rendering to a separate feasibility study. Resume either only on request. Keep production rendering in the foreground. Long exports at 100 and 160 km and locked-screen behavior have no completed hardware result. See the [foreground release checkpoint](history/replay-progress.md#checkpoint--2026-12-13) and [device measurements](history/replay-export-checks.md).

## Recording panel backlog

These potential enhancements are pending prioritization. See the [current editor](user-guide.md#set-up-a-recording) for shipped controls.

- [ ] Preview outdoor mode independently of the active appearance setting.
- [ ] Choose the initial panel height per sport.
- [ ] Reorder additional metrics in the expanded panel and toggle their visibility.
- [ ] Offer alternative layouts with configurable reading counts. Evaluate a single large value, a balanced four-value grid and a five-value layout alongside the current three-value panel.
- [ ] Copy a layout from another sport while adapting speed and pace units.
- [ ] Save and switch between named configurations per sport, such as training, leisure and racing.

## Offline mapping and routing decisions

- Decide whether to add terrain downloads for offline 3D playback in a later release.
- Confirm when to add offline route calculation.
- Evaluate local routing and place search. BRouter is a candidate for cycling routes.

Confirm broader priorities with more Android users. See the [initial survey](history/product-research.md) for the offline-following hypothesis and open iOS question.

## Activity migration

[English Strava archive import](product-context.md#local-activity-migration) is available from Profile settings and [onboarding](product-context.md#first-launch). Additional languages and other providers remain deferred.
