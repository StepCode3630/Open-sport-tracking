# Repository guidelines

## Load context on demand

- Start with the request and existing conversation context. When you need repository navigation, open the [routing table](docs/architecture.md#where-to-start) and read only the matching section, then the relevant symbols, callers and tests. Use targeted file lists, searches and line ranges. Expand only to resolve a specific gap. Reuse confirmed paths and prior results.
- Read the matching specification section when behavior or scope is at issue. Open the relevant [task section](docs/tasks.md) when resuming work or checking release status. Consult archived plans, measurements and survey evidence only for a specific question. A past assignment does not authorize restarting work or agents.
- Before editing, check Git status, relevant staged and unstaged changes, and recent commits. Reconcile unfinished work with prior verification and respect paused tasks. Preserve unrelated edits. Keep read-only questions and audits read-only. For documentation-only requests, keep application code untouched.

## Project rules

- Use English for repository material and both French and English for the app interface. Preserve the French survey. Identify conflicts and distinguish confirmed decisions from proposals before implementation. Ask only about unresolved choices that materially affect scope, design, privacy or user data.
- Before UI work, read the applicable [design guide](docs/design-guide.md#ownership-and-layout). The user owns visual decisions. Preserve existing design unless the user requests or approves a change.
- Use Context7 for current library, framework, SDK, API, CLI or cloud documentation. Resolve the library ID unless given, then query the applicable version and concept. Skip it for work that needs no such documentation.

## Verification and Git

- Run the [checks for the changed area](docs/architecture.md#verification). Check stored data against existing Room schemas before changing the database version. Report results and blockers. Distinguish build, IDE, emulator and physical-device checks when applicable.
- Update the owning specification, architecture entry or task section when it changes. Keep dated evidence in history and use links for shared facts. Before a behavior or scope commit, search tracked Markdown for affected terms and links. Verify documentation with `node scripts/check-docs.cjs`.
- Stage only the intended files by name, review the staged diff and run `git diff --cached --check`. Make a dedicated local Conventional Commit in English for completed, tested work. The user handles pushes. Ask before opening a pull request if applicable rules are unclear.
