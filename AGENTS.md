# Repository Guidelines

## Project and structure

**Open sport tracking** is an open-source Android project for recording and reviewing sports activities on the device. Read [the product context](docs/product-context.md) before changing scope. The [survey responses](docs/forms/FormsAnswers.csv) inform priorities. The survey generator is [sondage-google-forms.gs](docs/forms/sondage-google-forms.gs). The Android app, assets, automated tests, and CI have yet to be added.

## Language

Use English for repository instructions, code identifiers and comments, tests, technical documentation, commit messages, and pull requests. Preserve the French survey and use French for the initial app interface.

## Decisions and clarification

Check the user's context and repository files first. If a decision still depends on missing information, ask a focused question and wait for the answer. Continue independent work. Before implementing, flag conflicts between earlier plans, confirmed requirements, and survey findings.

When the user delegates a choice, decide within the stated constraints and report the decision. Keep this guide limited to established decisions and verified paths, commands, and conventions. Record product hypotheses and open questions in the product context.

## Development and testing

Follow applicable repository instructions and match existing code style. Use relevant installed skills to choose automated checks and manual verification. Report the checks you ran, their results, and blockers.

- Run `node --check < sondage-google-forms.gs` from the repository root to check the survey generator's JavaScript syntax. Use Google Apps Script to run the generator.
- Once Android development starts, verify and document the setup, build, and test commands alongside the app.

## Git and pull requests

- Run `git status --short` and preserve unrelated changes.
- Create a dedicated local commit for each completed and tested change. Stage the relevant files by name, review `git diff --cached`, then run `git diff --cached --check` before committing.
- Use Conventional Commits in English with an imperative subject, such as `docs: record product requirements`.
- The user handles every push. Ask before opening a pull request if the applicable rules are unclear.
