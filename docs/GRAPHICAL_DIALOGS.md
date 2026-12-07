# Standard Java dialogs on Bedrock

Twilight can present standard Java dialogs over the game world with a centered title, a scrollable text area and compact grey action buttons (live validation in progress). The generated pack and the Geyser-side bridge work together. Geyser opens the form and handles its response, including command confirmation, Escape, input validation and reopening.

## Enable on the dialog branch

1. Install the new Twilight.jar. In the backend Twilight config.yml set `dialogs.normal-layout: true` (inside the existing `dialogs` section). The retired `dialogs.enabled` key does not turn this feature on.
2. Run `/twilight convert` after the config has been loaded. Confirm the build report records `dialog_renderer: java_style_normal_v4`. Deploy the generated pack through your normal Twilight/Geyser setup.
3. If Geyser runs on a proxy, install the matching TwilightProxy.jar and set `bedrock.normal-dialogs: true` in its config. Restart Geyser and reconnect the Bedrock player so the new pack and Java dialog registry are both loaded. Remove any old dialog-lab pack from the Geyser pack stack. A higher-priority pack that replaces `ui/server_form.json` can change routing.

## First milestone

| Java content | Bedrock presentation |
| --- | --- |
| Notice and confirmation | Scrollable body with one or two fixed bottom actions. |
| Multi-action, dialog list, server links | Scrollable one-to-four-column grid. A declared exit action has a separate bottom button. |
| Text, boolean, single-option and number-range inputs | Java-style frame around Geyser's native input controls. Geyser handles the action selector and submission. |
| Registered or inline show packets | The bridge adds layout hints to the definition. Registry keys, ordinals and known-pack placeholders retain their original meaning. A registry reference can open the same styled dialog again through a button. |
| Item bodies, custom-font or sprite artwork, interactive text and larger column counts | Native Geyser presentation. The pack can still extract glyphs separately with `dialogs.extract-assets`. |

Buttons currently use the standard 150-unit Java width, reduced to fit smaller screens. The body uses a shared wrap width. Custom per-control widths, tooltip rendering, custom cookbook artwork and plugin-specific sidebar designs are outside this milestone. Inline child definitions embedded inside an action can open through the native renderer. Built-in definitions transmitted only as known-pack placeholders also use Geyser's renderer.

## Live acceptance

Run these as an operator targeting the Bedrock player (replace `Player` with their exact server name). The same commands on a Java client provide a reference.

```mcfunction
/minecraft:dialog show Player {type:"minecraft:notice",title:"Twilight notice",body:{type:"minecraft:plain_message",contents:"Check the title and the bottom button."}}
/minecraft:dialog show Player {type:"minecraft:confirmation",title:"Choose a route",yes:{label:"North",action:{type:"minecraft:run_command",command:"/me chose north"}},no:{label:"South",action:{type:"minecraft:run_command",command:"/me chose south"}}}
/minecraft:dialog show Player {type:"minecraft:multi_action",title:"Routes",columns:2,actions:[{label:"A"},{label:"B"},{label:"C"}],exit_action:{label:"Done"}}
/minecraft:dialog show Player {type:"minecraft:notice",title:"Settings",inputs:[{type:"minecraft:boolean",key:"music",label:"Music",initial:true}],action:{label:"Save",action:{type:"minecraft:dynamic/run_command",template:"/me music=$(music)"}}}
```

Also open a registered datapack dialog with `/minecraft:dialog show Player namespace:id`. Test Escape on the confirmation, scroll a long list on Android, submit a changed input and open an ordinary Floodgate form immediately afterward. Check button activation with touch and a controller. CI checks packet data and pack structure. The target Bedrock client establishes appearance, focus, scrolling and tap behavior.

## Crop & Kettle model compatibility

The item resolver now expands dynamic children of composite models into combined layers with Geyser-compatible predicates. Repeated custom-model-data flags and ranges are combined, contradictory flags are pruned, and optional empty layers are retained. This addresses the scan failure seen with 17 Crop & Kettle item definitions (including Doughboy, Booze and faucet models). Unsupported client-only properties still use their usual branch; arbitrary runtime model conditions and exact dynamic display-entity state matching are not guaranteed. Expansion has a bounded work and variant limit, and errors name the failing definition.

