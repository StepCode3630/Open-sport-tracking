# Replay video handoff

Read the [execution plan](docs/replay-plan.md), [product decisions](docs/product-context.md) and [export checks](docs/replay-video.md) on resume. The lead owns this log. Update it on assignment, decisions, test results, interruptions and before each checkpoint. Use stable IDs and split new work into subtasks as needed.

## Current checkpoint · 2026-12-12

Base `29f43ee` on main. Preserve existing local changes in `app/build.gradle.kts`, `gradle/wrapper/gradle-wrapper.properties` and `ItineraryPanel.kt`. No push. Review `git status --short --branch`, `git log -6 --oneline`, staged and unstaged diffs and new files before resuming. Verify completed work against code, tests and recorded evidence. Reconcile partial edits before restarting any agent or device run. Resume the first unmet dependency. Ask about unresolved decisions before dependent work.

| ID | State | Owner | Depends on | Work and evidence |
|---|---|---|---|---|
| V0 | Done | Lead | — | Foreground MP4, overlap and adaptive modes through `29f43ee`. Build passed, 29 unit tests passed, lint 0 errors / 16 warnings, JS syntax passed. Short device benchmark in export checks. |
| V0-P | Done | Lead | V0 | Approved plan in docs/replay-plan.md, this log and restart instructions in AGENTS.md. |
| V1-A | Active | A (video_a) | V0 | Read-only review of replay timing, pauses, GPX and cancellation. Lead verifies findings. |
| V1-E | Pending | Lead | V0-P | Estimated size in ReplayOptions, remaining time in ReplayActivity, calculations and tests in ReplayVideo and ReplayVideoTest, French strings. |
| V1-D | Pending | Lead | V0-P | Isolated Samsung tests and MP4 verification. No test app installed by this run yet. |
| V1-R | Pending | Lead | V1-A, V1-D | Address reproduced reliability issues before speed changes. Verify interruptions, cache, saving and player recovery. |
| V2–V8 | Waiting | Lead | See plan | Product decisions before each lot. B and C inactive. |

## Decisions and next action

The user approved the eight-lot plan and incremental handoffs. V1 prioritizes reliability on long rides, then speed at unchanged quality. Show approximate size before export and remaining render time during export. Full Samsung campaign authorized for this lot only, separate temporary app, synthetic data, map network and performance measurements, uninstall afterwards. Never change the user's app, workouts or network settings.

Next prepare V1-E and V1-D. Record any temporary package, outstanding cleanup and verified cases here. Long runs, interruptions, device resource use and the new estimates are unverified.
