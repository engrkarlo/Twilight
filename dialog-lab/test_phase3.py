import unittest, tempfile, zipfile, json
from pathlib import Path
from build_phase3 import build, patch, SLOTS, PAGE, TITLE, SPRITES

class Phase3Test(unittest.TestCase):
    def test_indexed_targets_are_inside_panel_and_do_not_overlap(self):
        p=patch()
        self.assertEqual(p['size'],[142,148])
        self.assertIn(TITLE,p['bindings'][1]['source_property_name'])
        slots=p['controls'][2]['slots']
        self.assertEqual(slots['collection_name'],'form_buttons')
        self.assertEqual([next(iter(c.values()))['collection_index'] for c in slots['controls']],list(range(7)))
        for i,_,x,y,w,h in SLOTS:
            self.assertTrue(0<=x<x+w<=142 and 0<=y<y+h<=148)
            for j,_,xx,yy,ww,hh in SLOTS:
                if i!=j:self.assertTrue(x+w<=xx or xx+ww<=x or y+h<=yy or yy+hh<=y)
            button=next(iter(slots['controls'][i].values()))['controls'][0]['press@common_buttons.light_text_button']
            self.assertEqual(button['$pressed_button_name'],'button.form_button_click')
            self.assertEqual(button['bindings'][0]['binding_collection_name'],'form_buttons')

    def test_preserves_phase2_and_copies_art(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);p2=root/'p2.zip';src=root/'src.zip';out=root/'out.zip'
            original={'array_name':'controls','operation':'insert_front','value':[{'phase2':{}}]}
            png=b'\x89PNG\r\n\x1a\n'
            with zipfile.ZipFile(p2,'w') as z:
                z.writestr('manifest.json','{}')
                z.writestr(PAGE+'.png',png)
                z.writestr('ui/server_form.json',json.dumps({'namespace':'server_form','long_form_scrolling_content':{'modifications':[original]}}))
            with zipfile.ZipFile(src,'w') as z:
                catalog={key:f'textures/twilight/dialog/s{i}' for i,key in enumerate(SPRITES)}
                z.writestr('twilight/dialog-glyphs.json',json.dumps({'sprites':catalog}))
                for name in catalog.values():z.writestr(name+'.png',png)
            build(p2,src,out)
            with zipfile.ZipFile(out) as z:
                ui=json.loads(z.read('ui/server_form.json'))
                self.assertEqual(ui['long_form_scrolling_content']['modifications'][0],original)
                self.assertNotIn('main_screen_content',ui)
                self.assertEqual(z.read(PAGE+'.png'),png)
                for i in range(4):self.assertEqual(z.read(f'textures/dialog_lab_p3/icon{i}.png'),png)
