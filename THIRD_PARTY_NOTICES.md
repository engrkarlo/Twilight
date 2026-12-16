# Third-party notices

Twilight (c) 2026 siberanka is licensed under the Twilight License (see `LICENSE`). The works below are **not**
Twilight's. Two of them ship inside `Twilight.jar` under `bundled-packs/` and stay unmodified there (only whitespace
and comments are dropped when a UI file is written into the built pack); GeyserFontFixer Fidelity is **not in the JAR**
and is downloaded from its author's repository at runtime. Each is used only when the matching `bundled-packs.*`
switch in `config.yml` is on. Each third-party work keeps its own authors and licence; nothing in the Twilight
License replaces them.

Added in 1.0.6-dev-1 by Karlo_W (https://github.com/engrkarlo), in the fork https://github.com/engrkarlo/Twilight.

## GeyserFontFixer Fidelity

- Switch: `bundled-packs.geyser-font-fixer`
- Author: Klisee (www.klisee.com), pack version 1.1.2
- Files used: `font/glyph_*.png` and `font/default8.png`
- Source: https://github.com/Klisee/GeyserFontFixer, folder "GeyserFontFixer Fidelity", pinned to commit
  `bf3114daa8add274ae93ff3054b563239eb83c12`. **Not shipped in the JAR.** Twilight downloads the files when the switch
  is on, accepts a file only if its SHA-256 matches the list in `bundled-packs/geyser-font-fixer/remote.txt`, and keeps
  them in `plugins/Twilight/cache/bundled-packs/geyser-font-fixer/<commit>/` together with the author's `LICENSE` and
  `CREDITS`, which are downloaded and checked the same way.
- Licence: GNU General Public License, version 3 (the full text is the `LICENSE` file in that folder).
- Credits stated by the pack (its `CREDITS` file):
  - Monocraft, part of the font is taken from https://github.com/IdreesInc/Monocraft/
  - Glyph Tools, which added symbols Bedrock lacks: https://github.com/NhanAZ/glyph
  - Special thanks to coztellation, for making much of the project possible and permission to use her work.
- Not used: the pack's translation files, icon and manifest.

## Flat Glass Panes

- Switch: `bundled-packs.flat-glass-panes`
- Origin: **the fork author's own assets** (Karlo, engrkarlo), used in his own resource pack. Not third-party.
- Files used: `ui/ui_common.json`, `ui/chat_screen.json`, `ui/stonecutter_screen.json`, `ui/trade_2_screen.json`

## No Red Scoreboard Numbers

- Switch: `bundled-packs.no-red-scoreboard-numbers`
- Origin: pack version 1.0.0. The file itself credits: "Original UI modification by DuneSciFye, from
  ofunny/ofunnysBedrockExamples." (the comment line is dropped from the built pack and kept here).
- File used: `ui/scoreboards.json`
- Licence: not stated in the pack. See "Open points" below.

## Open points

- The No Red Scoreboard Numbers pack states no licence. It is credited as found. If you know its author or licence,
  or an author asks for removal, open an issue or a pull request.
- GeyserFontFixer Fidelity is GPL-3.0, a different licence from Twilight's. Because it is not in the JAR, Twilight
  and its releases do not redistribute it. A server that switches it on copies the files into the resource pack it
  hands to players; whether that counts as conveying a GPL work, and what the server owner must then provide (licence
  text, credits, source), is a legal question this repository does not settle. See `docs/BUNDLED_PACKS.md`.
- Names of other projects and products belong to their owners and only name where the files come from.
