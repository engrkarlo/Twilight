# Dialog rebuild
Phase 0: retire failed renderer, preserve offline extraction, native Geyser pass-through, clean pack deployment and existing config. CI and live regression gate.
Phase 1: isolated native form baseline/test command.
Phase 2: one original texture and working native button.
Phase 3: multiple independent positioned controls, verify response indices.
Phase 4: real cookbook prototype, navigation.
Phase 5: dynamic content and state.
Phase 6: original Java dialog bridge on proven renderer.
Phase 7: universal standard datapack and plugin dialog translation.
Phase 8: lifecycle, safety, caching and performance.
Phase 9: compatibility, documentation, regression tests.
Only proceed after live client verification of each milestone. No datapack-specific production hardcoding, client mods or Geyser fork required by the preferred approach. If rendering fails, isolate alternatives before expanding scope. Preserve existing conversions and config. Keep PR #2 on feat/dialog-support; no merge until validated.

P0 CI #73 passed; live verification remains unrecorded. P1 native control and P2 static artwork fixture are implemented in the opt-in [dialog lab](../dialog-lab/README.md); live client gate remains mandatory before P3.

Build #74 live log: native, icon and texture calls all hit Cumulus loader constraint violation before sending. Runtime form access now resolves API-owned classes; P1/P2 remain unverified on client. No P3 work.

Build #75 passed CI and P1/P2 live: native, icon and texture each returned index 0; both artwork tests visible per user. P3 fixed indexed controls and native comparison fixture added, client verification required. P0 full unrelated-content regression remains outstanding. No P4 work.

P3 r1 live: positions, background, native indices and cancellation work; graphical clicks all index 0 and icons hidden. P3 r2 changes only the resource pack: direct indexed click controls and explicit art in each button state. No new server protocol or translator changes. Client verification pending.