Bitmap font textures do not need to divide evenly by their glyph grid. Both font compilers now use Java's integer cell dimensions and report ignored trailing pixels as a notice, not a strict conversion error. Zero-sized cells remain invalid. The original source images are never rewritten or stretched.

## Placement, crops and cooking stations

Crop & Kettle places temporary skull blocks, then replaces them with server-owned functional blocks and item displays. Seeds use the Java `using_item` criterion, not vanilla seed placement. Twilight now reads literal stacks even if name or custom data comes before the model component, discovers storage-backed display models within their function family, preserves declared use components in Geyser's mappings (with bounded client use duration), and prefers the actual mapped item variant for non-model-bone displays. The hopper UI uses the native desktop five-slot layout in the pocket profile when Java container layout is enabled. These changes require rebuilding and reconnecting; the actual client rendering and placement remain to be tested. The server's datapack remains responsible for placement, inventory consumption and crop growth. Per-position suppression of functional carrier blocks is not implemented by this patch.

The compiler keeps explicit Java component removals, maximum stack sizes and glint overrides in Geyser mappings.

## Runtime reliability follow-up

Item display actors bypass the general packet coalescer because the display bridge already owns batching and interpolation. On local Paper, a permitted block click with a custom consumable whose original use duration is at least one hour can start a short real use window if a normal Java use packet did not activate it. This lets the datapack's existing advancement and raycast run; it does not execute seed functions or change blocks directly. Folia and proxy-only use fallbacks are not included. These changes are designed to address the live reports; they still require client testing. No global hopper or crop texture replacement is made.

Placed datapack display models now have an independent, validated custom-model-data selector catalog for flag, string and range variants. Incomplete or unsupported groups retain the existing mapping fallback; the runtime reads actual Java stack values on each update. Repeated container title layouts are cached by pack metrics, locale, screen type, UI profile and title (256 entries), not by container ID. This reduces repeated title-layout work but does not establish client-side GUI latency or eliminate all carrier-block artifacts.

Build validation: inspect the generated UI as JSON instead of matching whitespace in its pretty-printed representation. Explicit farmland and dirt targets are accepted by the permitted long-use fallback even when a Paper build considers them interactable.

## Standard renderer revision 2 — live feedback
Build #87 reached the actual Java renderer and scrolling/close worked on Android, but no action buttons rendered. The deployed ZIP uses the non-native #form_button_contents name; native server_form.json exposes #form_button_length. Replace it with the native count, direct grid/factory bindings, content-sized grid height, explicit fixed cell widths, and native click mappings with collection_details. The original actions and their order stay with Geyser. The zero-width route tokens visibly rendered on the tested client; revision 2 uses distinct versioned route tokens and strips the exact token in the graphical label binding. The matching JAR and regenerated pack are required. If the pack is absent or overridden, those tokens can still be visible on native forms. No per-dialog rectangle or dynamic width binding; center the scroll area and put the title and close control at the top. Ordinary forms retain the native long_form/custom_form controls through the same single factory. For notice/confirmation, the native collection factory places actions in the bottom row; an explicit exit action uses its original final index in an independently filtered footer. Test all buttons, title stripping, centering, scroll and ordinary form regressions. Source references: https://github.com/bedrock-dot-dev/packs/blob/master/stable/resource/ui/server_form.json and https://wiki.bedrock.dev/json-ui/dynamic-content-generation . UI engine and input focus still require live verification; no cookbook or seamless page changes added.

