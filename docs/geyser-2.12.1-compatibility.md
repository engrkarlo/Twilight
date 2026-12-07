# Geyser 2.12.1 compatibility update

Target: published core 2.12.1-20261207.030839-49 (December 7 UTC), upstream Geyser master 2ae827dbd7c82127e66549b7d29ab83b977327c6. Maven snapshot suffix 49 is not the download build number. API uses 2.12.1-SNAPSHOT. Backend and proxy compile against the same core. Test protocol dependencies follow upstream's catalog: MCProtocolLib 26.3-4, Cloudburst Beta15-20261026.210753-2, Netty 4.2.20.Final, Adventure 5.2.0. No dependency is bundled in plugin JARs.

## Relevant upstream behavior
- #6963: main-hand switch clears stale USING_ITEM, new FINISHED_CHARGING_ITEM event, charged-projectile checking is hand-aware, stale crossbow transactions rejected. Old session lastChargedProjectilesTime grace period removed. Twilight's visual custom crossbow conditions are separate from the native FSM; do not restore the old cooldown or suppress upstream release/events.
- #6955: restore correct blocks after late client mining prediction; especially relevant to custom item mining. No new Twilight block prediction override.
- #6694: lava fishing and projectile position adjustments. Keep custom fishing rod UI handling separate.
- #6768 / #6944: text displays now use primitive text with scale/rotation/billboard and translation/color improvements; Twilight's text packet rewriting and rider-name handling need live verification. Do not replace vanilla text display renderer with item-display actors.
- #6925: upstream scoreboard team visibility fix. Test Twilight rider name suppression and custom nametags.
- #6959: NetherNet batching/DSCP/stats; test Twilight network hooks rather than assuming performance gains.
- Bedrock 26.66 support and Java 26.3. Public API custom item v2 has icon/component/predicate changes; test generated mappings, custom weapons, block/entity registrations and resource-pack negotiation.

Sources: https://github.com/GeyserMC/Geyser/commit/2ae827dbd7c82127e66549b7d29ab83b977327c6 and https://github.com/GeyserMC/Geyser/blob/2ae827dbd7c82127e66549b7d29ab83b977327c6/gradle/libs.versions.toml . Comparison with upstream September 25 source 63a4e2b79b12f0d138777d5fd80176a112b4bd72 spans 144 commits; GitHub file list capped at 300 so not an exhaustive change audit.

## Validation
Compile/test both modules, then live-test stock Geyser dialogs and written books, custom bows/crossbows (charging, switching, release, offhand), tridents/spears, fishing, custom block mining, text displays, rider nametags, furniture, custom items, pack deployment and network/proxy hooks. A green build is not a live compatibility guarantee. The dialog lab remains removed; no graphical dialog rewrite or lectern suppression is introduced.
