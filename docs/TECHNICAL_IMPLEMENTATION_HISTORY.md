# Twilight fork — technical implementation history

**Scope:** PR #1, `datapack-discovery` into `master`. Original baseline: `7817bbefede555166e0c88296c0afcbafd7dd590` (upstream Twilight 1.0.2). This document distinguishes upstream functionality from additions made in this fork. It covers the changes through the native weapon rig, animated crossbow and Phantom Item Frame follow-up on December 5, 2026. The upstream Twilight License and creator attribution remain intact.

## 1. What existed before the fork changes

The original project was already a Java-to-Bedrock content compiler and a runtime integration layer for Geyser. It discovered plugin-generated assets from Oraxen, ItemsAdder, Nexo, CraftEngine and other supported providers, scanned world datapacks as resource sources, resolved Java item models and modern item definitions, generated texture atlases and Bedrock geometries/attachables, emitted Geyser item mappings, and validated/staged a pack before deployment.

The original server plugin also collected live items from recipes, inventories and provider registries, watched content changes, supported custom blocks, player skulls, furniture and item-display renderers, ModelEngine/BetterModel, glyphs, text and container layouts, sound conversion, locale translation, vanilla asset caching, exact biome appearance slots and optional proxy delivery. These are **not** newly invented features of this PR. Upstream has its own compatibility matrix and visual acceptance records; do not confuse those with this fork's Stellarity results.

The fork's focus is static and conditional datapack discovery, native entity appearances, expanded item/block conversion, and fixing compatibility and performance problems observed in Stellarity 6.0.1 on Paper 26.3 + official Geyser.

## 2. Architecture and conversion flow

1. Sources are resolved by the existing resource index, provider precedence rules and config. In the reported installation the sources include Oraxen pack/cache/ZIP, Stellarity, Terralith, Mini Blocks, More Heads and the explicit Stellarity resource pack. Duplicate paths are indexed according to precedence; this is not a request to execute datapack code.
2. Static discovery identifies actual base item + model selectors, legacy custom model data, equipment information, display carriers and texture profiles. These augment the original live/provider descriptors.
3. The compiler resolves each Java model tree, chooses meaningful client contexts and builds textures, icons, geometry, animations, render controllers, block states, fonts and sounds. Unsupported states are recorded, not counted as verified parity.
4. Geyser mappings bind the Java item/base and predicate to a stable Bedrock identifier. The Bedrock resource pack supplies the corresponding art and animation.
5. The existing validation and deployment mechanisms maintain the last known good pack on strict failures. Runtime adapters register against the served pack and Geyser's lifecycle, not arbitrary untrusted code.
6. Local Paper bridges use entity metadata, actual registry/biome keys and item components to choose the appropriate visuals. The Java server remains authoritative for gameplay.

Key modules: `twilight` contains Paper integration, source collection and compilation; `protocol` contains Geyser adapters, packet translation, network and biome compatibility; the existing proxy modules remain separate. Experimental local-Paper functionality must not be advertised as automatically working on Folia or remote proxies.

## 3. Static datapack and macro discovery

**Files:** `source/DatapackItemCollector.java`, `MacroDisplayDiscovery.java`, `SourceFingerprint.java`, `integration/heads/HeadSources.java`, `TwilightPlugin.java`, `BedrockPackCompiler.java`.

Previously an asset being in a resource pack did not establish which server-side item carried it. The new collector parses known structured datapack files and literal command/SNBT fragments for modern item-model references and base items. It follows supported loot tables, recipes and item modifiers, discovers texture profiles and detects literal display summons. It uses bounded analysis of macro arguments and function relationships to resolve model values passed through matching summon functions. Namespace and carrier matching prevent an unrelated model from being mapped onto every stone block.

Stellarity's custom blocks may be represented by an inventory glow item frame but a placed stone item-display carrier. Both carrier forms can now be discovered. Literal effect-display macros from other namespaces can also be associated with their actual display items.

