# Contributing to Open Sport Tracking

Feedback, translations, documentation and code are welcome. Follow the [code of conduct](CODE_OF_CONDUCT.md) when participating.

## Report a problem or propose a change

Search [existing issues](https://github.com/StepCode3630/Open-sport-tracking/issues) before opening a [bug report](https://github.com/StepCode3630/Open-sport-tracking/issues/new?template=bug_report.yml) or [feature request](https://github.com/StepCode3630/Open-sport-tracking/issues/new?template=feature_request.yml). For bugs, include the app version, installation source, Android version, device model and steps to reproduce. Use synthetic routes or redact identifying details from any screenshots or logs. Report vulnerabilities through the [private process](SECURITY.md).

For a larger change to behavior, design or data handling, discuss the proposed scope in an issue before implementing it.

## Submit a pull request

1. Follow the [build guide](docs/building.md) and find the relevant code and specification in the [architecture guide](docs/architecture.md#where-to-start).
2. Make a focused change. Keep interface strings and accessibility labels in English and French. For UI work, follow the [design guide](docs/design-guide.md).
3. Run the [checks for the affected area](docs/architecture.md#verification). For documentation, run `node scripts/check-docs.cjs`.
4. Describe the user impact and the checks you completed. Link the issue and include redacted screenshots for visible changes.

The project uses [GPL-3.0-only](LICENSE). Submit material you have the right to contribute and preserve applicable copyright and license notices.
