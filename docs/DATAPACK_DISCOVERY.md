# Datapack discovery milestone (experimental)

This fork targets official Geyser. The upstream custom biome API PR 6829 is not merged; the existing 25 appearance slots remain unchanged.

This milestone discovers literal modern item model components in loot tables, recipes, item modifiers referenced by loot modifiers, and a bounded subset of literal command item stacks. It discovers texture profiles in datapack text and precompiles skull display variants when player heads are enabled. Existing runtime discovery remains in place. Reports expose datapack_items, datapack_display_models and datapack_heads.

No datapack commands are executed. The existing strict conversion and deployment policy is retained. Use twilight convert, inspect build-report.json, and restart after registration changes. Enable geyser.elytra-per-player for experimental per-wearer wings. Existing settings are not overwritten.

Limitations: dynamic macros, arbitrary SNBT, component patches through storage, native Animated Java rigs, full-fidelity multipart UV locking/weighted variations and oversized chorus flower geometry, mob texture selection, biome ambience, and actual visual parity still require further work. Static discovery does not prove that each discovered item can be rendered. Spinning heads require runtime display translation and live verification. Existing upstream license and attribution remain unchanged.

Do not deploy an untested build over a working server. Run the build workflow and test with official Geyser on a staging server.

Experimental multipart block compilation now expands supported carrier states, including the 64 chorus plant connection states and six chorus flower ages. Stable highest-weight choices approximate Java's random model variants; UV locking and geometry size remain Bedrock limitations. The existing vanilla-override setting is respected. Skull display precompilation is limited to 256 literal item-display profiles; other discovered skulls are registered through the existing custom-skull path.

## Block polish milestone

The collector binds literal display carriers to structured block-model data for matching namespace-local `$(model)` summon macros. For example, a datapack can use an inventory glow item frame but render a stone item display after placement. The actual backing block is not globally replaced. Explicit chorus states can use modified vanilla texture files without enabling unrelated vanilla overrides. Oversized chorus flowers are uniformly scaled to preserve petals within Bedrock's hard geometry bounds; exact size and per-position random model variants remain approximate. Texture lookup retries original sprites and generated palettes before treating atlas aliases as missing. Identical sound definition layers are skipped and AppleDouble metadata is ignored.

Skull discovery still scans all sources, but the default registers at most 64 additional static loot skulls beyond existing active/configured and literal summoned entity heads. `geyser.datapack-head-limit: 0` disables extra loot registration; 4096 restores eager registration within Geyser's limit. Existing configurations receive the default without a reset. The new report lists unmatched custom item definitions (some may be unused or only visual assets), macro block mappings and entity head counts. These are not a visual parity guarantee.

## Native entity texture conversion

