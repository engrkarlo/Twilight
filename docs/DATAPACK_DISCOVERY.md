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
