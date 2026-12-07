import json
import tempfile
import unittest
import zipfile
from pathlib import Path
from revise_phase5 import revise, NATIVE_KEY, R1_VISIBLE, R2_VISIBLE, MARKERS


class Phase5RevisionTest(unittest.TestCase):
    def test_only_visibility_and_manifest_change(self):
        with tempfile.TemporaryDirectory() as d:
            src, dst, duplicate = [Path(d) / n for n in ('r1.zip', 'r2.zip', 'duplicate.zip')]
            ui = {NATIVE_KEY: {'bindings': [{}, {'source_property_name': R1_VISIBLE}]},
                  'dialog_lab_p4_root': {'controls': []},
                  'main_screen_content': {'modifications': []}}
            manifest = {'header': {'name': 'Dialog Lab P5', 'version': [1, 0, 0]}, 'modules': [{}]}
            with zipfile.ZipFile(src, 'w') as z:
                z.writestr('ui/server_form.json', json.dumps(ui))
                z.writestr('manifest.json', json.dumps(manifest))
                z.writestr('textures/example.png', b'unchanged')
            revise(src, dst)
            revise(src, duplicate)
            self.assertEqual(dst.read_bytes(), duplicate.read_bytes())
            with zipfile.ZipFile(dst) as z:
                self.assertIsNone(z.testzip())
                after = json.loads(z.read('ui/server_form.json'))
                self.assertEqual(after[NATIVE_KEY]['bindings'][1]['source_property_name'], R2_VISIBLE)
                after[NATIVE_KEY]['bindings'][1]['source_property_name'] = R1_VISIBLE
                self.assertEqual(after, ui)
                self.assertEqual(z.read('textures/example.png'), b'unchanged')
                self.assertEqual(json.loads(z.read('manifest.json'))['header']['version'], [1, 0, 1])
            with self.assertRaises(ValueError):
                revise(src, src)
            with self.assertRaises(ValueError):
                revise(dst, duplicate)

    def test_reserved_markers(self):
        def visible(title):
            result = title
            for marker in MARKERS:
                result = result.replace(marker, '', 1)
            return result == title
        for phase, keys in ((4, ['Page 1', 'Page 2'] + [f'Detail {i}' for i in range(8)]),
                            (5, [f'Grid {i}' for i in range(5)] + ['Detail'])):
            for key in keys:
                self.assertFalse(visible(f'Twilight Lab P{phase} {key}'))
                self.assertTrue(visible(f'Twilight Lab P{phase} Safe {key}'))
        for title in ('Twilight Lab P5 Native', 'Twilight Lab P3 r1', 'Twilight Lab P2 r1', 'Shop', 'Settings', ''):
            self.assertTrue(visible(title))