The source fingerprint includes discovery-relevant datapack content so changes can invalidate stale generated outputs. Existing live discovery remains useful for runtime-generated stacks. Arbitrary commands, storage-driven macros, dynamic NBT expressions and arbitrary Animated Java rigs are not evaluated or executed. Unmapped resource definitions and unmapped discovered references are reported separately.

## 4. Block state and texture compilation

**Files:** `CustomBlockCompiler.java`, `MultipartBlockModels.java`, `JavaModelResolver.java`, `PalettedSprites.java`, `TextureSet.java`.

Multipart states are expanded using their supported conditions and composed into the corresponding geometry. Chorus plants now cover all 64 directional connection combinations; chorus flowers cover all six age states. The old export had only 30 chorus connections and one flower state. Oversized flower geometry is scaled uniformly to the permitted Bedrock bounds. Stable highest-weight selection approximates Java random weighted alternatives; UV locking and exact per-position variation are incomplete.

The macro carrier path adds the six observed placed custom block types (Ashen Froglight, Ender Dirt, Ender Dirt Path, Ender Grass Block, Enderite Block and Rooted Ender Dirt) without globally replacing their underlying vanilla block. Palette/sprite alias lookup retries available source and atlas definitions before declaring a texture missing. Vanilla override policy remains in force.

## 5. Skull loading and sound deduplication

**Files:** `DatapackItemCollector.java`, `HeadSources.java`, `SoundCompiler.java`, config and compiler integration.

Scanning still records all discovered skulls, but the default eager registration budget for extra static loot skulls is 64, after active/configured heads and literal entity heads. Literal item-display profiles have a separate bounded precompilation budget (256). The existing Geyser custom-skull registration system is reused. This trades exhaustive inventory-head registration for less startup work; rare unregistered skulls may need runtime discovery or explicit configuration.

Duplicate sound definition layers are ignored when identical; AppleDouble metadata is excluded. The existing sound compiler remains responsible for actual sound mapping. The fork did not replace the audio pipeline.

## 6. Native mob texture conversion and property-driven variants

**Files:** `BedrockReference.java`, `MobTextureCompiler.java`, `MobTga.java`, `MobVariantCompiler.java`, `integration/mob/MobSkinCatalog.java`, `MobSkinBridge.java`, `TwilightPlugin.java`.

Direct native replacements translate the supported Java dragon/dragon fireball, Enderman and Phantom eye masks, and undyed shulker assets into the expected Bedrock paths/layouts. The TGA codec preserves alpha/emissive channels, within bounded size limits. The compiler does not assume identical UVs for every entity. It reports unsupported replacements such as the Ender Chest and End Gateway Beam.

The Bedrock reference loader requests only bounded assets from a pinned official Mojang bedrock-samples revision, caches them in `cache/bedrock-reference`, and respects the existing vanilla-download setting. No proprietary vanilla reference pack is bundled in the repository.

Conditional skins use two halves:
- Compile supported native registry-variant textures and OptiFine random-entity rules into private textures, native client entity/render controller changes, and `twilight/mob_skins.json`.
- Register integer entity properties with official Geyser. The local Paper bridge chains Geyser's original add/entity-data/remove packet translators, then reads actual entity registry variant, biome and scoreboard tags on the server thread. Selection uses ordered rules and deterministic weighted choices. The result is sent back on the session event loop with a UUID/ID validity check; zero selects vanilla. Periodic bounded reevaluation handles biome/tag changes when metadata alone does not change, and explicitly flushes property metadata.

Supported rule families include cat, chicken, cow, pig, frog, wolf and selected skeleton, zombie, zombified piglin, slime, silverfish and villager appearances. Villager type and profession-level layers use independent selections so ordinary profession layers survive. On this server the user has confirmed custom mob variants in live testing; the exact dragon/baby/villager/other visual cases still require separate validation. No claim is made that all OptiFine rule syntax or all native entity UVs are supported.

## 7. Native particles

**File:** `NativeParticleCompiler.java` plus macro discovery.

