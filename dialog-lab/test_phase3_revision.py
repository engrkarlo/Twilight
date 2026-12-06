import unittest, tempfile, zipfile, json
from pathlib import Path
from build_phase3 import patch, TITLE
from revise_phase3 import revise

class RevisionTest(unittest.TestCase):
    def test_clickable_control_owns_index_and_art_in_all_states(self):
        with tempfile.TemporaryDirectory() as d:
            src=Path(d)/'r1.zip';out=Path(d)/'r2.zip'
            old={'namespace':'server_form','long_form_scrolling_content':{'modifications':[{'value':[{'p2':{}}]},{'value':[{'dialog_lab_p3_book':patch()}]}]}}
            with zipfile.ZipFile(src,'w') as z:
                z.writestr('ui/server_form.json',json.dumps(old))
                z.writestr('manifest.json',json.dumps({'header':{},'modules':[{}]}))
                z.writestr('textures/dialog_lab_p3/icon0.png',b'unchanged')
            revise(src,out)
            with zipfile.ZipFile(out) as z:
                ui=json.loads(z.read('ui/server_form.json'))
                mods=ui['long_form_scrolling_content']['modifications']
                self.assertEqual(mods[0],old['long_form_scrolling_content']['modifications'][0])
                book=mods[1]['value'][0]['dialog_lab_p3_book']
                self.assertIn(TITLE,book['bindings'][1]['source_property_name'])
                self.assertEqual(book['controls'][1]['heading']['text'],'Recipe test r2')
                for i,entry in enumerate(book['controls'][2]['slots']['controls']):
                    slot=next(iter(entry.values()))
                    self.assertEqual(slot['type'],'collection_panel')
                    self.assertEqual(slot['collection_name'],'form_buttons')
                    button=slot['controls'][0]['press']
                    self.assertEqual(button['type'],'button')
                    self.assertEqual(button['collection_index'],i)
                    self.assertEqual(button['bindings'][0]['binding_collection_name'],'form_buttons')
                    if i<4:
                        for state in button['controls']:
                            self.assertEqual(next(iter(state.values()))['controls'][1]['art']['texture'],f'textures/dialog_lab_p3/icon{i}')
                self.assertEqual(z.read('textures/dialog_lab_p3/icon0.png'),b'unchanged')
