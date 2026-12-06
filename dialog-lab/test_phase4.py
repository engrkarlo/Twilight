import copy, unittest
from build_phase4 import scene, title, NAMES
from build_phase3 import patch
from revise_phase3 import revise
import tempfile, zipfile, json
from pathlib import Path

class Phase4Test(unittest.TestCase):
    def test_layouts_keep_r2_collection_and_response_mapping(self):
        with tempfile.TemporaryDirectory() as d:
            r1=Path(d)/'r1.zip';r2=Path(d)/'r2.zip'
            old={'namespace':'server_form','long_form_scrolling_content':{'modifications':[{'value':[{'dialog_lab_p3_book':patch()}]}]}}
            with zipfile.ZipFile(r1,'w') as z:
                z.writestr('ui/server_form.json',json.dumps(old))
                z.writestr('manifest.json',json.dumps({'header':{},'modules':[{}]}))
            revise(r1,r2)
            with zipfile.ZipFile(r2) as z:
                ui=json.loads(z.read('ui/server_form.json'))
            base=ui['long_form_scrolling_content']['modifications'][0]['value'][0]['dialog_lab_p3_book']['controls'][2]['slots']['controls'][0]['slot_0']
            saved=copy.deepcopy(base)
            for key in ['Page 1','Page 2']+[f'Detail {i}' for i in range(len(NAMES))]:
                controls=scene(base,key)['controls'][-1]['slots']['controls']
                expected=7 if key.startswith('Page') else 2
                self.assertEqual(len(controls),expected)
                for i,c in enumerate(controls):
                    slot=next(iter(c.values())); button=slot['controls'][0]['press']
                    self.assertEqual(slot['type'],'collection_panel')
                    self.assertEqual(slot['collection_name'],'form_buttons')
                    self.assertEqual(button['collection_index'],i)
                    self.assertEqual(button['button_mappings'],base['controls'][0]['press']['button_mappings'])
                    self.assertEqual(button['bindings'],base['controls'][0]['press']['bindings'])
                    x,y=slot['offset'];w,h=slot['size']
                    self.assertTrue(0<=x<x+w<=142 and 0<=y<y+h<=148)
            self.assertEqual(base,saved)
            self.assertNotEqual(title('Page 1'),title('Page 1',True))