The supported dragon-breath sprites are assembled into a private texture strip and associated with the native trail, fire and lingering particle effects. The motion remains Bedrock-native; the global particle atlas is not blindly overwritten. Other custom particle systems are still generally represented by their discovered display carriers.

## 8. Biome colors, fog and ambience

**Files:** `CustomBiomes.java`, `BiomeAmbience.java`, `protocol/world/BiomeMatcher.java`, `GeyserBiomeBridge.java`.

The original 25 reusable appearance slots remain. The matcher reads modern namespaced and unqualified attributes such as `visual/sky_color`, `visual/fog_color`, `visual/water_fog_color`, including supported override arguments. Registry definitions and source attributes/effects are merged instead of dropping data that exists only in the source. Explicitly supplied vanilla biome overrides can be mapped to a slot.

The new ambience compiler resolves supported Java audio loop/mood/addition values to known Bedrock native ambient events or converted custom sounds and writes native client biome components and aliases. Shared appearance slots cannot each play different ambiences simultaneously; the compiler reports conflicting ambience. Bedrock's sound timing, particle and biome registry limitations remain. This is not full parity for all 246 scanned biome definitions.

## 9. Equipment: Elytra and horse armor

**Files:** `GeyserWornElytra.java`, `HorseArmorSlots.java`, `BedrockNetwork.java`, `SessionNetwork.java`, `TwilightPlugin.java`, compiler/config.

Per-wearer Elytra support already existed. The fork enables it by default for new configs, recognizes inherited native Elytra equipment, flushes wearer properties after selection, and avoids overriding native chest equipment where the property-controlled wing renderer is active. Existing explicit config values are retained. Other extensions that rewrite chest packets (for example SmcElytra) can interfere; isolate them during testing.

Horse armor mappings retain the underlying Java body equipment slot, with max stack size one. Geyser's mount inventory restricts accepted item identifiers. The packet adapter reads Twilight's mapping list, then extends only actual horse-armor acceptedItems in outgoing UpdateEquipPacket NBT. The b1318 structure nests `Name` and `Aux` inside `slotItem`; flat strings and direct compounds are also handled. Saddle acceptance and server-side validation are unchanged. This requires the existing Bedrock network layer and live mount tests; GUI acceptance does not prove correct worn armor textures.

## 10. Entity adapters and Phantom Item Frames

**Files:** `GeyserDisplayBridge.java`, `DetachedEntityBuilder.java`, `TwilightItemFrame.java`, `FrameHitbox.java`.

The server log and actual Geyser 2.12.1-b1318 (dad26db) binary showed `NoSuchMethodError` for `VanillaEntityType.Builder.build(boolean)`. The modern no-argument builder registers the definition, so calling it for a replacement would risk duplicate registration. The detached helper resolves the legacy overload when present or the compatible modern constructor fields; the existing ownership-checked registry adapter then swaps the definition. Unsupported shapes fail closed with diagnostics. The cloud, dropped item and invisible frame adapters use this path.

Invisible item frames are not native Bedrock item-frame blocks: the adapter removes the frame block and renders the selected item with the existing display actor in its fixed-context pose, preserving the actual Java frame. Metadata refresh rechecks the frame when the stack or rotation changes. The user reported that the item remains visible but a large blob shadow appears. This follow-up decouples the shadow-producing ordinary bounds (0.01 × 0.01) from independent custom hitbox NBT. `Hitboxes` contains min/max/pivot coordinates compatible with the actual Geyser binary. The original targeting dimensions are retained in the custom box. This is scoped to adapted frames, not a global shadow-material override. Ground, wall, ceiling, rotation, attack, interact and chunk-reload behavior need live tests.

## 11. Weapon conversion: original meshes and context separation

**Files:** `ItemCandidateCollector.java`, `JavaItemDefinitionResolver.java`, `BedrockPackCompiler.java`, `DisplayModels.java`, `TextureSet.java`, `GuiIconRenderer.java`, `NativeWeaponRig.java`.

