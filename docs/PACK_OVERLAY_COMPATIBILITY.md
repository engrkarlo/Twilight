# Pack overlay compatibility

Twilight selects overlays from the actual Java server version. Minecraft 1.21.11 uses resource 75.0 / data 94.1; Minecraft 26.3 uses resource 97.1 / data 121.0. Matching overlays apply in declaration order.

Supports legacy integer/range/object and modern integer, one-element and two-element arrays. Dotted numeric or string endpoints are tolerated as exact major/minor pairs (a Twilight extension, not Mojang's documented syntax). A bare integer maximum includes all minor versions.

A malformed overlay source is rejected before any assets are indexed. The build report and operation log identify its provider, path, metadata entry, field and value. Strict publication protects an existing deployment. The existing first-pack fallback can publish valid remaining sources; if no usable entries remain the build fails. Archive limits, symlink and path checks, file read failures and unavailable vanilla version metadata remain hard failures.

Automatic strict builds suppress identical rejected metadata fingerprints. Manual /twilight convert retries, as do input changes. Existing successful-input skipping and coalescing remain.

References:
- https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-9
- https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-11
- https://www.minecraft.net/en-us/article/minecraft-java-edition-26-3
- https://feedback.minecraft.net/hc/en-us/articles/18619031671821-Minecraft-Java-Edition-Snapshot-23w31a

Regression baseline: Actions build #86 (dc343da). The overlay parser and index were unchanged in later dialog commits; the repair preserves unrelated dialog work.
