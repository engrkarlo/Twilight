# What's new in this branch

This guide explains what PR #1 adds to Twilight 1.0.2, how it works and what still needs testing. The original compiler, Geyser mappings, fonts, UI, displays, provider integrations, pack delivery and proxy features already existed before this PR.

## Datapack discovery

Twilight now reads supported loot tables, recipes, item modifiers, literal command stacks and texture profiles. It also follows supported function macro arguments to find item-display models used by placed blocks and effects. For example, a custom block can use a glow item frame in the inventory but a stone item display when placed.

The new collectors add these discoveries to the existing provider and runtime item lists. Changes to relevant datapack files trigger a rebuild. Commands are never executed. Unresolved dynamic macros and unmapped definitions are reported separately.

Main files: `DatapackItemCollector`, `MacroDisplayDiscovery`, `SourceFingerprint`.

## Blocks, skulls and sounds

- Multipart block models now include all 64 chorus plant connection states and six chorus flower ages. Oversized flowers are scaled to fit Bedrock's geometry limits. Stable weighted choices approximate Java's random alternatives.
- Literal macro carriers support placed custom blocks such as Ashen Froglight and Ender Dirt without replacing the underlying vanilla block everywhere. Texture and palette lookup retries available source sprites before reporting a missing texture.
- All discovered skull profiles can be scanned, but extra static loot registrations are capped by default at 64. Active/configured heads and literal entity heads have priority; up to 256 literal skull display profiles are precompiled separately.
- Identical sound definitions and AppleDouble metadata no longer add unnecessary work.

Main files: `CustomBlockCompiler`, `MultipartBlockModels`, `PalettedSprites`, `HeadSources`, `SoundCompiler`.

## Mob textures, particles and biomes

Supported direct replacements include the Ender Dragon, dragon fireball, Enderman and Phantom eye masks, and undyed shulkers. A bounded TGA converter keeps alpha and emissive channels. Twilight reads the needed official Bedrock reference files from a pinned Mojang revision, caches them locally and reports unsupported layouts instead of guessing.

Conditional mob skins use registry variants, biome or tag rules and stable weighted choices. Supported families include cats, chickens, cows, pigs, frogs and wolves, plus selected OptiFine-style rules for skeletons, zombies, zombified piglins, slimes, silverfish and villagers. Villager type and profession-level layers are handled independently. A local Paper bridge updates relevant entities through official Geyser properties; zero keeps the vanilla skin.

Dragon-breath sprites use a private texture strip on native particle effects. Modern biome color attributes and supported loop/mood/addition sounds are converted using the existing 25 biome appearance slots. Conflicting ambience in shared slots is reported.

Main files: `MobTextureCompiler`, `MobVariantCompiler`, `MobSkinBridge`, `MobTga`, `NativeParticleCompiler`, `CustomBiomes`, `BiomeAmbience`.

## Weapons and handheld items

The compiler now resolves supported inventory, hand and fixed-display models separately. A flat inventory icon does not replace an authored 3D weapon. Flat held sprites can be extruded with a pixel-thick mesh, including animated textures; authored geometry remains preferred. Bow/crossbow pulling geometry and texture animation run independently, while charged arrow/rocket selectors remain distinct. Shields select the authored blocking model. Custom crossbows are kept out of the native identity-dependent state machine that caused charging problems.

### Spears

Texture-based spears such as Stellarity's Shulker Spear use Bedrock's built-in spear mesh and held/hit controllers. Fully authored 3D spears now use those same native state controllers, but retain the source model and calibrated grip. Their static native texture-mesh offsets are removed only for authored custom spears. A child shaft bone receives native roll motion without moving the grip.

The spear component bridge fills missing sustained-use and kinetic conditions in Twilight's Geyser item definitions, allowing long presses and cooldowns to use the native spear behavior. It keeps custom item identities and does not swap inventory packets to vanilla spears. It uses a standard Java Map across Geyser's relocated registry boundary. SMC-Spear was inspected as a reference for behavior; its implementation and assets are not included.

Earlier custom timers and guessed action poses were replaced by native state progression. The final 3D spear fix was confirmed working by the server owner after Build #46.

### Tridents

Compatible meshes use the native held/raise/Riptide controller; models with distinct use-state meshes keep the state-based fallback. Thrown custom tridents use a dedicated actor only when their actual carried Java stack matches the generated catalog. The server sends flight yaw and elevation, the client compensates for actor rotation, and the model tip is anchored near the projectile origin. The last direction is retained when embedded. Ordinary tridents keep their vanilla actor and gameplay remains server-authoritative.

