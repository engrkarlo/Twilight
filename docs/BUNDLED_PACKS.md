# Bundled packs

> Added in 1.0.6-dev-1. Credits and licences: [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md).

Twilight can merge three small, ready-made Bedrock resource pack fragments into the pack it builds, so Bedrock
players get them without a second pack (which Geyser would have to stack and which can fight with Twilight's
own UI files). Every one is **off by default**. Two ship inside the JAR; the font pack is **downloaded at runtime**
because its GPL-3.0 licence differs from Twilight's and it is not part of the JAR.

```yaml
bundled-packs:
  geyser-font-fixer: false
  flat-glass-panes: false
  no-red-scoreboard-numbers: false
```

Changing a switch needs a rebuild (`/twilight convert`), like the other pack conversions. Invalid values (anything
but `true` or `false`) are reset by Twilight's configuration maintenance, like other invalid settings.

| Key | What it does | Files it adds | Credit |
| --- | --- | --- | --- |
| `bundled-packs.geyser-font-fixer` (downloaded) | Replaces Bedrock's default font pages: small caps and symbols Java has and Bedrock lacks. Changes all plain Bedrock text. | `font/glyph_*.png`, `font/default8.png` (25 files) | GeyserFontFixer Fidelity by Klisee, GPL-3.0 (uses Monocraft and Glyph Tools) |
| `bundled-packs.flat-glass-panes` | Glass panes drawn flat like Java in inventories, trades, the stonecutter and chat suggestions. | `ui/ui_common.json` (merged), `ui/chat_screen.json`, `ui/stonecutter_screen.json`, `ui/trade_2_screen.json` | Karlo (engrkarlo): own assets, used in his own resource pack |
| `bundled-packs.no-red-scoreboard-numbers` | Hides the red sidebar score numbers. | `ui/scoreboards.json` | DuneSciFye, from ofunny/ofunnysBedrockExamples |

## Before and after

Screenshots from a Bedrock client, taken by the fork author (Karlo, engrkarlo). **Without** is every `bundled-packs`
switch `false`; **With** is all three `true`. The pack column says which switch causes the difference, because all
three were on at the same time in the "With" shots.

Setup used for the screenshots:

- A PaperMC server running Geyser-Spigot, build 1333, with Twilight, and a Bedrock client joining through Geyser.
- The sidebar scoreboard is drawn by the [TAB plugin by NEZNAMY](https://github.com/NEZNAMY/TAB); Twilight does not
  provide scoreboards. The "TWILIGHT SB TEST" text in the shots is that plugin's test layout.

| Screen | Without (all `false`) | With (all `true`) | What changes, and which switch |
| --- | --- | --- | --- |
| Chest with stained glass panes | <img src="images/bundled-packs/chest-off.jpg" width="260" alt="chest-off.jpg"> | <img src="images/bundled-packs/chest-on.jpg" width="260" alt="chest-on.jpg"> | Panes get the Java-style bordered, glassy look (`flat-glass-panes`). The stack counts are drawn in the font pack's glyphs (`geyser-font-fixer`). |
| Creative inventory, Construction tab | <img src="images/bundled-packs/creative-off.jpg" width="360" alt="creative-off.jpg"> | <img src="images/bundled-packs/creative-on.jpg" width="360" alt="creative-on.jpg"> | Same pane change in the creative item grid (`flat-glass-panes`). |
| Sidebar scoreboard | <img src="images/bundled-packs/scoreboard-off.jpg" width="240" alt="scoreboard-off.jpg"> | <img src="images/bundled-packs/scoreboard-on.jpg" width="240" alt="scoreboard-on.jpg"> | The red score numbers (12 to 1) on the right are gone (`no-red-scoreboard-numbers`); the text uses the font pack's glyphs (`geyser-font-fixer`). |
| Hotbar with stained glass panes | not captured | <img src="images/bundled-packs/hotbar-on.jpg" width="360" alt="hotbar-on.jpg"> | Panes in the hotbar, drawn flat (`flat-glass-panes`). |
| HUD with chat and scoreboard | not captured | <img src="images/bundled-packs/hud-font-on.jpg" width="360" alt="hud-font-on.jpg"> | Small caps and Java-like symbols in chat and on the scoreboard, which stock Bedrock lacks (`geyser-font-fixer`); no red score numbers (`no-red-scoreboard-numbers`). |

The "With" scoreboard and chat shots show touch-control buttons and a translucent panel from the client, not from these
packs. The screenshots are for orientation only; what you see depends on your client, platform and other packs.

## How they are merged

- Twilight's own output always wins. A file the build already produced (for example one of Twilight's glyph pages)
  is never replaced; the bundled file is skipped and the build report says so.
