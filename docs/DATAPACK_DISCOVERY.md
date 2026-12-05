# Datapack and custom content support

Twilight can discover supported custom content from world datapacks and Java resource packs before it appears in-game. This branch also improves weapons, mobs, blocks, furniture and equipment. It builds on Twilight 1.0.2 and uses official Geyser.

For a breakdown of the changes, see the [implementation guide](TECHNICAL_IMPLEMENTATION_HISTORY.md). For the full development history, see the [changelog](../CHANGELOG.md).

## Getting started

1. Back up your current Twilight JAR, configuration and generated pack.
2. Install the new Twilight JAR. Keep Geyser's custom content enabled.
3. Let Oraxen, ItemsAdder or your other provider finish generating its Java pack. Make sure any separate resource packs are included in Twilight's sources.
4. Run `/twilight scan` and `/twilight convert` as needed. Inspect the build report and console for errors or missing content.
5. Restart the server running Geyser after new or changed item, block, skull or entity registrations. If a pack was built after Geyser started, restart again before testing it on Bedrock.

Twilight does not execute datapack commands. It reads supported JSON, literal commands and model references, then builds the Bedrock resources and Geyser mappings. Existing runtime discovery still handles items that appear later. A failed strict build keeps the last known-good pack.

## Settings

These are the branch's additions and changed defaults. Existing configuration values are kept; there is no need to delete your config.

```yaml
generation:
  max-animated-texture-frame: 0

geyser:
  datapack-head-limit: 64
  entity-textures: true
  entity-texture-variants: true
  elytra-per-player: true
```

| Setting | What it does |
| --- | --- |
| `generation.max-animated-texture-frame` | Optional size cap for animated model atlas frames. Use 0 for original size or 64–2048 to reduce large frames. Static sprite icons and glyphs are not resized by this option. |
| `geyser.datapack-head-limit` | Extra static loot skulls to register at startup, after active/configured heads and literal entity heads. 0 disables extra loot registration; 4096 is eager registration and can slow Geyser startup. |
| `geyser.entity-textures` | Convert supported direct mob and projectile texture replacements. |
| `geyser.entity-texture-variants` | Enable supported conditional native mob skins. Requires local Paper and official Geyser; restart after catalog changes. |
| `geyser.elytra-per-player` | Show custom wings per wearer. This is now true for new configs; an existing false is preserved. |

Keep `vanilla-override: false` unless you intentionally want to replace vanilla presentation. The existing `bedrock-network.enabled` setting controls the network layer used for the horse armor and fishing button workarounds. The existing vanilla asset download setting also governs downloading pinned Bedrock reference files into `cache/bedrock-reference`.

## Checking the result

The build report lists discovered datapack items, display models and heads, unmatched definitions and references, conversion notices, mob variants and texture optimization statistics. A discovered item or a successful conversion is not proof that its appearance matches Java in-game.

- Missing item: check its actual base material, model selector and the provider's regenerated pack.
- Slow startup: check the extra skull registration count. Lower the head limit if necessary.
- Missing furniture or mobs: check the report, the active pack and whether Geyser was restarted after new registrations.
- Custom weapons: compare vanilla and custom variants in first person and third person. Use the real base material for the intended gameplay (a sword configured as a sword will not act like a spear).
- Pack conflicts: another Bedrock pack or extension may replace player animations, entity definitions or equipment packets. Isolate overlapping packs during testing.

## Limits

Static discovery cannot resolve every dynamic macro, storage value or arbitrary command. Multipart UV locking and random model selection are approximate. There are still unsupported entity UV layouts, arbitrary Animated Java rigs, Java shaders and complex wearable formats. Official Geyser retains its 25 reusable custom biome appearance slots. Mob variant selection and custom thrown-trident lookup are local Paper features; Folia and remote proxy-only lookup are not implemented for those bridges.

Native fishing line rendering and the custom bow touch crosshair remain limitations. Exact glint, Loyalty rope, unusual models and resource-pack combinations need individual testing. The branch does not claim 100% Java-to-Bedrock conversion.

See the [upstream wiki](../WIKI.md) for the original commands, installation and configuration reference. Twilight's original license and attribution remain unchanged.
