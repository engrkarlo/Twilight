# Graphical Java dialogs (experimental)

Twilight can compile bitmap fonts into separate Bedrock UI textures and render supported inline Java dialogs using a graphical server Form. This is the first prototype of the dialog engine, intended for the Crop & Kettle Cookbook and similar graphical datapacks.

## Try it

1. Keep the Crop & Kettle datapack installed in the world and include its Java resource pack in Twilight's sources.
2. Set `dialogs.enabled: true` in Twilight's config (it is off by default during this prototype).
3. Run `/twilight convert`, check the report for `graphical_dialog_glyphs`, and restart/reconnect with the rebuilt pack. The feature currently needs local Geyser and Twilight's per-session live pack tracking.
4. Open the Cookbook on Java and Bedrock. Check backgrounds, glyph placement, bookmarks, arrow navigation, recipe links, locked pages, and the Done action.

## How it works

- The compiler extracts original bitmap cells, their dimensions, ascent and advances, including negative spaces. It prioritizes fonts referenced by datapack dialogs and bounds the total texture budget.
- Runtime receives the resolved inline dialog after Java has run its macros. Nested translated components are expanded using the locale resources in the actual offered pack. Each line is centered by its final advance, preserving overlapping artwork. Ordinary labels use approximate Bedrock text metrics/colors.
- The pack uses a marked long Form and a reusable button collection factory. Each cell carries dimensions, position, artwork and a real response slot. Ordinary long Forms and custom Forms keep the original routing.
- Click actions and explicit buttons go through Geyser's existing dialog manager and player command checks. Hover-only text opens a native Details dialog on touch. Back restores a graphical copy of the same page; additional hover-only details on that copy are disabled until the next Java page update to keep nested NBT bounded. Java controls progression. The bridge never executes datapack commands as console.
- The bridge rewrites the inline dialog packet rather than subclassing Geyser's version-dependent Dialog classes. Graphical mode activates only for sessions known to have been offered a matching Twilight pack. Unsupported inputs, dialog types or unknown fonts retain the original Geyser translator.

## Still to verify

This is not yet a claim of visual parity. The dynamic JSON UI position/size bindings must be tested on the actual Bedrock versions and devices. Native text wrapping and colors are approximate, the canvas is bounded, and hover details currently use a separate native screen rather than a mouse hover overlay. Static registry dialogs, item bodies, dialogs with inputs, full font reference/filter support, proxy-only Geyser, external `server_form.json` conflicts (including OrionParity) and full Crop & Kettle content conversion still need follow-up. The prototype does not copy KaizerHUD-Studio code or package Crop & Kettle assets in the repository; it converts the administrator's own supplied assets.

The original Twilight license and attribution are unchanged.

## Crop & Kettle model compatibility

The item resolver now expands dynamic children of composite models into combined layers with Geyser-compatible predicates. Repeated custom-model-data flags and ranges are combined, contradictory flags are pruned, and optional empty layers are retained. This addresses the scan failure seen with 17 Crop & Kettle item definitions (including Doughboy, Booze and faucet models). Unsupported client-only properties still use their usual branch; arbitrary runtime model conditions and exact dynamic display-entity state matching are not guaranteed. Expansion has a bounded work and variant limit, and errors name the failing definition.

Bitmap font textures do not need to divide evenly by their glyph grid. Both font compilers now use Java's integer cell dimensions and report ignored trailing pixels as a notice, not a strict conversion error. Zero-sized cells remain invalid. The original source images are never rewritten or stretched.

## Placement, crops and cooking stations

Crop & Kettle places temporary skull blocks, then replaces them with server-owned functional blocks and item displays. Seeds use the Java `using_item` criterion, not vanilla seed placement. Twilight now reads literal stacks even if name or custom data comes before the model component, discovers storage-backed display models within their function family, preserves declared use components in Geyser's mappings (with bounded client use duration), and prefers the actual mapped item variant for non-model-bone displays. The hopper UI uses the native desktop five-slot layout in the pocket profile when Java container layout is enabled. The form factory uses current native typed form controls and collection binding. These changes require rebuilding and reconnecting; the actual client rendering and placement remain to be tested. The server's datapack remains responsible for placement, inventory consumption and crop growth. Per-position suppression of functional carrier blocks is not implemented by this patch.

The graphical form controls now declare their dynamic offset and absolute size properties before binding them, use typed button factory entries and preserve native global title binding. The compiler also keeps explicit Java component removals (notably skull furniture's removed equippable component and the books' removed written-book content), maximum stack sizes and glint overrides in the Geyser mapping. A bounded runtime diagnostic identifies whether the graphical catalog was used and how many cells were encoded. These are source-level compatibility corrections; the actual reason a particular client closes a form must still be verified in the client content log if it persists.

## Runtime reliability follow-up

The graphical screen now attaches through an additive native server form factory and updates collection bindings as data becomes available. Marked forms rejected with USER_BUSY can be retried twice by the network layer without changing their original response ID; explicit closes and other forms are not retried. Item display actors bypass the general packet coalescer because the display bridge already owns batching and interpolation. On local Paper, a permitted block click with a custom consumable whose original use duration is at least one hour can start a short real use window if a normal Java use packet did not activate it. This lets the datapack's existing advancement and raycast run; it does not execute seed functions or change blocks directly. Folia and proxy-only use fallbacks are not included. These changes are designed to address the live reports; they still require client testing. No global hopper or crop texture replacement is made.

Placed datapack display models now have an independent, validated custom-model-data selector catalog for flag, string and range variants. Incomplete or unsupported groups retain the existing mapping fallback; the runtime reads actual Java stack values on each update. Repeated container title layouts are cached by pack metrics, locale, screen type, UI profile and title (256 entries), not by container ID. This reduces repeated title-layout work but does not establish client-side GUI latency or eliminate all carrier-block artifacts.

Build validation: inspect the generated UI as JSON instead of matching whitespace in its pretty-printed representation. Explicit farmland and dirt targets are accepted by the permitted long-use fallback even when a Paper build considers them interactable.