Modern item definition trees and legacy overrides supply visual states. The compiler preserves supported use branches separately from server-side Geyser predicates. The mapping is still determined by actual item model/CMD and charge type, not a fictitious Bedrock predicate for animation time.

A root display-context select can use a 2D GUI/ground/fixed sprite and a genuine authored 3D hand model. The old fallback selected only one branch. The new context resolver selects the hand, GUI and fixed paths independently where the root shape is supported, preserving e.g. Fluffy Hammer's authored hand geometry and the separate Shulker Spear/Sandstorm Trident art. Complex per-view geometry inside nested predicate trees remains limited. The inventory image is generated separately from the held atlas. Resting display variants are emitted for dynamic weapons rather than lost when use-state geometry is generated.

Generated sprites receive bounded pixel extrusion with a greedy rectangle cover, approximately one Java pixel of depth. This is not a substitute for an authored 3D mesh when available. The first implementation skipped animated sprites: the Dec 5 archive showed the Prismatic Punch idle, arrow and rocket attachables each as one 16 × 16 × 0.01 plane. The fix uses the union of animation-frame alpha masks and retains the scheduled animated atlas. Dynamic bow/crossbow controllers now select geometry according to pulling progress and texture according to client time independently. Static charged selectors retain the normal texture-animation path. Very complex textures retain a bounded fallback; union masks can produce approximate edge faces when transparency changes between frames.

## 12. Native weapon behavior and attack animations

The original generic held pose is not an appropriate replacement for every native weapon animation.

**Trident.** Modern XYZ element rotations are converted with the same reflected coordinate convention used by the measured legacy axis-angle path; GUI rendering and bounds also honor XYZ rotations. A previous iteration generated two use states with interpolated poses. The Sandstorm Trident has identical authored mesh/texture in the held and throwing model and different display transforms. In the native-rig path the mesh is retained and bound to the native `pole` with pivot (0,24,0); the attachable delegates to the built-in trident wield controller, including raise, shake, third-person and Riptide animations. Native `minecraft:is_trident` classification is retained. Genuinely different meshes keep the two-state fallback. Exact held texture/orientation and animation behavior still require a live client.

**Spear.** The supplied SMC-Spear 0.1.0 extension was inspected as a behavioral reference. Its bytecode shows player entity properties and held/equipment/inventory packet rewriting to native item definitions, preserving item count and network IDs. No obfuscated code, license checks, private configuration or proprietary assets were copied. Twilight instead delegates sprite spears to Bedrock's native spear texture mesh and held/hit animation controllers, with the separate source in-hand sprite, `minecraft:is_spear` classification and inherited Java kinetic/piercing weapon data. It avoids replacing inventory item identities. Genuine authored 3D spear geometries still need dedicated native rig fitting.

**Attack animations.** For known vanilla melee/tool bases, native Bedrock tags are copied from the categories verified in Geyser's item_tags.26_30.json (sword/mace, axes, pickaxes, shovels, hoes, spear and trident). The original model-parent-driven handheld flag is preserved for ordinary tools; sprite spears use the native handheld rig. An intermediate blanket tool flag was rejected by the existing authored-pose regression test. The existing Geyser pipeline translates actual Java attack/kinetic/piercing components; the patch does not alter combat values. Bedrock hardcodes several animation types; Geyser translates attack animation duration, not arbitrary Java swing motion. This improves classification but is not a guarantee of exact attack animation for all custom items.

**Bows/crossbows.** Dynamic geometry uses first-person draw transformations and native use progress, with independently retained loaded arrow/rocket mappings. The exact b1318 CustomItemRegistryPopulator assigns bow max draw duration and arrow ammunition, versus charge-on-draw for crossbows. These are different gameplay contracts. A touch HUD crosshair is not supplied by an attachable; no verified native bow tag exists in the provided item-tag table. Do not force charge-on-draw on bows or silently replace the entire HUD to draw a permanent crosshair. Matching crossbow-style touch aiming for custom bows remains open; an identity bridge would require careful inventory/transaction, pack and client validation.

