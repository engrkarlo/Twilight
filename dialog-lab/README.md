# P1/P2 isolated Dialog Lab (r1)

The lab is an opt-in developer fixture on stock Geyser-Spigot. It does not change real Java dialogs, the main Twilight pack, form factories, response indices, or the Java dialog bridge.

Install the tiny lab pack in Geyser's packs directory as `dialog-lab-p2.zip` (not a filename beginning with twilight, because Twilight's stale-file cleanup retires such packs). Enable `dialogs.lab-enabled: true`. Fully restart and reconnect. Remove other packs that modify server_form.json for this isolated test; retain the clean production Twilight pack. No full conversion is required for the lab pack itself.

Run:
- `/twilight dialogtest status`: on-disk pack fingerprint, not a client-load assertion.
- `/twilight dialogtest native`: plain form and Done.
- `/twilight dialogtest icon`: same original texture via native button image binding.
- `/twilight dialogtest texture`: one standalone original glyph image above the native Done button. One additive modification of long_form_scrolling_content only; exact title match. If the image fails, Done should remain visible. No custom factory or replacement of native controls.
- Repeat native after texture. Report screenshots, and whether Done returns index 0 each time. If any fail, include Creator content log and server DialogLab lines. Do not proceed to Phase 3 until this is verified.

Pack generation (on a development machine, not required on Pterodactyl):
`python dialog-lab/build_phase2.py pack.zip cnk.book:base 41010`

The font and glyph are configurable CLI inputs, not hardcoded production logic. The example is a verified blue Cookbook page from the previous user-provided pack. Source pack must have the extracted glyph catalog; alternatively use a Twilight build with dialogs.extract-assets true. No artwork is committed to GitHub. The UI image is static, not yet a fully composited Java cookbook. Remove the lab pack and disable the lab after testing.

References: Mojang bedrock-samples resource_pack/ui/server_form.json; https://wiki.bedrock.dev/json-ui/modifying-server-forms ; https://geysermc.org/wiki/geyser/forms/ .

Runtime fix after live build #74: Paper exposed conflicting copies of Cumulus, so the lab now constructs and submits forms using the exact form class loader from the Geyser API signature. No pack changes; reuse r1. Successful CI does not establish client rendering.


## Phase 3 (r1) — fixed graphical targets

P1/P2 passed live on the user's Bedrock client with build #75: all three responses index 0, both images visible (server times 16:40:42, 16:41:01, 16:41:26). Replace dialog-lab-p2.zip with dialog-lab-p3.zip; P3 includes P2 and uses a distinct manifest identity. Keep lab-enabled true; restart and reconnect. No conversion needed for the lab itself.

- /twilight dialogtest indices: native seven-button control, no graphical overlay.
- /twilight dialogtest layout: actual page artwork, four recipe icons, Previous, Next and Done in independently fixed positions. Exact title gating, no changes to the server form factory, native light buttons with collection_details and explicit collection_index.
- Test each graphical target separately by reopening the form; simple forms close on selection. Expected mapping 0 Tomato, 1 Cornbread, 2 Fried Rice, 3 Carrot Cake, 4 Previous, 5 Next, 6 Done. The native list is retained below as a diagnostic fallback, not part of the target graphical design. Do not use it as evidence that overlay clicks work. No recipe or navigation actions yet.
- Verify native/icon/texture still work, and close without selection. Send screenshot of layout and console index results. Proceed to P4 only when the graphical targets work.

Generate using python dialog-lab/build_phase3.py dialog-lab-p2.zip pack.zip --output dialog-lab-p3.zip (original extracted pack required). Static fixture sprite keys can be replaced via --sprites. Reference technique: https://github.com/markeev/bedrock-tile-menu (manual indexed controls); no external plugin required. No production datapack-specific logic.

