# RGB gradients for Bedrock text

Twilight now builds a bounded RGB glyph bank into each generated Bedrock pack and uses it while rewriting text packets.

## Rendering model

Bedrock does not offer Java's arbitrary per-character RGB text colours through its legacy text-formatting codes. Twilight therefore uses the same broad strategy as Kaizer's public Bedrock hex implementation:

1. The pack compiler generates a bank of pre-coloured bitmap glyphs.
2. Each supported character has 32 base-colour variants.
3. The runtime chooses the base glyph and one of Geyser's 28 supported Bedrock tint codes whose multiplicative result is perceptually closest to the requested RGB value.
4. The runtime substitutes the character with that glyph and tint before Geyser translates the packet.

The runtime colour search uses CIE Lab distance. The base palette combines 24 high-brightness hue/saturation colours with eight neutral luminance bases; the tint is applied by Bedrock at draw time. Colour matches are cached with a bounded cache.

## Packet surfaces

RGB substitution is applied to:
- Player and system chat
- Player-list/tab display names
- Scoreboard objective titles, team display names/prefixes/suffixes, and score display text
- Entity custom names and text-display metadata (including hologram plugins that use text displays)
- Action bars, titles, subtitles, and boss-bar titles

The existing Java text-layout pass runs after RGB substitution. Packets with no RGB glyph manifest continue unchanged. Holograms implemented as text displays are covered by entity metadata; holograms rendered by a plugin through some other packet or by a non-text entity are outside this path.

## Coverage and limits

- The glyph bank covers visible ASCII characters (U+0021 through U+007E); spaces deliberately remain native so their proportional advance is preserved. Other Unicode characters keep their original glyph and use the closest Bedrock tint instead of a custom RGB bitmap.
- The bank contains 32 base colours combined with 28 Bedrock tint codes. This is an approximation of arbitrary 24-bit RGB, not a mathematically exact representation of all 16.7 million colours.
- When Twilight can read the vanilla `ascii.png` texture, the glyph masks are sourced from it. Otherwise the compiler falls back to an 8-pixel monospaced AWT glyph mask.
- Glyph pages are allocated only from a curated list of candidate Unicode ranges and skipped when the corresponding page is already occupied by another resource-pack font.
- The runtime requires Geyser integration and the existing `ui.java-text-layout: true` and `ui.java-text-surfaces: true` settings. The defaults enable both. Rebuild/redeploy the Bedrock pack after updating Twilight so the new glyph pages and manifest are included.
- If the pack cannot allocate enough safe glyph slots, generation is skipped and RGB text remains on the normal Bedrock fallback path.

## Manifest

The compiler writes `twilight/rgb-glyphs.json` with a version, the ordered base-colour palette, and the codepoint variant list for each supported ASCII character. The runtime validates the manifest version and each glyph's variant count before using it.

## Kaizer credit

The architecture is informed by the public **KaizerHUD-Studio** project by its authors, particularly its J2B Bedrock glyph generator and KaizerCore runtime colour matcher:

- Repository: https://github.com/tomzangsad/KaizerHUD-Studio
- Converter: https://github.com/tomzangsad/KaizerHUD-Studio/tree/main/plugins/KaizerConverter
- Runtime: https://github.com/tomzangsad/KaizerHUD-Studio/tree/main/plugins/KaizerCore

Twilight's implementation in this branch is independently written and does not copy Kaizer source code or bundled assets. Kaizer is credited as prior art and architectural inspiration. Consult the KaizerHUD-Studio licence before copying or adapting any of its code or assets.