## Revision 3 — visual polish and actual chained dialogs
R2 (#88, fa23c94) was live-tested on Android: clean titles, frameless presentation, two/three-column grids, bottom notice/confirmation/exit buttons, and North/South command responses worked. Preserve the native collection binding, button mappings, and Geyser callbacks. R3 reduces default button pitch to 126x20 Bedrock UI units (100 for four columns), uses measured label height, adjusts body/title scale, and adds uniform translucent world shading only to marked routes. Sizes are conservative Bedrock approximations, not yet per-button Java width parity. Actual Java widget PNGs are imported from the effective Java resource pack or the version-verified vanilla cache at conversion time. Symmetric nine-slice metadata is translated; the highlighted sprite is reused for pressed, with generated R2 fallback if unavailable. Close sprites are used if both are available, otherwise the native close icon remains. Build report `dialog_button_sprites` distinguishes java_sprites, mixed_fallback, generated_fallback. Locked routes omit the X; native Geyser still enforces cancel semantics, which may reopen a form. No global form animations changed. Inline show_dialog child definitions receive bounded presentation decoration (8 nested levels, 256 definitions), preserving action semantics and registry references; unsupported children stay native. Geyser remains responsible for commands, input, and wait/close actions. Native SimpleForm still closes/reopens on response: no promise of persistent or flicker-free server navigation. Tests verify PNG bytes, metadata, locked routes and nested actions, not actual Bedrock rendering. Reconvert and restart/reconnect with matching JARs. No custom-font runtime renderer, arbitrary widths, item bodies or Java-style native input controls yet.

Short tests for in-game chat:
```mcfunction
/dialog show @s {type:"notice",title:"Page 1",action:{label:"Next",action:{type:"show_dialog",dialog:{type:"notice",title:"Page 2",action:{label:"Done"}}}}}
/dialog show @s {type:"notice",title:"Stay",pause:false,after_action:"none",action:{label:"Ping",action:{type:"run_command",command:"/me ping"}}}
/dialog show @s {type:"notice",title:"Locked",can_close_with_escape:false,action:{label:"Done"}}
/dialog show @s {type:"notice",title:"Input",inputs:[{type:"boolean",key:"music",label:"Music",initial:true}],action:{label:"Save",action:{type:"dynamic/run_command",template:"/me music=$(music)"}}}
```
Use Page 1 -> Page 2 to assess actual transition and closing. Stay/Ping must run the command and return to the same logical dialog; use Escape to close. The physical native form may still reopen. Confirm locked dialog has no X and Done works; test controller Escape. Also test ordinary Floodgate forms, all R2 buttons, longer body, smaller GUI scale and landscape/portrait where supported. For any unsupported forms, retain native Geyser behavior.

## Revision 4 — R3 visual regression fixes
Android live report: actions work; ordinary Java buttons look almost transparent, the dimming is a central square, the input form uses a Bedrock Submit button; locked X is absent and Java close sprite is visible on other routes. The Java 26.3 button PNGs use grayscale (PNG color type 0), not explicit RGBA. Normalize to RGBA retaining original 8-bit gray samples and opaque alpha (preserve real source transparency on nonopaque overrides); retain nine-slice metadata. This is a likely client texture-format issue, not a proven engine diagnosis. Set image alpha=1 and stretch flags on button images. Shade explicitly disables aspect-ratio preservation and stretches to its parent. Input routes use a separate scrolling page with the original generated_contents factory and a styled native submit button; ordinary custom forms and native input widgets retain their existing controls, and Submit stays localized. Do not change form responses, routing markers, collection indices, or action handlers. Test shade coverage, opacity, input submit, ordinary forms and R3 chains live. No persistent transport or custom bitmap component renderer introduced. Sources: https://wiki.bedrock.dev/json-ui/json-ui-documentation and https://github.com/bedrock-dot-dev/packs/blob/master/stable/resource/ui/server_form.json .

## Phase 3A — experimental bitmap-only real dialog bodies
R4 (#90, 7a69581) was accepted for button appearance, full-world dimming and smooth close/reopen chaining. Keep R4 UI actions. Enable `dialogs.normal-layout: true` and `dialogs.graphical-body: true`, reconvert, restart/reconnect. The compiler extracts bitmap glyphs and builds up to 384 precomposed image scenes from individual glyphs and static en_us translations. A bounded resolver processes actual inline Java plain_message bodies, including inherited fonts, nested translation arguments and extras; only exact matching noninteractive white bitmap compositions render. Negative advances and ascent affect the precomposed artwork; line spacing is a fixed approximation. Unmatched text, hover/click events, mixed normal text, inputs and multi-body dialogs stay on the existing native path. No synthetic response indices or client downloads. Scene keys are SHA-256 of resolved runs. The one-pack backend bridge loads catalog at startup/Geyser reload; proxy and live multi-pack hosting are not enabled for this experiment. Report `dialog_graphical_scenes` is the compiled count. R4 rendering is unchanged when option is off. Actual Crop & Kettle cover contains nested dynamic arguments, click/hover tabs and multiple body blocks, so it is intentionally not claimed supported by this slice. Next: arbitrary composition transport, item sprites, mixed text, interaction hit regions, and cookbook lifecycle. No seamless transport changes.