### P3 revision 2 — live findings and isolated resource-pack fix
Build #76 live log (latest (9).log): indices returned 0–6; graphical layout rendered but ten consecutive graphical responses were 0, and recipe sprites were obscured. The later native fallback responses worked; close returned USER_CLOSED. P3 is not yet accepted. Revision 2 assigns collection_index directly to each actual clickable button in its own collection_panel, using explicit button mappings and sprite artwork inside all button states. The server title and seven button slots remain unchanged. Generate with `python dialog-lab/revise_phase3.py dialog-lab-p3.zip dialog-lab-p3-r2.zip`. Remove the old pack and install r2 (name it dialog-lab-p3.zip for status command), restart and reconnect. The visible heading must read Recipe test r2; form title remains Twilight Lab P3 r1 by design. No new JAR needed. Test graphical buttons only, reopen per selection. P4 remains blocked on client verification.


## Phase 4 (r1) — cookbook prototype

P3 r2 accepted: user confirmed both graphical and fallback indices 0–6; all four sprites visible. latest (10).log lines 3032–3109 contain 15 selections and line 3114 clean close. Known-good r2 archive SHA-256 b5fd44fe9e55ce456667d301c7adef6708a2da047625cd93d33e50d65d568db2. Do not change the r2 generator or baseline.

Install only dialog-lab-p4.zip, remove earlier lab packs (keep a copy of r2), update JAR and restart/reconnect. No full Twilight conversion or config reset needed. lab-enabled true.

- /twilight dialogtest layout: unchanged P3 r2 comparison.
- /twilight dialogtest bookframe: centered book with native frame/list retained, tests P4 transitions independently of frame removal.
- /twilight dialogtest book: frameless prototype; additive secondary server form factory, hides stock long form only for ten exact P4 titles. Reuses r2 indexed collection controls without duplicate fallback buttons.
- Both modes: two catalog pages (four real sprites each), Previous/Next wrap, each recipe opens its own detail page, Back returns to originating page, Done closes. No reopening after cancel. Navigation is server-owned, scheduled two ticks after response, stale callback guard and ten-minute session expiry. Actual ingredients are not present in the supplied resource pack; detail views are explicitly previews, no invented recipes.
- Verify bookframe first, then book; test Next, Previous, each recipe, Back, Done, cancel and normal forms. If frameless fails use bookframe and report screenshot/log; remove P4 pack and restore unchanged r2 if ordinary forms regress. This is a new experimental title-gated factory, not yet verified live.
- Pack generation: python dialog-lab/build_phase4.py dialog-lab-p3-r2.zip pack.zip --output dialog-lab-p4.zip. Source is previous extracted Twilight asset pack; original artwork remains local. No production datapack-specific logic. See https://wiki.bedrock.dev/json-ui/modifying-server-forms for additive factory technique.

### Phase 4 r2 — native frame suppression
User confirmed P3 layout, P4 bookframe and navigation work. Frameless book rendered behind the native form, which remained visible. Suspected cause: r1 appends bindings to a native definition with no explicit binding array. r2 explicitly defines long_form@common_dialogs.main_panel_no_buttons with unchanged vanilla properties and title visibility binding using the documented string subtraction technique. Reserved substrings Twilight Lab P4 Page / Detail identify only frameless lab screens under normal usage; Safe titles retain the native form. All other UI definitions and all nine PNGs unchanged. No new JAR or configuration changes. Generate with `python dialog-lab/revise_phase4.py dialog-lab-p4.zip dialog-lab-p4-r2.zip`. Replace old pack, rename r2 to dialog-lab-p4.zip, restart and reconnect. Verify book, bookframe, layout and ordinary forms. Expected pack SHA-256 cb47878a2eb97bca9ec9144717c9ffc8bfbaef12e63e3f944ef5d5e8e8fb8c6d. Tests verify structure and intended title filtering, not Bedrock runtime rendering. Live test required before P5.

