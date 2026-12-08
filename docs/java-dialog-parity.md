# Java dialog parity — experimental first gate

The new renderer is opt-in; it does not restore the old dialog viewer, HUD, or lectern hooks.
Set `ui.java-dialog-parity: true`, rebuild and deploy the pack, restart Twilight/Geyser, then reconnect.
On proxy installations update twilight-proxy too: the offered pack carries the v2 marker and UI together.
Disable the setting, rebuild/deploy and restart/reconnect to roll back. Do not stack another
server_form.json override above Twilight's pack during this experiment.

Geyser remains responsible for all actions, form IDs, responses and cancellation. Twilight only prefixes
presentation titles and copies inline children and registry definitions for sessions with the matching
pack. Native custom forms remain native; no action is inferred from labels. The UI factory owns
every button, in native response order. A server-side page change still replaces the form.
Restart/reconnect is necessary after rollback because registered dialogs are decoded per connection.

## Acceptance — stage 1 (not yet verified on client)

On Java 26.3 use the following command (operator); run it before tapping each of the seven actions:
```mcfunction
/dialog show @s {type:"minecraft:multi_action",title:"Twilight parity test",body:{type:"minecraft:plain_message",contents:"Tap each action in separate runs. The message must match the button."},actions:[{label:"Zero",action:{type:"minecraft:run_command",command:"say zero"}},{label:"One",action:{type:"minecraft:run_command",command:"say one"}},{label:"Two",action:{type:"minecraft:run_command",command:"say two"}},{label:"Three",action:{type:"minecraft:run_command",command:"say three"}},{label:"Four",action:{type:"minecraft:run_command",command:"say four"}},{label:"Five",action:{type:"minecraft:run_command",command:"say five"}},{label:"Six",action:{type:"minecraft:run_command",command:"say six"}}]}
```
Compare with stock Android Bedrock at comparable GUI scale. Check every index, scrolling, long labels,
close, double tap and an unrelated plugin form. A run_command requires the original Java permissions.
Then test a registry dialog and an inline show_dialog child; capture the Bedrock content log and screenshots.
The fixture command syntax and UI require live testing.

## Stage 2 handoff revision

Build #127 Android baseline: two command actions, seven visible buttons, scrolling, notice, nested child and X passed by user report. Seven distinct action effects and unrelated forms remain unverified.

The v2 pack moves the X into the frame, makes its scroll region and buttons frame-relative, and decorates inline dialog-list members without changing registry references or external titles. This revision requires rebuilding and reconnecting; a v1 pack is not eligible for v2 routing.

For a held written book with no readable pages, the bridge waits up to 200 ms for a Java dialog. If a dialog wins, it suppresses that empty book open. Readable and editable books are delegated immediately. On a Java show packet, only Geyser's synthetic held-book lectern is explicitly released; real lecterns are not intercepted. A pending unprepared lectern is discarded without restoring a nonexistent block. These are candidate fixes, not device-verified. The trace records session correlation, play/configuration/registry/clear and book arbitration events without text or inputs.

Test a long-pressed cookbook, ordinary signed book, real lectern, unrelated Bedrock form, inline dialog list and registry dialog. Capture logs if a floating lectern or flicker remains. Do not change the Java action dispatch.

## Open gates

- Generic runtime routes are initial code, not accepted device parity. Grid columns, footer layout,
  artwork/glyph runs, item bodies and input-form styling are deliberately not implemented in this gate.
- No live active-form text mutation; no independent action dispatch or fake inventory.
- Offer tracking does not establish competing UI pack priority. Proxy pack changes and registry
  presentation require reconnect; test concurrent users, decline, reload and rollback.
- Build both Gradle modules and run tests; do not publish a stable release before the Android gate.
