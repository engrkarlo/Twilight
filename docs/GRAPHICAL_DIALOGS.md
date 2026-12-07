# Java dialog rebuild — clean baseline

The previous experimental graphical renderer and the subsequent Phase 1–5 laboratory have been retired. The new [Java-dialog-first plan](dialog-rebuild-plan.md) supersedes the laboratory roadmap. Remove old dialog-lab packs manually from Geyser's packs directory; they are not part of the generated production pack. Stock Geyser receives the original Java dialog, registry, book and close packets. No title marker, form override, action rewriting, suppression, deferral or form replay remains. Graphical cookbooks are **not** supported in this baseline.

- Existing `dialogs.enabled` is ignored; config maintenance adds `dialogs.extract-assets: false` without changing other settings. Optional offline glyph/sprite extraction is retained, without a UI override or runtime catalog.
- Run `/twilight convert` if automatic startup conversion is disabled. After the clean pack deploys, restart Geyser/server and reconnect before testing. Check for old pack copies or client UI packs if native forms are still broken.
- The report now includes `dialog_renderer: native_geyser` and `dialog_asset_glyphs`. Trace is opt-in and observes only.
- Existing unrelated conversion changes are retained below. A green CI run does not verify Bedrock presentation or datapack gameplay.

## Crop & Kettle model compatibility

The item resolver now expands dynamic children of composite models into combined layers with Geyser-compatible predicates. Repeated custom-model-data flags and ranges are combined, contradictory flags are pruned, and optional empty layers are retained. This addresses the scan failure seen with 17 Crop & Kettle item definitions (including Doughboy, Booze and faucet models). Unsupported client-only properties still use their usual branch; arbitrary runtime model conditions and exact dynamic display-entity state matching are not guaranteed. Expansion has a bounded work and variant limit, and errors name the failing definition.

Bitmap font textures do not need to divide evenly by their glyph grid. Both font compilers now use Java's integer cell dimensions and report ignored trailing pixels as a notice, not a strict conversion error. Zero-sized cells remain invalid. The original source images are never rewritten or stretched.

## Placement, crops and cooking stations

Crop & Kettle places temporary skull blocks, then replaces them with server-owned functional blocks and item displays. Seeds use the Java `using_item` criterion, not vanilla seed placement. Twilight now reads literal stacks even if name or custom data comes before the model component, discovers storage-backed display models within their function family, preserves declared use components in Geyser's mappings (with bounded client use duration), and prefers the actual mapped item variant for non-model-bone displays. The hopper UI uses the native desktop five-slot layout in the pocket profile when Java container layout is enabled. These changes require rebuilding and reconnecting; the actual client rendering and placement remain to be tested. The server's datapack remains responsible for placement, inventory consumption and crop growth. Per-position suppression of functional carrier blocks is not implemented by this patch.

The compiler keeps explicit Java component removals, maximum stack sizes and glint overrides in Geyser mappings.

## Runtime reliability follow-up

Item display actors bypass the general packet coalescer because the display bridge already owns batching and interpolation. On local Paper, a permitted block click with a custom consumable whose original use duration is at least one hour can start a short real use window if a normal Java use packet did not activate it. This lets the datapack's existing advancement and raycast run; it does not execute seed functions or change blocks directly. Folia and proxy-only use fallbacks are not included. These changes are designed to address the live reports; they still require client testing. No global hopper or crop texture replacement is made.

Placed datapack display models now have an independent, validated custom-model-data selector catalog for flag, string and range variants. Incomplete or unsupported groups retain the existing mapping fallback; the runtime reads actual Java stack values on each update. Repeated container title layouts are cached by pack metrics, locale, screen type, UI profile and title (256 entries), not by container ID. This reduces repeated title-layout work but does not establish client-side GUI latency or eliminate all carrier-block artifacts.

Build validation: inspect the generated UI as JSON instead of matching whitespace in its pretty-printed representation. Explicit farmland and dirt targets are accepted by the permitted long-use fallback even when a Paper build considers them interactable.