## 13. Thrown tridents

**Files:** `TridentProjectiles.java`, `integration/mob/TridentProjectileBridge.java`.

A bounded catalog (`twilight/trident-projectiles.json`) binds Java item-model or legacy CMD selectors to custom projectile model ordinals. The compiler reads the pinned official thrown-trident client definition, retains vanilla ordinal zero and loyalty texture references, and writes a property-indexed geometry/texture renderer. The mesh no longer has a player-hand binding. The actual local Paper Trident's carried item stack determines the selector, not the shooter's current item. Runtime resolution runs on Paper's thread, checks the entity UUID/ID on the Geyser event loop and updates the integer property. Unsupported reference shapes retain the native projectile rather than overwrite an unknown renderer. No server damage, collision, pickup or Loyalty rules are changed.

The source pack supplies no dedicated custom flying mesh, so the authored resting mesh is reused. Orientation, native special-renderer behavior, glint and Loyalty rope visuals are still unverified. This local Paper bridge does not implement Folia or proxy-only lookup.

## 14. Configuration, build and deployment

New configuration defaults:

```yaml
geyser:
  datapack-head-limit: 64
  entity-textures: true
  entity-texture-variants: true
  elytra-per-player: true
```

The last key already existed (default false); the fork changed the new-install default only. Migration tests verify missing settings are added and existing settings/comments are retained. `bedrock-network.enabled` already existed and is used by the horse packet workaround. Native rig and frame shadow changes do not add another setting. Use `/twilight convert` according to the existing command documentation, verify the resulting build report, and fully restart the server/Geyser when registration or entity properties change. Back up the last successful JAR and generated pack. Do not delete config or world data.

CI was extended to run on pushes to the PR branch. The existing build, tests, checksums and artifact upload remain. Automated JSON/geometry, selection, config, registry and protocol tests are not equivalent to Android live rendering.

## 15. Observed archive comparison (not a live benchmark of the newest code)

The provided archive dated 2026-12-05 06:51:10 UTC contains a build report and generated Bedrock pack. The report scanned the same eight sources as earlier. It records 309 candidates, 308 converted, 229 volumetric models, 70 custom block states, 312 display variants, 237 registered heads, 1,089 discovered datapack heads, 18 mob variant rules, 20 variant skins, 3 particle overrides, 51 sound definitions and 108 sound files. There are 19 unmapped custom item definitions, zero unmapped detected custom-model references, and zero reported isolated conversion problems. Earlier exported baselines showed 277/280 converted, 103 models, 31 block states and 1,242 heads. These are compiler counts, not visual parity. The screenshot shows frame shadows and the user confirms mob variants and blocks work. The new patch must be tested in an export produced after its commit.

Known outstanding work: complete dynamic macro discovery, the 19 definitions, arbitrary Animated Java rigs, full biome appearance/ambience capacity, unsupported native entity UVs, exact weighted model randomness, giant glyph atlas memory use, native weapon crosshair/attack edge cases and client-side projectile visuals. The original license/credit and stable branch are not changed by this development history.

## 16. Commit history (baseline to native-rig follow-up)

| Commit | Technical milestone |
| --- | --- |
| a4b85dfe | Literal datapack model and skull discovery |
| 2dce50a1 | Multipart chorus states and bounded skull displays |
| 2bdd1c43 | Macro-placed blocks, flower fitting and skull budget |
| ea23efb8 | Native mob texture/TGA conversion |
| 021e5c2b | Registry/biome conditional mob textures |
| 5e43cc3d | Macro effects, dragon breath and villager layers |
| af9da1ca | Use-state geometry and sprite extrusion |
| aec52fe2 | I/O compilation fix, mob refresh and biome color support |
| 9b2fb7d5 | Native ambience, mount UI, frame metadata refresh |
| 89b50b74 | Detached Geyser entity definition compatibility |
| 01055ad8 | Nested mount NBT and restored resting weapon displays |
| f5434222 | Authored context geometry and aiming poses |
| 4c76c029 | XYZ element rotation, charge poses and trident projectile selection |
| f16cbcbf | Modern rotation coordinate regression |
| 1b5c93f8 | Two actual trident-state test expectation |
| 6cb6e410 | Native trident/spear rigs, animated extrusion and frame hitboxes |
| Documentation follow-up | Verified native tags, animated crossbow regression and this technical history |