## Phase 5 — reusable data-bound screens (live gate pending)
P4 r2 accepted by user on Dec 7: screenshot shows frameless book, all buttons work. Preserve that archive and generator. P5 adds six reusable layouts (grid counts 0–4 and detail), not one screen per recipe or page. Native Cumulus button labels and local image paths supply data, body supplies heading/page counter/detail. P3 r2 click mappings stay on actual indexed buttons, P4 factory and old scenes retained. These new collection bindings need actual Bedrock verification; offline tests cannot prove client behavior.
- Build: `python dialog-lab/build_phase5.py dialog-lab-p4-r2.zip --output dialog-lab-p5.zip`. Requires the exact accepted P4 r2 bytes, no original source asset archive needed. All existing PNGs preserved.
- Install only P5 ZIP as dialog-lab-p5.zip, replace JAR, restart/reconnect. lab-enabled true; no conversion/reset. Status lists supported filenames and hashes, not client-load confirmation.
- `/twilight dialogtest dynamicnative`: ordinary native control with dynamic data (also works without P5 pack; images need installed assets).
- `/twilight dialogtest dynamicframe`: same runtime data and graphical collection bindings, native frame/list retained.
- `/twilight dialogtest dynamic`: frameless nine entries, 4/4/1 per page, includes text-only Notes; per-player deterministic order. Select every entry, Back, Previous/Next wrap, Done, cancel.
- `/twilight dialogtest dynamicalt`: six entries, 4/2 per page and different header. `/twilight dialogtest dynamicempty`: zero entries, navigation/Done only. Two players should see independent page states and different order where their UUID offsets differ.
- Regression: book, bookframe, layout, native, unrelated shop/custom input forms. If bindings fail, compare dynamicnative and dynamicframe; restore P4 r2 without changing production packs. No Phase 6 or real dialog interception yet.
- Limits: fixed capacity four entries per page, bounded fixture text, local preloaded art, no arbitrary coordinate parsing. Details are diagnostic text, not actual recipes. Native fallback is an explicit diagnostic route; automatic production fallback comes with the bridge.
- References: https://wiki.bedrock.dev/json-ui/modifying-server-forms and https://github.com/bedrock-dot-dev/packs/blob/master/stable/resource/ui/server_form.json (native form text, texture and texture filesystem bindings).

### Phase 5 r2 — visibility regression only
Live P5 r1: user reports buttons work, P4/P5 native frame overlaps on page switches; P5 Grid 1 screenshot shows runtime Notes caption and native overlay. P4 regression screenshot title is P4 Page 2; layout is intentionally the earlier framed comparison fixture. Do not mark P5 accepted. The extended AND/NOT expression is the likely cause, not a proven client parser diagnosis. R2 restores the single subtraction expression across reserved P4 Page/Detail and P5 Grid/Detail markers. No changes to button state, navigation, assets, existing scenes, or Java. Generate: python dialog-lab/revise_phase5.py dialog-lab-p5-r1.zip dialog-lab-p5.zip (use original P5 r1 as input and distinct output). Keep the accepted P4 r2 outside the active packs directory. Install only P5 r2 as dialog-lab-p5.zip and reuse build #80; restart/reconnect. P5 r2 archive SHA-256 a6148fb820f506da8c5a0ab9b905d27a481b81fcb2b4c44249cf1f1b85d2e45f. Offline checks confirm nine PNGs, original factory, all P4/P5 scenes and click mappings unchanged; 16 frameless and 16 Safe title cases plus native titles simulated, ZIP and reproducibility verified. Bedrock evaluation still pending.
P5 dynamic means server-bound snapshots, NOT a persistent screen. Cumulus SimpleForm closes on action and opens a new snapshot; two-tick transition remains. Do not claim animation removal. Before Phase 6, isolate a persistent-screen experiment (local preloaded tab navigation only vs actual server-reactive DDUI/data store packet support on stock Geyser). Mojang DDUI scripting support does not establish custom graphical UI over Geyser; validate version, schema, rendering, callbacks and cleanup independently. No global animation overrides applied. Reference: https://learn.microsoft.com/en-us/minecraft/creator/documents/scripting/intro-to-ddui .