- UI files that Twilight also writes (`ui/ui_common.json`, used by `ui.java-container-layout`) are merged control by
  control: Twilight's controls stay, the bundled controls it does not define are added. A file in another namespace
  is left alone.
- Only the files listed above are used. The packs' manifests, icons and translation files are not, so Twilight's
  pack identity, name and `texts/` files are unchanged.
- Each merged pack adds one line to the build notices naming the pack, its author and its licence.

## The font pack is downloaded

`bundled-packs.geyser-font-fixer: true` makes the next build fetch GeyserFontFixer Fidelity from its author's
repository, github.com/Klisee/GeyserFontFixer. Nothing of it is in Twilight's JAR.

- One pinned commit and one host (`raw.githubusercontent.com`). `bundled-packs/geyser-font-fixer/remote.txt` in the JAR
  lists every file with its SHA-256; a file whose hash differs is discarded, never used and never cached. Updating
  the font means a new Twilight build that pins a newer commit, not a silent change on your server.
- Files are kept in `plugins/Twilight/cache/bundled-packs/geyser-font-fixer/<commit>/`, with the author's `LICENSE`
  and `CREDITS`. Later builds use the cache and need no internet. Delete the folder to force a new download.
- No internet, GitHub down, or a hash mismatch: the pack is built **without** the font, the build report says why,
  and the next build tries again. The build never fails because of it.
- It is GPL-3.0. Twilight does not redistribute it, but a server that turns it on puts the files into the pack it
  gives players. Whether and how the GPL then applies to you (licence text, credits, source) is your call to check;
  this is not legal advice. Leave the switch off if you are unsure.

## Things to know

- `geyser-font-fixer` changes how every plain Bedrock text is drawn. Java text layout (`ui.java-text-layout`) and
  Java menu images rely on glyph widths; the interplay has not been tested with live Bedrock clients. If menu art
  no longer lines up, switch it off.
- The other two only touch UI definitions that are separate from Twilight's chest, text and boss bar layouts.
  Two packs that change the same Bedrock UI element (for example another server pack that also edits
  `ui_common.json`) can still conflict on the client; Bedrock applies packs in stack order.
- All three have `min_engine_version` 1.20.0 in their own manifests; Twilight's pack requires 1.21.0.

## Licences

GeyserFontFixer Fidelity is GPL-3.0 (downloaded, not in the JAR); No Red Scoreboard Numbers states no licence; Flat
Glass Panes is the fork author's own work. Twilight's own
license is different. Read the open points in [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md) before you
redistribute a build or a pack. `META-INF/THIRD_PARTY_NOTICES.md` is added to every JAR.

## For maintainers

- Local packs live in `twilight/src/main/resources/bundled-packs/<id>/`; `files.txt` lists the files to merge.
  Remote packs (`Pack.remote()`) have only `remote.txt` there: `commit=`, `base=` (https, `raw.githubusercontent.com`,
  containing the commit) and one `<sha256> <path>` line per file. To bump the font, change the commit, base and
  hashes together; `BundledPacksTest` rejects an unpinned or non-GitHub base.
- `BundledPacks` (compiler package) does the merge; it is called from `BedrockPackCompiler` before the pack manifest
  is written. `BundledPacksTest` checks the index, the collision rules, the config defaults and that every pack is
  credited here and in `THIRD_PARTY_NOTICES.md`.
- To add a pack: add an entry to `BundledPacks.Pack`, its resources and `files.txt`, a `bundled-packs.<id>` switch with
  comments in `config.yml`, and credits in both documents. The test fails until all of them exist.
