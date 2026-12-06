#!/usr/bin/env python3
"""P4 r2: hide the native long-form panel for the reserved frameless lab titles."""
import argparse
import hashlib
import json
import uuid
import zipfile
from pathlib import Path

# These two reserved strings exclude P4 Safe, P3, P2 and ordinary forms.
# Use the documented string subtraction test, not a long chain of AND terms.
NATIVE_VISIBLE = "((#title_text - 'Twilight Lab P4 Page ' - 'Twilight Lab P4 Detail ') = #title_text)"
NATIVE_KEY = 'long_form@common_dialogs.main_panel_no_buttons'


def revise(source, output):
    with zipfile.ZipFile(source) as z:
        files = {n: z.read(n) for n in z.namelist()}
    ui = json.loads(files['ui/server_form.json'])
    manifest = json.loads(files['manifest.json'])
    if manifest['header']['name'] != 'Dialog Lab P4' or 'dialog_lab_p4_root' not in ui or 'long_form' not in ui or NATIVE_KEY in ui:
        raise ValueError('Expected original Phase 4 r1 pack')
    # Vanilla long_form inherits main_panel_no_buttons and has no bindings array.
    # Replace only this definition, retaining all vanilla properties explicitly.
    del ui['long_form']
    ui[NATIVE_KEY] = {
        '$title_panel': 'common_dialogs.standard_title_label',
        '$title_size': ['100% - 15px', 10],
        '$title_max_size': ['100% - 15px', 10],
        'size': [225, 200],
        '$text_name': '#title_text',
        '$title_text_binding_type': 'none',
        '$child_control': 'server_form.long_form_panel',
        'layer': 2,
        'bindings': [
            {'binding_name': '#title_text', 'binding_type': 'global'},
            {'binding_type': 'view', 'source_property_name': NATIVE_VISIBLE,
             'target_property_name': '#visible'}
        ]
    }
    files['ui/server_form.json'] = json.dumps(ui, sort_keys=True).encode()
    del files['manifest.json']
    digest = hashlib.sha256(b''.join(k.encode()+v for k,v in sorted(files.items()))).hexdigest()
    manifest['header'].update(description='Phase 4 r2: explicit native panel visibility',
        uuid=str(uuid.uuid5(uuid.NAMESPACE_URL, 'dialog-lab-p4-r2-header:'+digest)), version=[1,0,1])
    manifest['modules'][0].update(uuid=str(uuid.uuid5(uuid.NAMESPACE_URL, 'dialog-lab-p4-r2-module:'+digest)), version=[1,0,1])
    files['manifest.json'] = json.dumps(manifest, sort_keys=True).encode()
    with zipfile.ZipFile(output, 'w', zipfile.ZIP_DEFLATED) as z:
        for name,data in sorted(files.items()):
            info = zipfile.ZipInfo(name)
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info,data)
    return digest


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('source', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    print(revise(args.source, args.output))
