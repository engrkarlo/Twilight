# RGB gradient branch changelog

## Unreleased

- Added a Bedrock RGB glyph-bank compiler with 32 base colours including neutral greys and visible non-space ASCII variants.
- Allocated glyphs from curated Unicode ranges, skipping occupied font pages and writing a versioned `twilight/rgb-glyphs.json` manifest.
- Reused the vanilla ASCII font texture for glyph masks when available, with a small AWT fallback; left spaces native to preserve their advance.
- Added a runtime CIE Lab matcher that combines each pre-coloured glyph with Geyser's 28 Bedrock tint codes, with a bounded colour cache and nearest-legacy-tint fallback for unsupported Unicode.
- Integrated RGB substitution into chat, player-list display names, scoreboard text, entity custom names/text displays, action bars, titles, subtitles, and boss-bar titles.
- Added compiler and runtime unit tests.
- Documented the renderer, coverage limits, deployment requirements, and KaizerHUD-Studio attribution.

### Compatibility notes

- Rebuild and redeploy the Bedrock resource pack after updating.
- RGB atlas generation and packet rewriting require Geyser integration plus `ui.java-text-layout` and `ui.java-text-surfaces`.
- Printable ASCII receives the custom glyph treatment; unsupported Unicode uses the nearest Bedrock tint and its native glyph.
- If safe font pages are exhausted, RGB atlas generation is skipped rather than overwriting an occupied page.
