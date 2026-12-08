# Java dialog conversion — runtime evidence and acceptance checklist

This is an evidence ledger, not a declaration of visual parity. Target: Java 26.3, official Geyser 2.12.1, unmodified Bedrock client. PR #2, branch feat/dialog-support. No required fork, modified client or additional plugin.

## Automated evidence

Builds 112–119 reported success for commits fe2dd46, b0e6a64, 1dcdfc4, 003a725, 0aca82e, 8374a02, 1df82fd and 1cbe07d. Build 120 was queued when the experimental UI was isolated from the default pack path (c5fa7af). Check the exact head's Actions run before installing. Java/Bedrock screenshots, actual packet captures and input measurements are still missing.

| Surface | Appearance | Interaction | Navigation | Evidence / limitation |
|---|---|---|---|---|
| R4 standard forms | JAVA_STYLE_PENDING | PENDING | PENDING | Existing route retained; no new client comparison |
| Live graphical multi-action | JAVA_STYLE_PENDING | DEGRADED | PENDING | Shared layout and original callback tests; default detached artwork buttons |
| Live graphical notice/confirmation | JAVA_STYLE_PENDING | PENDING | PENDING | Original Geyser holder semantics and action plan tests |
| Positioned artwork experiment | JAVA_STYLE_PENDING | PENDING | PENDING | Geometry tests, candidate UI using native slot button; disjoint/overlapping actions retain footer controls |
| Graphical inputs, item bodies, dialog lists, server links | NATIVE_FALLBACK or existing R4 | PENDING | PENDING | Not universally implemented by the live carrier |
| Remote proxy persistent carrier | NATIVE_FALLBACK or existing R4 | PENDING | PENDING | Local Paper inventory carrier is not a proxy transport |
| DDUI custom composition | FAILED (not implemented) | PENDING | PENDING | Read-only codec registration probe; no DDUI traffic or claimed rendering |

Missing base textures, unsupported components, draw/action capacity and unresolved registry definitions are logged separately. The carrier has 192 draw records and 29 action slots; these are implementation limits, not demonstrated Bedrock protocol limits. Layout spacing, scaling, actual Java font matching, visual chrome, scroll/focus and full artwork interaction require paired client testing. Native command/URL confirmation and wait screens continue to use Geyser's own security and lifecycle semantics.

## Reference evidence

- JSON UI skill repository: https://github.com/boredape874/mcbejsonuimasterAI/tree/527276c024ecf2245fc5ae52fc1ffc2dc0a3f440 . Consult AGENTS, routing, server-form, native chest container, logic and debugging references.
- Official vanilla samples lock: https://github.com/Mojang/bedrock-samples/tree/46ba6ea985fb5a92d79a9419198f10dda14c199d/resource_pack/ui (1.26.50.4; exact deployed version still needs checking). In ui_common.json, common.container_slot_button_prototype uses collection_details and native container button mappings. chest_screen.json establishes container_items and the large chest collection. The experiment reuses those names, not arbitrary callbacks. Dynamic position bindings are inherited from the existing Twilight carrier, not newly runtime-proven.
- Cloudburst protocol: https://github.com/CloudburstMC/Protocol/tree/3.0 . BedrockPeer#getCodec and BedrockCodec#getPacketDefinition are used to inspect the negotiated stock codec. The probe reports missing required registrations or WIRE_CANDIDATE_VISUAL_UNVERIFIED, never activation. Packet definitions and codecs do not establish a custom Java-style composition.
- Allay reference: https://github.com/AllayMC/Allay/tree/54744934c6be419cdb379778ad7fd231ef9a0f2d . PacketEncoder_v944/v975 and PacketEncoderV975DDUITest demonstrate the version boundary for store property/instance addressing in that implementation, not proof of stock Geyser interoperability.
- Geyser's DialogManager and DialogHolder maintain the active holder and command confirmation, URL, cancellation and after-action semantics. Do not bypass those checks.
- User-supplied Crop & Kettle 1.4 resource and data packs: inspected cookbook/builder/template.mcfunction, cookbook/sections/front/page.mcfunction, distiller_book/builder/template.mcfunction, foodie_book/macro.mcfunction. They combine runtime translations, bitmap fonts, negative advances, nested arguments and run_command click events with after_action none. No pack-specific production branches or copied third-party assets were added.

## Repeatable stock-client acceptance run

1. Back up the plugin, config and existing generated pack. Use a successful build of the PR branch, official Geyser and the same Java resource/data pack stack. Do not use a separate old dialog lab pack in the parity run. Keep the production config and other conversions intact.
2. For initial tests set dialogs.normal-layout, dialogs.graphical-body, dialogs.live-pages and dialogs.trace to true. Leave dialogs.experimental-artwork-hit-targets false. Rebuild using the existing Twilight pack-generation workflow, restart as needed and reconnect with the newly generated pack. Record pack identity, Geyser build, Bedrock version, locale, GUI scale and device.
3. On the same server, compare Java and Bedrock as equivalent players with the same permissions/state. As an authorized tester run /function cnk:cookbook/open, /function cnk:distiller_book/open and /function cnk:foodie_book/open. Also open each book through its ordinary item/lectern route. Test covers, interior recipes, locked/unlocked pages, tabs, previous/next, Done and Escape. Do not count a working cover as a working book.
4. Capture trace lines for each page: DDUI status, graphical layout/decline reason, artwork action/region counts, live page container opened vs updated. Capture Bedrock Content Log if available. Compare paired images, check hit bounds, colors, fonts, native chrome, focus and scroll. A trace saying updated is not proof of same physical screen; check for close/open packets and visual flicker.
5. On a separate test pass enable dialogs.experimental-artwork-hit-targets, rebuild and reconnect. A positioned action has one slot and no duplicate footer control; complex or overlapping geometry keeps its footer button. Verify visible art activates the exact original action, on mouse and touch (controller where available); check first/middle/last actions, no item extraction or click-through, no internal marker text, and no stale action after page replacement. Disable the experiment and rebuild immediately if those checks fail.
6. Exercise vanilla notice/confirmation/multi-action with no artwork, nested dialogs, registered dialogs and clear, malformed/missing glyphs, protected command confirmation, URL, wait for response, disconnect, server transfer, unrelated container open, normal inventories, reload and existing item/entity/animation mappings. Record native fallback as unmet appearance, never parity.
7. Do not merge until the final head passes CI and the visual, interaction and same-screen criteria are measured. When reporting defects attach the exact commit, pack identity, paired images, trace and client log.

The current branch does not meet the universal Java visual parity acceptance gate. Do not claim that the DDUI probe is a functioning renderer or that automated tests prove client visuals.