The final direction correction was confirmed working in live testing. Unusual geometry, Loyalty rope and projectile glint still need separate checks.

### Fishing rods

Custom rods retain their cast mapping and get explicit Cast/Reel touch buttons using the existing network layer. Native line drawing for custom item identifiers and the custom bow touch crosshair are not fully resolved.

Main files: `BedrockPackCompiler`, `NativeWeaponRig`, `PlayerWeaponAnimations`, `SpearComponentsBridge`, `TridentProjectiles`, `TridentProjectileBridge`, `FishingRodButtons`.

## Equipment and offhand cosmetics

Provider armor matching uses the actual model, icon, metadata and companion layer textures instead of requiring a specific base material. Explicit custom equipment assets take priority. Modern equippable hats and inherited Elytra equipment are recognized. Per-wearer wings are enabled by default for new configs, with existing values preserved. Horse armor is non-stackable, and the network adapter adds matching custom identifiers to the horse armor slot's accepted items without changing saddle rules or server validation.

Animated equipment layers are composited with their dye and alpha. Explicit Bedrock wearable rigs can be imported from `assets/<namespace>/twilight/equipment/<asset-path>/<slot>.json` (format 1, geometry with matching UVs, optional animations/controllers and emissive flag). Arbitrary Java armor geometry, shader effects and BBModel files are not automatically converted.

Ordinary custom items now allow offhand use. Source first/third-person left-hand display transforms and explicitly empty or zero-scale views are respected, so a backpack can appear on the player's back without blocking first-person vision. The first-person arm mesh is hidden for visible custom offhand items without changing the attachment itself.

Main files: `ProviderWearables`, `WearableRig`, `EquipmentAnimation`, `GeyserWornElytra`, `HorseArmorSlots`, `PlayerWeaponAnimations`.

## Furniture and invisible frames

Placed furniture definitions are precompiled into the model-keyed display catalog, with animated furniture prioritized within the existing sheet budget. Invisible item frames use the display renderer and refresh their model when the stack or rotation changes. Small ordinary bounds reduce the unwanted shadow; independent hitbox metadata preserves the interaction target.

Geyser build 1318 changed its entity builder API. Twilight now creates detached replacement entity definitions using the supported constructor or legacy overload, avoiding duplicate registration. Unsupported adapters report a warning rather than replacing an unknown definition.

Main files: `DisplayEntityResources`, `DisplayModels`, `GeyserDisplayBridge`, `DetachedEntityBuilder`, `TwilightItemFrame`, `FrameHitbox`.

## Texture size and performance

Byte-identical private PNGs can share one file when their references are safely rewritten. Identical static atlas regions can share space when animation and emissive masks cannot differ. Animated frames use the existing bounded scheduler. The optional `generation.max-animated-texture-frame` cap reduces large animated model textures before UVs are calculated. Ordinary items, dynamic weapons and supported armor companion masks can use an aligned emissive render pass.

The report lists duplicate files removed, PNG bytes saved and estimated decoded RGBA bytes. These are estimates, not measured Bedrock client memory. No automatic resolution reduction is enabled by default. The existing `ui.max-glyph-cell` setting is separate.

Main files: `PackTextureOptimizer`, `TextureSet`, `EquipmentAnimation`, `EmissiveLayers`.

## Deployment and testing

The startup process now tolerates an absent first-start pack and rebuilds when the deployed pack is missing. Mob and projectile catalogs are compared with the registered startup catalogs; changes require a full Geyser restart rather than late registration. Existing strict validation and deployment rules still apply.

Use the [setup guide](DATAPACK_DISCOVERY.md) for settings and instructions. The PR's build workflow runs on pushes, executes the test suite, creates checksums and uploads artifacts.

Build #46 completed successfully. The server owner confirmed the custom trident direction and spear animation fixes, and earlier reported working custom blocks and mob variants. Other weapon cases, mounted equipment, frame interaction, animated armor, emissive rendering and specific client/proxy configurations require individual verification. Automated tests check generated models, mappings, poses, state selection, packet compatibility and config migration; they cannot replace live rendering tests.

Known limits include dynamic macros and arbitrary Animated Java rigs, exact multipart UV/random variation, unsupported mob UV layouts, the 25 biome appearance slots, native fishing line and touch HUD restrictions, and local-Paper-only mob variant/projectile lookup. See the [changelog](../CHANGELOG.md#unreleased--datapack-discovery-pr-1) for all development commits, including superseded fixes.

The original [Twilight license](../LICENSE) and [attribution](../NOTICE) remain in force. No commercial source pack or vanilla reference pack is included in the repository.
