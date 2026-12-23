# Repository Guidelines

## Project and structure

**Open sport tracking** is an open-source Android 10+ app for recording and reviewing sports activities on the device. The [app module](app/) uses Kotlin, Jetpack Compose, and Room. App code lives in [`app/src/main/java/org/ssmap/`](app/src/main/java/org/ssmap/), resources in [`app/src/main/res/`](app/src/main/res/), and unit tests in [`app/src/test/`](app/src/test/). Branding exports are in [`docs/branding/`](docs/branding/).

Read the [product context](docs/product-context.md) before changing scope. The [survey responses](docs/forms/FormsAnswers.csv) inform priorities. The survey generator is [sondage-google-forms.gs](docs/forms/sondage-google-forms.gs).

For Profile work, read the [confirmed scope](docs/profile-spec.md), [delivery plan and handoff](docs/profile-plan.md) and [deferred features](docs/profile-spec.md#deferred). Update the handoff when work stops or a lot is verified.

For replay video work, read the [execution plan](docs/replay-plan.md) and [progress log](PROGRESS.md) first. Reconcile them with Git, partial changes and test evidence before resuming. Keep the log current at assignments, decisions, test results and checkpoints. Keep long export tests stopped and background rendering deferred until the user reopens them. See the [export notes](docs/replay-video.md) for the Android and WebView rendering path, device measurements and MP4 checks.

## Resuming work

Check Git status, staged and unstaged changes, recent commits and relevant handoffs before editing. Preserve local edits and verified work. Compare the implementation and test evidence with the plan. Treat proposals as unconfirmed and distinguish completed work, pending checks and release decisions.

Resume only work needed for the current request. Respect explicit stops and deferrals until the user reopens them. Check previous results before repeating expensive tests. A past assignment alone does not authorize restarting agents.

## Documentation maintenance

Use [PRODUCT.md](PRODUCT.md) for the product overview, [product context](docs/product-context.md) for cross-feature decisions and open questions, and feature specifications for detailed rules. Keep usage and setup in the [README](README.md). Link to the owning document instead of copying changing details.

Use the [architecture guide](docs/architecture.md) to locate entry points and data flows. Update it when responsibilities move. Preserve dated results as historical evidence.

Before committing a behavior or scope change, search for affected terms and links across tracked Markdown files. Update affected instructions, usage, decisions and handoffs in the same commit. Retire resolved questions and stale next steps. Run `node scripts/check-docs.cjs` from the root before committing documentation changes. It checks local inline links and Markdown heading anchors. Review factual consistency separately.

## Language

Use English for repository instructions, code identifiers and comments, tests, technical documentation, commit messages, and pull requests. Preserve the French survey and use French for the initial app interface.

## Decisions and clarification

Check the user's instructions and repository files first. Ask a focused question only when the remaining uncertainty could materially affect the product, design, user data, privacy, or requested scope. Wait for the answer before making that decision and continue independent work. Resolve routine technical questions independently using project conventions and available evidence.

Before implementing, identify conflicts and open questions. Distinguish confirmed requirements from hypotheses and survey findings.

When the user delegates a choice, decide within the stated constraints and report the decision. Keep this guide limited to established decisions and verified paths, commands, and conventions. Record product hypotheses and open questions in the product context.

## Design ownership

Read the [Compose design guide](docs/design-guide.md) before UI work. The user owns visual decisions. Preserve their edits and ask before changing an existing design unless the user explicitly requested the change. Flag accessibility concerns. Agents maintain data, actions, platform integration, previews and checks.

Keep Compose layouts in [design/](app/src/main/java/org/ssmap/design/README.md) under `theme`, `components` and `screens`. Pass in state, callbacks and native content. Keep business logic, persistence, device access and platform integrations outside this folder. Keep the shared palette in [colors.xml](app/src/main/res/values/colors.xml).

Keep a same-file `@ScreenPreview` or `@ComponentPreview` for each main Compose surface and reusable visual component. Show internal elements in their parent. Reuse production composables, the app theme and synthetic data from `design/preview/DesignPreview.kt`. Keep storage, GPS, network and media work outside previews. Render real controls over stand-ins for native maps, WebView and video. Maintain the design index and guide when entry points change. Report IDE, device and build checks separately.

## Development and testing

Follow applicable repository instructions and match existing code style. Use relevant installed skills to choose automated checks and manual verification. Report the checks you ran, their results, and blockers.

- Follow the [README](README.md) for Android SDK and JDK setup, emulator and phone previews, and the GPS smoke test.
- From the repository root, run `./gradlew :app:assembleDebug` to build the debug APK and `./gradlew :app:testDebugUnitTest :app:lintDebug` to run unit tests and Android Lint.
- For the [replay assets](app/src/main/assets/replay/), run `node --check app/src/main/assets/replay/replay.js` and `node scripts/test-replay-video.cjs`. The Node tests use a simulated map. Report hardware checks separately.
- Preserve existing [Room schemas](app/schemas/org.ssmap.WorkoutDatabase/) and verify migrations against stored activities before changing the database version.
- From the repository root, run `node --check < docs/forms/sondage-google-forms.gs` to check the survey generator's JavaScript syntax. Use Google Apps Script to run the generator.

## Git and pull requests

- Run `git status --short` and preserve unrelated changes.
- Create a dedicated local commit for each completed and tested change. Stage the relevant files by name, review `git diff --cached`, then run `git diff --cached --check` before committing.
- Use Conventional Commits in English with an imperative subject, such as `docs: record product requirements`.
- The user handles every push. Ask before opening a pull request if the applicable rules are unclear.
