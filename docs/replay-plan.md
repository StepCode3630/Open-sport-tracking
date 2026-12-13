# Replay video execution plan

The user approved this sequence with product choices confirmed before each affected lot. See [progress](../PROGRESS.md) for live status, [product scope](product-context.md#video-and-memories-beyond-the-prototype) for the agreed behavior and [export checks](replay-video.md) for measurements. A planning example does not settle a product decision.

## Dependencies and acceptance

| ID | Prerequisites | Deliverable and gate |
|---|---|---|
| V1 | V0 | Profile long routes, pauses and untimed GPX. Verify decodable files, cleanup, cancellation, failure recovery and estimates. Resolve reliability issues first. Optimize speed only with evidence at unchanged quality. |
| V2 | V1 | Confirm sequences and their timing. Verify smooth camera motion and deterministic route progress across transitions. |
| V3 | V2 | Confirm formats, overlays, logo, themes and controls. Check dimensions, framing, legibility and attribution for each approved combination. |
| V4 | V3 | Confirm presets and defaults. Verify customization without modifying another presentation. Integrate any memories preset after V5F. |
| V5A | V1 | Agree on private local copies, ownership and deletion. Verify migration without loss. |
| V5B | V5A | Suggest photos with permission. Verify denied access and untouched originals. |
| V5C | V5B | Confirm placement rules. Test time zones, pauses, loops and missing timestamps. |
| V5D | V5C | Manage gallery and text memories. Verify reuse and deletion. |
| V5E | V5D | Confirm main map filters. Check route and location controls still work. |
| V5F | V5D, V3 | Agree on optional memory visibility and duration. Check timing in player and MP4. |
| V6 | V4, V5F | Confirm editor and preview. Save independent presentations per workout and reopen after restart. |
| V7 | V6 | Confirm masking scope. Default off. Test every visible layer, including overview and memories. Share via Android and preserve document saving. |
| V8A | V1 | Assess foreground dependence on hardware. The Samsung stopped supplying frames when backgrounded. No lock test was authorized. |
| V8B | V8A, V7, user decision | Deferred by the user. Keep the current foreground-only renderer. Study background and locked-screen operation separately. |
| V9 | V5E, V7 and V8B if approved | Integrated regression run, outstanding risks, documentation and final local checkpoints. |

After V1, run V2–V4 in parallel with V5A–V5D when staffed. V5E can proceed independently of V5F. Reassess the longer branch at the V6 join. V8A may run early without changing the foreground architecture.

## Integration rules

The lead owns the log, integration, Compose, lifecycle, resources, sharing, device access, configuration, docs and Git. A owns rendering and timing in ReplayVideo, WorkoutReplay and replay assets. B owns Room, migrations and local memory and presentation storage. C independently checks high-risk changes, read-only unless assigned specific tests. Activate only the roles needed, at most three subagents. Give each a task ID, relevant evidence, exclusive files and a validation target. Serialize schema changes, builds, device use and commits. The lead reviews actual diffs and reproduces findings.

Before parallel work agree on the smallest shared contract for the lot. Kotlin owns quality, dimensions, total time, frame timestamps, route sampling and cancellation. JS renders that sample and restores the player. Keep segment breaks, the export clock and the existing WebMessagePort boundary. Define persistence IDs, ownership and deletion before data/UI integration. Define which geometry, images and text may enter the renderer before implementing masking.

For each completed change verify targeted tests, build, lint, JS syntax when relevant, and device behavior where needed. Record results, untested cases, files and the next action in the log. Follow [repository rules](../AGENTS.md) for local commits. Avoid new dependencies or a replacement engine without measured need.
