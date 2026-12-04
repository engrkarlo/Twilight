# Datapack discovery milestone (experimental)

This fork targets official Geyser. The upstream custom biome API PR 6829 is not merged; the existing 25 appearance slots remain unchanged.

This milestone discovers literal modern item model components in loot tables, recipes, item modifiers referenced by loot modifiers, and a bounded subset of literal command item stacks. It discovers texture profiles in datapack text and precompiles skull display variants when player heads are enabled. Existing runtime discovery remains in place. Reports expose datapack_items, datapack_display_models and datapack_heads.

No datapack commands are executed. The existing strict conversion and deployment policy is retained. Use twilight convert, inspect build-report.json, and restart after registration changes. Enable geyser.elytra-per-player for experimental per-wearer wings. Existing settings are not overwritten.

Limitations: dynamic macros, arbitrary SNBT, component patches through storage, native Animated Java rigs, multipart/chorus block states, mob texture selection, biome ambience, and actual visual parity still require further work. Static discovery does not prove that each discovered item can be rendered. Spinning heads require runtime display translation and live verification. Existing upstream license and attribution remain unchanged.

Do not deploy an untested build over a working server. Run the build workflow and test with official Geyser on a staging server.
