import json
import tempfile
import unittest
import zipfile
from pathlib import Path
from revise_phase4 import revise, NATIVE_KEY, NATIVE_VISIBLE


class Phase4RevisionTest(unittest.TestCase):
    def test_only_native_definition_and_manifest_change(self):
        with tempfile.TemporaryDirectory() as d:
            src = Path(d)/'r1.zip'
            dst = Path(d)/'r2.zip'
            old = {'namespace':'server_form', 'long_form':{'modifications':[]},
                   'dialog_lab_p4_root':{'controls':[{'book':{'type':'panel'}}]},
                   'main_screen_content':{'modifications':[{'value':[]}]},
                   'long_form_scrolling_content':{'modifications':[{'value':[]}]}}
            manifest = {'header':{'name':'Dialog Lab P4','version':[1,0,0]},'modules':[{}]}
            with zipfile.ZipFile(src,'w') as z:
                z.writestr('ui/server_form.json',json.dumps(old))
                z.writestr('manifest.json',json.dumps(manifest))
                z.writestr('textures/example.png',b'unchanged')
            revise(src,dst)
            with zipfile.ZipFile(dst) as z:
                ui = json.loads(z.read('ui/server_form.json'))
                self.assertNotIn('long_form',ui)
                native = ui.pop(NATIVE_KEY)
                self.assertEqual(native['$child_control'],'server_form.long_form_panel')
                self.assertEqual(native['bindings'][1]['source_property_name'],NATIVE_VISIBLE)
                self.assertEqual(native['bindings'][1]['target_property_name'],'#visible')
                old.pop('long_form')
                self.assertEqual(ui,old)
                self.assertEqual(z.read('textures/example.png'),b'unchanged')
                self.assertEqual(json.loads(z.read('manifest.json'))['header']['version'],[1,0,1])

    def test_reserved_title_filter_semantics(self):
        def visible(title):
            return title.replace('Twilight Lab P4 Page ','',1).replace('Twilight Lab P4 Detail ','',1)==title
        for key in ['Page 1','Page 2']+[f'Detail {i}' for i in range(8)]:
            self.assertFalse(visible('Twilight Lab P4 '+key))
            self.assertTrue(visible('Twilight Lab P4 Safe '+key))
        for title in ['Twilight Lab P3 r1','Twilight Lab P2 r1','Shop','Settings','']:
            self.assertTrue(visible(title))
