# Java-dialog-first rebuild

## Historical reset baseline

The Phase 1–5 laboratory is retired from the active source tree at the user's request (December 7, 2026). The previous Phase 0 cleanup commit 208189d is the code baseline. The old experiments remain in Git history; 9f963495c7847a79648d3d97926c51abf8cea435 is the last lab commit. No force push or merge. Existing production conversions, optional offline dialog asset extraction and read-only Geyser/Bedrock packet tracing remain intact. No new renderer or production dialog interception is enabled.

Deployment: remove all dialog-lab-p*.zip/.mcpack copies from Geyser's packs directory manually, preserve other packs, replace the JAR, rebuild the clean Twilight pack if necessary, restart Geyser/server and reconnect. Existing configuration can remain; dialogs.lab-enabled is obsolete and ignored. The old /twilight dialogtest command no longer exists. Verify ordinary forms, registered and inline Java dialogs as handled by stock Geyser, ordinary written books and unrelated content. Full live regression is pending.

## New goal

Start from actual standard Java dialogs (registered and inline) rather than hand-authored Bedrock cookbook layouts. The visual target is the Novaic BedrockGen demonstration: original Java-style controls, columns, title, scroll area, transparent surroundings and original Crop & Kettle font artwork. The demonstration is evidence of appearance only, not proof of its private implementation, arbitrary action support or persistent UI. No BedrockGen code is included. KaizerHUD Studio is a reference for native JSON UI factory routing and collection-generated controls; its GPL-3.0 source must not be copied without license review. Keep stock Geyser/Floodgate compatibility, no mandatory client mods or fork, no datapack-specific production rules.

## Rebuild sequence

1. Audit the actual Java dialog protocol and Geyser's native translator against the pinned and deployed versions: registry IDs, inline definitions, types, body, inputs, action payloads, close/escape, chaining, localization and lifecycle. Use real Java dialog commands or plugin fixtures; do not introduce an independent fake cookbook.
2. Implement a transport-neutral normalized dialog model and tests using real protocol structures. Preserve original server action semantics and player authority. Establish native fallback for unsupported content and verify ordinary dialogs with actual responses.
3. Build a minimal Java-style graphical renderer for real notice, confirmation and multi-action dialogs, including columns, widths, text, title and scroll behavior. Evaluate one exclusive form router and native collection generation rather than competing factories. Live-test native form compatibility. Keep graphical UI opt-in until proven.
4. Extend general component layout and original resource-pack font handling: nested translations, font inheritance, bitmap providers, advances/ascent, spacing, sprites and interactive components. Test actual Crop & Kettle and Stellarity when available; no namespace-specific production branches.
5. Support real input/response semantics, close behavior, chained dialogs, registered dialogs and larger grids. Investigate written-book/virtual lectern conflict with actual packet and item-use-statistic evidence; preserve ordinary books and lecterns.
6. Hardening, pack coexistence, version compatibility, caching, performance and regression tests. Client-side navigation is useful only for preloaded local data; server-authoritative changes must not be skipped. Persistent server-reactive UI is a separate unproven capability; do not promise it from SimpleForm.

Keep PR #2 on feat/dialog-support. Require explicit live evidence for each new milestone. Do not claim universal or pixel-perfect conversion until demonstrated. The previous Phase 1–5 roadmap is superseded.

## Implemented first milestone

The standard-dialog path in [the setup and live checks](GRAPHICAL_DIALOGS.md) uses the pinned Geyser 2.12.1 translator, its registry, and the existing Bedrock server-form factory. The bridge changes presentation fields on copies of eligible definitions. Missing registry data and unsupported bodies pass through. Native input controls share one form and one submit handler. Tests cover registry ordering, retained actions and input fields, fallback selection, UI routing and button assets.

Next, capture the same ordinary dialogs on Java and Android. Use those comparisons to refine sizing, focus and wrapping before adding bitmap layout and cookbook-specific test fixtures.

R2 standard renderer accepted for tested notice, multi-action and confirmation actions on Android (build #88). R3 is a visual polish and lifecycle revision before custom font/component work. Real widget extraction, locked routes and inline chain support implemented; live validation remains pending. Do not label native form reopening as persistent navigation.

R4 accepted as the standard-dialog baseline; smooth close/reopen accepted as native transport behavior. Phase 3A experimental bitmap scene compiler and exact-match inline body resolver added behind opt-in. Full dynamic graphical composition and interactive cookbook support remain pending.

3A live accepted: original cover, standard regression, scrolling. 3B adds bounded source-derived macro composition, per-line centering, empty spacer bodies and native action promotion for supported click events. Full graphical hit regions, arbitrary mixed content, all recipe variants, and lectern lifecycle are not complete.

## New staged continuation (Build #98 baseline)
Stage 1: restore #98 source, remove #99 ordered registration guesswork and temporary scene learning; keep R4 and source-derived front covers, mixed-color resolution and reusable extracted glyphs. Preserve unrelated commands and settings. Stage 2: extract a transport-neutral runtime glyph layout model and pack-backed assets, test actual mixed interiors. Stage 3: investigate opt-in persistent virtual inventory transport with isolated UI, safe session ownership and fallback. Stage 4: preserve original Geyser/Java actions, close/clear lifecycle and prevent stale responses. Stage 5: clickable regions and live cookbook regressions, then lectern conflicts. No claim of a completed persistent viewer until real client validation.

Stage 2 implements the shared catalog and ordered runtime draw model, stores ASCII metrics in the pack, and adds passive per-session inline-layout diagnostics. Stage 3 remains the new viewer transport; Stage 4 owns action execution. Do not confuse READY layout diagnostics with client rendering.

Stage 3A: isolated virtual inventory proof, pack-bound palette and marker-only gallery. Test three same-window updates and rejection/close safety on real Bedrock. Stage 3B must validate a scalable per-draw texture/position/color data channel before connecting real dialog actions. Do not claim interior parity from the gallery.