Regression tests cover datapack and macro collectors, multipart blocks, texture/TGA and mob variant selection, biome matcher/ambience, configuration migration, held context and weapon geometry, detached entity builder, horse armor NBT, projectile selectors, native rig contracts, frame hitbox metadata and animated crossbow geometry/texture independence. See the changed test files in PR #1 and the branch's Actions runs for the actual build outcome.

## 17. Live acceptance checklist

- Compare ordinary vanilla and custom trident holding, charge, release, embedded projectile, Loyalty and Riptide in first/third person.
- Test spear idle, charging, sprinting, jab/attack, cooldown and observer animation; compare native spear, custom sprite spear and any true 3D spear.
- Test Prismatic Punch idle/pulling/loaded arrow/firework, texture animation and thickness; check Slayer Crossbow and all custom bows separately.
- Compare crosshair behavior under the same Bedrock touch-control mode, vanilla vs custom bow and crossbow; never infer HUD behavior solely from attachable geometry.
- Test invisible frames on ground/wall/ceiling with item insert/rotate/remove and relog; verify interaction box remains and ordinary frames are unchanged.
- Recheck previously working mob variants, chorus states, custom block carriers and Empress assets. Check worn Elytra, horse armor, ambient fog/colors and startup logs.
- Record exact Geyser, Bedrock client, Paper and Twilight build versions plus source/output reports. Do not mark a feature live verified merely because CI passes.

