#!/usr/bin/env python3
"""P5 r2: restore the live-tested P4 r2 string-subtraction visibility technique."""
import argparse
import hashlib
import json
import uuid
import zipfile
from pathlib import Path

NATIVE_KEY = 'long_form@common_dialogs.main_panel_no_buttons'
MARKERS = ('Twilight Lab P4 Page ', 'Twilight Lab P4 Detail ',
           'Twilight Lab P5 Grid ', 'Twilight Lab P5 Detail')
R2_VISIBLE = '((#title_text' + ''.join(" - '" + m + "'" for m in MARKERS) + ') = #title_text)'
R1_VISIBLE = "(((#title_text - 'Twilight Lab P4 Page ' - 'Twilight Lab P4 Detail ') = #title_text) and " + ' and '.join(
    f"(not (#title_text = 'Twilight Lab P5 {key}'))" for key in [*(f'Grid {i}' for i in range(5)), 'Detail']) + ')'


def revise(source, output):
    source, output = Path(source), Path(output)
    if source.resolve() == output.resolve():
        raise ValueError('Do not overwrite the input pack')
    if source.stat().st_size > 2_000_000:
        raise ValueError('Unexpected pack size')
    with zipfile.ZipFile(source) as z:
        if sum(i.file_size for i in z.infolist()) > 8_000_000 or len(z.namelist()) != len(set(z.namelist())):
            raise ValueError('Unexpected archive contents')
        files = {n: z.read(n) for n in z.namelist()}
    ui = json.loads(files['ui/server_form.json'])
    manifest = json.loads(files['manifest.json'])
    if manifest['header']['name'] != 'Dialog Lab P5' or manifest['header']['version'] != [1, 0, 0]:
        raise ValueError('Expected P5 r1 pack')
    native = ui[NATIVE_KEY]
    if native['bindings'][1]['source_property_name'] != R1_VISIBLE:
        raise ValueError('Unexpected P5 r1 visibility expression')
    native['bindings'][1]['source_property_name'] = R2_VISIBLE
    files['ui/server_form.json'] = json.dumps(ui, sort_keys=True).encode()
    del files['manifest.json']
    digest = hashlib.sha256(b''.join(k.encode() + v for k, v in sorted(files.items()))).hexdigest()
    manifest['header'].update(description='Phase 5 r2: restore P4 r2 native visibility technique',
        uuid=str(uuid.uuid5(uuid.NAMESPACE_URL, 'dialog-lab-p5-r2-header:' + digest)), version=[1, 0, 1])
    manifest['modules'][0].update(uuid=str(uuid.uuid5(uuid.NAMESPACE_URL, 'dialog-lab-p5-r2-module:' + digest)), version=[1, 0, 1])
    files['manifest.json'] = json.dumps(manifest, sort_keys=True).encode()
    with zipfile.ZipFile(output, 'w', zipfile.ZIP_DEFLATED) as z:
        for name, data in sorted(files.items()):
            info = zipfile.ZipInfo(name)
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, data)
    return hashlib.sha256(output.read_bytes()).hexdigest()


if __name__ == '__main__':
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('source', type=Path)
    p.add_argument('output', type=Path)
    a = p.parse_args()
    print(revise(a.source, a.output))
