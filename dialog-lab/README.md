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