References: original repository README and WIKI; Mojang bedrock-samples pinned revision 15701fa9c13923f12662984c32c124327e40e3d3; Geyser custom item mapping documentation (https://geysermc.org/wiki/geyser/custom-items/); Bedrock Wiki shadow notes (https://wiki.bedrock.dev/visuals/remove-shadows); supplied local Geyser b1318 JAR, SMC-Spear extension JAR, Stellarity 6.0.1 assets and December 5 export. No external extension implementation is included in the fork.

## 18. Animated equipment and pack optimization

Animated generated items now follow the same bounded union-mask extrusion as static items when eligible for custom held geometry. Existing authored meshes remain preferred. Worn equipment uses a bounded composite animation plan: source layers, including dye and alpha, are sampled on separate canvases and recomposited before export. Frames use content-addressed PNGs, the same texture-state budget and existing animated-textures mode. Inventory icons retain their first frame. Per-wearer Elytra selection retains ordinal zero and vanilla wing animation; animated variants receive conditional render controllers without changing the equipment property catalog. The generated report records animated equipment controllers and wearable rigs.

Arbitrary Java armor geometry cannot be inferred from standard equipment layers. An explicit provider-neutral source extension accepts `assets/<namespace>/twilight/equipment/<asset-path>/<slot>.json` (head/chest/legs/feet), discovered from the indexed source pack matching the equipment asset. Format 1 contains a `geometry` object with one Bedrock geometry, matching the equipment texture UVs, named player bones (or literal player-bone bindings), optional `animations` object with named Bedrock bone animations, and optional `emissive: true` for opt-in fullbright. Native worn fallback remains on invalid input; ordinary Java equipment assets remain unchanged. This is a native rig import path, not automatic ItemsAdder/Nexo/Oraxen arbitrary Java or BBModel wearable conversion; those providers can supply the source extension. Optional named native animation controllers are supported through the source extension, with validated aliases and state transitions; arbitrary Java shader effects and automatic Java controller translation remain unsupported. Reference: Microsoft Bedrock attachables documentation (https://learn.microsoft.com/en-us/minecraft/creator/documents/attachables).

Private generated PNGs with byte-identical contents are shared when their exact client references can be safely rewritten. Font paths, vanilla textures and nonstandard textual references are retained. Report `pack_texture_optimization` records removed duplicate files, raw PNG bytes saved and estimated RGBA bytes before/after (not measured client memory), including large texture paths. No automatic resolution reduction: the existing `ui.max-glyph-cell: 256` option reduces 8192-pixel glyph pages to at most 4096 pixels at the cost of possible glyph positioning or omitted oversized glyphs. Existing 512 setting is not silently changed. New rig/animation/optimizer output requires live Bedrock validation.

## 19. Native offhand cosmetics

All emitted custom-item mappings explicitly enable Geyser v2 `bedrock_options.allow_offhand`, verified against the supplied b1318 SingleDefinitionReader and item registry populator. Oraxen wings, backpacks and capes in the supplied examples are normal Java items with authored third-person left-hand offsets and all-zero first-person left-hand scale. The existing measured Java-to-Bedrock left-hand pose transformation and native slot binding are reused (no name-based wing offsets or chest-slot replacement). A zero-scale or explicitly empty offhand branch now suppresses the render controller for that view. Root modern display-context selects can emit different left-hand models, with independent geometry, animations and timed texture arrays; main-hand and head rendering retain their original controllers. Cosmetic geometry gets conservative expanded visible bounds to reduce clipping. This requires no server entity or per-tick position synchronization and uses the original equip/unequip packets. The report records detected first-person-hidden, third-person-visible offhand cosmetics. Actual player-relative placement and arm movement must be tested on Bedrock. The separate native spear/trident rigs retain their existing use-state behavior. No cosmetics-plugin-specific virtual packet integration is introduced. The animated-flat regression now resolves the icon from the emitted atlas reference instead of assuming a duplicate PNG is still present after optimization.

## 20. Material-independent provider armour, native weapon states, and mobile quality

The provider wearable fallback matches an exact authored inventory icon with companion layer_1/layer_2 files in the same namespace/path, recognizing the supplied Oraxen-style armour layouts (including _icon suffix). It selects the actual equipment slot or the current armour base suffix, not a fixed dye colour or material, and shares the body texture across selectors. Explicit non-vanilla equipment assets take precedence. This handles legacy shader/trim-style full-layer assets when the original layer pair survives indexing; it is not arbitrary vanilla/custom trim palette composition. Oraxen/Nexo items directories are now indexed and explicit hat mechanics can add a head-slot mapping for matching models. The Java server retains its authoritative item behaviour and permissions. Regenerate the provider pack and rebuild Twilight after any material change.

Modern shield using_item and legacy blocking overrides now select two authored geometry states. The existing fishing rod cast predicate remains unchanged; line rendering and native cast appearance require separate live validation. Native spear bases can use the vanilla spear animation parent with a single-part authored 3D mesh instead of a generated sprite, preserving its cube geometry and UVs; the native local rotation is used as an initial fitting convention, not a measured grip for every pack. Items configured as swords keep sword behavior.

The optional `generation.max-animated-texture-frame` (0 = original; 64–2048 otherwise) scales animated atlas regions proportionately, with nearest-neighbor sampling, before geometry UVs are calculated. Static standalone sprites and font pages are untouched; 3D GUI renders use the converted atlas. This can reduce high-resolution wing texture memory and allow more frames within the existing animation budget. Configuration is read with a default and included in the rebuild fingerprint. Existing values are preserved. For ordinary item attachables, explicit _e or _emissive companions become a separate transparent render pass aligned with the base atlas and preserving its view condition. Animated masks use the bounded texture scheduler and content-addressed PNGs. This is experimental client rendering: depth, glint, exact phase alignment and full shader equivalence need validation; worn armour and dynamic weapon mask integration remain incomplete.

Regression fixtures use newly generated simple geometry and textures patterned after the observed pack structures, not the commercial pack files. Material changes across leather/diamond/netherite and component-equipped paper, sword-to-spear classification, shield states, animated frame caps and emissive render generation are covered. Actual commercial packs and live Bedrock performance have not been validated by CI.

## 21. Provider metadata and changed materials

The existing exact companion-layer fallback is extended to read actual Oraxen/Nexo Pack model/texture/CMD selectors and Components.equippable.slot, including modern paper hats and item model atlas aliases. Explicit nonvanilla equipment definitions retain precedence; conflicting declared slots and ambiguous layer matches are not guessed. A material change requires the provider to regenerate its model mapping and Twilight to rebuild, rather than keeping a stale selector. When the same sword mesh is configured as a native trident, the single authored mesh now uses the native pole controller even without an explicit throwing model. Native spear sprite and same-mesh trident texture animation no longer freeze solely because a native controller is selected. Dynamic weapon emissive overlays share the selected geometry array, and provider armor companion masks have an optional aligned emissive pass. Identical static atlas regions reuse UV regions only when animation and companion masks cannot differ. This does not recreate arbitrary trim palettes or shader armor without source layers, nor guarantee native grip alignment. No commercial source assets were committed.

## 22. First-start native catalog lifecycle

A missing deployed `Geyser-Spigot/packs/twilight.zip` is normal before Oraxen completes generation. The projectile catalog reader returns an empty map for an absent file/catalog but still reports unreadable or malformed archives. Automatic conversion cannot skip unchanged inputs when its local deployed pack is missing. After successful deployment, the actual mob and projectile catalog maps are compared with the ones captured at startup; changes request a full restart even when item registrations did not change. No late property registration or forced hot reload is attempted. The existing restart policy remains authoritative. Tests exercise absent, valid and corrupt projectile catalogs.

## 23. Live weapon and placed furniture follow-up

The actual Oraxen pack contains separate `oraxen:furniture/...` item definitions for placed furniture. Those IDs are precompiled into the model-keyed display section before ordinary items, and animated furniture receives priority within the existing 48-sheet budget. Both invisible frames and item displays already resolve model-keyed variants independently of Geyser's inventory item mapping. Shield use state now uses the native `query.blocking` query and handheld mapping. The pinned native player animation controller is extended with actual generated bow/crossbow/shield identifiers, custom trident arm-raising and a first-person left-arm pose only for custom attachables whose source first-person offhand pose is visible. These are experimental client fixes: native player controllers can conflict with external packs and visual parity, especially shield rendering, still requires live tests.

### Custom thrown-trident actors

Format 2 projectile catalogs use a bounded registered client entity per selector instead of overriding Bedrock's hardcoded thrown-trident renderer. After the actual carried stack is read on Paper's main thread, the Geyser session event loop replaces only the Bedrock representation of a matching projectile using the same runtime ID and cached Java entity. Unmatched projectiles remain native. Older format 1 catalogs retain the property path for compatibility. Format changes request a full restart. Exact pitch/mesh alignment, native Loyalty rope and enchantment visuals remain live-test limitations; no server-side projectile physics are replaced.

## 24. Native spear grip and fishing affordances

Authored spear cube meshes retain the ordinary mapped Java display pose on their original bone(s), rather than receiving the vanilla texture-mesh's fixed idle offset and rotation. A bound parent named `spear` receives the native charge/attack deltas and kinetic-hit controller. The native player controller recognizes mapped spear IDs in addition to its existing equipped-spear condition. Texture-mesh spears retain their existing native path. Fishing rods get explicit handheld registration and an experimental packet-local `minecraft:interact_button` component on their generated item definitions (with cast/reel labels from the selector), using the existing enabled Bedrock network layer. This does not create snowball projectile components or change Java rod mechanics. Native fishing line drawing is client-hardcoded to the vanilla rod; a custom item identifier cannot be guaranteed to render it. The button and its interaction require live validation; no claim is made that component injection restores the native line. Reference: https://wiki.bedrock.dev/entities/non-mob-runtime-identifiers and https://learn.microsoft.com/en-us/minecraft/creator/reference/content/itemreference/examples/itemcomponents/minecraft_interact_button.
