# Bedrock resource-pack parity

This document records the compatibility work planned for Twilight's generated Bedrock pack.

## Source packs

The three supplied packs were inspected as source material:

- **GeyserFontFixer.Fidelity**: Bedrock font glyph pages, default font image, language files, credits and GPL-3.0 license.
- **NoRedScoreboardNumbers**: a Bedrock scoreboard UI override in `ui/scoreboards.json` that hides the sidebar score-number control.
- **flat_glass_panes**: Bedrock UI overrides for the stonecutter, shared UI, trade and chat screens.

## Integration requirements

These files cannot safely be installed by blindly extracting each pack over Twilight's output. The UI JSON files must be merged with Twilight's generated UI definitions, preserving unrelated definitions and avoiding duplicate keys. Font pages and language files must be carried through with their original paths and attribution.

The finished implementation should expose independent configuration switches for the three features, defaulting to the documented behavior, and include the switches in the generated-pack rebuild fingerprint so changing a switch rebuilds the pack. The No Red Scoreboard Numbers and Flat Glass Panes UI changes must be tested against the target Bedrock UI schema.

## Attribution and licensing

GeyserFontFixer.Fidelity includes a GPL-3.0 license and a CREDITS file. Its font assets must remain separately identifiable, retain that license and credits, and must not be relicensed under Twilight's project license. The original CREDITS and LICENSE files are to accompany any redistributed assets. This feature must be reviewed for license compatibility before release.

The other two supplied packs should retain their own manifest/author attribution where applicable; do not assume their licenses from their filenames.

## Status

This is an implementation checklist, not a claim that the runtime integration is complete. In particular, asset merging, config loading, build fingerprinting, runtime pack deployment and in-game Bedrock validation remain required before this work is ready to merge.
