# Bedrock resource-pack parity

This document records the compatibility work planned for Twilight's generated Bedrock pack.

## Source packs

The three supplied packs were inspected as source material:

- **GeyserFontFixer.Fidelity**: Bedrock font glyph pages, default font image, language files, credits and GPL-3.0 license.
- **NoRedScoreboardNumbers**: a Bedrock scoreboard UI override in `ui/scoreboards.json` that hides the sidebar score-number control.
- **flat_glass_panes**: Bedrock UI overrides for the stonecutter, shared UI, trade and chat screens.

## Runtime integration

The compiler now has three independent switches under `bedrock-packs`:

- `small-caps`
- `no-red-scoreboard-numbers`
- `flat-glass-panes`

Each enabled feature is merged into Twilight's generated pack before JSON minification and ZIP creation. The switches are part of the build fingerprint, so changing one requests a rebuild. UI JSON is recursively merged by object key; a patch replaces only colliding leaf values.

The runtime loader now reads the three original `.mcpack` archives from the plugin classpath at `/bedrock-parity/`; it does not extract files to an operator-managed directory. The required resource names are `GeyserFontFixer.Fidelity.mcpack`, `NoRedScoreboardNumbers.mcpack`, and `flat_glass_panes.mcpack`. Only assets for enabled features are merged into the generated pack. The GeyserFontFixer license and credits are copied to `licenses/geyser-font-fixer/` inside the generated pack.

## Integration requirements

These files cannot safely be installed by blindly extracting each pack over Twilight's output. The UI JSON files must be merged with Twilight's generated UI definitions, preserving unrelated definitions and avoiding duplicate keys. Font pages and language files must be carried through with their original paths and attribution.

The No Red Scoreboard Numbers and Flat Glass Panes UI changes still need validation against the target Bedrock UI schema and live Geyser/Bedrock clients. The three source packs are not bundled into the plugin jar yet; operators must stage their extracted files in the directory layout above.

## Attribution and licensing

GeyserFontFixer.Fidelity includes a GPL-3.0 license and a CREDITS file. Its font assets must remain separately identifiable, retain that license and credits, and must not be relicensed under Twilight's project license. The original CREDITS and LICENSE files are to accompany any redistributed assets. This feature must be reviewed for license compatibility before release.

The other two supplied packs should retain their own manifest/author attribution where applicable; do not assume their licenses from their filenames.

## Status

The compiler hooks, independent config switches and rebuild fingerprint are implemented. The loader has been switched to bundled classpath resources, but the three binary `.mcpack` archives still need to be committed under `twilight/src/main/resources/bedrock-parity/`. Live Bedrock validation has not been performed. This remains a draft until the supplied assets are packaged or staged automatically, builds pass, and the UI patches are verified in-game.