Direct vanilla replacements now convert native Bedrock dragon and dragon fireball, Enderman/phantom eye masks and undyed shulker textures without changing the server's entities. Native alpha channels are preserved using a bounded TGA codec. Bedrock reference files are fetched on demand from a pinned revision of Mojang's official bedrock-samples repository (subject to Minecraft's EULA), cached under cache/bedrock-reference, and never bundled in this source repository. Existing Java vanilla asset download settings govern reference downloads; a Java body fallback is reported when used. Unverified entity UV layouts remain reported, not silently replaced. geyser.entity-textures defaults to true and can be disabled independently. Native variants are a separate feature.

### Conditional mob skin support (experimental, local Paper + official Geyser)

The compiler discovers actual registry variant assets from data namespaces for cat, chicken, cow, pig, frog and wolf (baby/tame/angry layers where defined). It also supports a subset of OptiFine random-entity properties for skeleton, zombie, zombified piglin, slime and silverfish: ordered biome predicates, tag predicates and deterministic weighted choices. Unknown conditions and unsupported layered villager rules are reported rather than applied globally. The pack includes modified native Bedrock client render definitions derived from the cached official reference revision, and twilight/mob_skins.json. The runtime registers twilight:mob_skin using Geyser's public entity-property API and updates only tracked relevant entities after the original translator, using their Paper variant key and biome. Zero retains native rendering. Requires a full restart after building, local Paper (not Folia or remote Geyser proxy), and Bedrock reference downloads or a populated cache. Native baby geometry, UV differences, skin precedence, and actual Bedrock rendering require live validation. No Geyser fork is required. No modified vanilla reference JSON is committed to this repo.

### Additional visual coverage

Literal model arguments forwarded through datapack function macros are traced to item-display carriers across namespaces (including particle libraries such as Kohara); unresolved dynamic values remain diagnostics. The report distinguishes unmapped resource definitions from literal datapack references. Villager plains-type and diamond-level random-entity rules use independent native properties, keeping ordinary profession layers and vanilla fallback. Java dragon-breath sprites are assembled into a private strip and applied to native fire/trail/lingering effects, keeping their motion rather than overwriting the global particle atlas. The full Bedrock client still needs to validate these appearances, including villager UVs, animated villager skins, and particles. Palette lookup tries remaining matching atlas definitions when one is incomplete.

### Live-test follow-up

The held-sprite extrusion path handles checked I/O errors and covers custom handheld tools and fishing rods as well as weapons. Native weapon state geometry remains preferred when the source matches it. Existing inventory art is retained. Per-wearer elytra is now the default for new configurations; an explicit existing false is preserved, so enable it and rebuild/restart to test. Mob skins periodically refresh a bounded slice of tracked entities and flush property metadata; this is experimental. Biome colors accept both namespaced and shorthand modern attributes, including override arguments, and explicitly supplied vanilla biome overrides can receive a slot. Horse armor custom items are non-stackable; Geyser issue #6535 still affects the accepted-items list of the horse GUI. Live testing is needed; these changes do not claim to fix that upstream GUI restriction, unsupported item-frame registry adapters, or full ambient sound parity.

### Geyser 2.12.1 build 1318

The live server jar (dad26db) removed `VanillaEntityType.Builder.build(boolean)`. Replacement translators now use a detached constructor on this API generation, retaining the legacy overload on older Geyser builds. The registering `build()` overload is never called for replacement translators. The existing ownership-checked registry swap remains responsible for installation. Startup logs identify each successful adapter. Live item-frame rendering, dropped items, and point-cloud behavior still require testing.

### Held-context rendering

Root display-context selects now resolve the first-person hand model independently of the inventory and fixed display model. This preserves authored volumetric weapons such as the Fluffy Hammer instead of extruding their inventory icons. Dynamic bow/crossbow states now include their first-person draw pose; tridents retain the authored use-state transform and GUI artwork. The thrown projectile entity, different geometry for individual hand/view contexts, and Bedrock HUD aiming behavior still require separate validation or implementation.

### Trident pipeline

Tridents preserve GUI/fixed art, authored held/throwing models, modern XYZ element rotation, and a two-state client attachable with use-progress pose blending for identical meshes. The optional projectile catalog is generated from the actual trident selectors and resting geometry, uses the pinned native thrown-trident client definition, and selects per projectile from its real Paper item stack (not the shooter's currently held item). No server combat, Loyalty, pickup, Riptide or datapack behavior is replaced. The native thrown-trident special renderer, rope/glint, perspective alignment and touch HUD must still be validated in a live Bedrock client; Folia and proxy-only projectile selection are not implemented.

### Native weapon rig and Phantom Item Frame follow-up

The December 5 live archive contained 0.01-unit planes for every Prismatic Punch charge selector because animated textures bypassed extrusion. Weapon extrusion now takes the union of referenced frame alpha masks, and dynamic bow/crossbow controllers independently select geometry and texture time states. Static charged mappings keep their animation controller. Native tridents with one shared authored mesh use the Bedrock pole rig and the native wield controller (instead of interpolated generic item poses); distinct meshes retain the previous conversion. Sprite spears use the native texture-mesh grip and held/hit controllers, and verified vanilla category tags are copied for relevant custom weapons/tools. The local Geyser b1318 JAR already generates distinct bow/crossbow shooter behavior; a crosshair is a client HUD feature, not a geometry property. No crossbow charging behavior is forced on bows, and the crosshair remains unverified/unresolved. Frame rendering uses a tiny ordinary bounding box plus independent Hitboxes NBT metadata to reduce the shadow without removing the interaction target. These are live-test candidates, not proof of visual parity. See [technical implementation history](TECHNICAL_IMPLEMENTATION_HISTORY.md).

### Offhand cosmetics

Native custom-item offhand registration and authored perspective-dependent rendering now support ordinary Oraxen-style wings, capes and backpacks without extra entities. See [technical implementation history](TECHNICAL_IMPLEMENTATION_HISTORY.md#19-native-offhand-cosmetics). Live client validation is still required.
