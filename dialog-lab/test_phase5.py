import copy
import unittest
from build_phase4 import scene
from build_phase5 import transform, KEYS, PREFIX
from revise_phase4 import NATIVE_KEY, NATIVE_VISIBLE

class Phase5Test(unittest.TestCase):
    def test_routing_and_indexed_dynamic_slots(self):
        button={'type':'collection_panel','collection_name':'form_buttons','controls':[{'press':{
            'type':'button','collection_index':0,'bindings':[{'binding_type':'collection_details','binding_collection_name':'form_buttons'}],
            'button_mappings':[{'to_button_id':'button.form_button_click'}],
            'controls':[{s:{'type':'panel','controls':[]}} for s in ('idle','hover','pressed')]}}]}
        old={'namespace':'server_form',NATIVE_KEY:{'bindings':[{}, {'source_property_name':NATIVE_VISIBLE}]},
            'dialog_lab_p4_root':{'controls':[{'book_0':scene(button,'Page 1')}]},
            'long_form_scrolling_content':{'modifications':[{'value':[]}]},
            'main_screen_content':{'modifications':[{'value':[]}]}}
        frozen=copy.deepcopy(old)
        new=transform(old)
        self.assertEqual(old,frozen)
        self.assertEqual(new['main_screen_content'],old['main_screen_content'])
        self.assertEqual(new['dialog_lab_p4_root']['controls'][0],old['dialog_lab_p4_root']['controls'][0])
        self.assertEqual(new['long_form_scrolling_content']['modifications'][0],old['long_form_scrolling_content']['modifications'][0])
        expr=new[NATIVE_KEY]['bindings'][1]['source_property_name']
        self.assertIn(NATIVE_VISIBLE,expr)
        self.assertNotIn('Safe',expr)
        for i,key in enumerate(KEYS):
            self.assertIn(PREFIX+key,expr)
            page=new['dialog_lab_p4_root']['controls'][i+1][f'dynamic_{i}']
            self.assertEqual(page['controls'][1]['body']['text'],'#form_text')
            self.assertEqual(page['bindings'][1]['source_property_name'],f"(#title_text = '{PREFIX}{key}')")
            slots=page['controls'][-1]['slots']['controls']
            n=2 if key=='Detail' else int(key[-1])+3
            self.assertEqual(len(slots),n)
            for index,slot in enumerate(slots):
                press=slot[f'slot_{index}']['controls'][0]['press']
                self.assertEqual(press['collection_index'],index)
                self.assertEqual(press['bindings'],button['controls'][0]['press']['bindings'])
                self.assertEqual(press['button_mappings'],button['controls'][0]['press']['button_mappings'])
                for state in press['controls']:
                    controls=next(iter(state.values()))['controls']
                    self.assertEqual(controls[1]['caption']['text'],'#form_button_text')
                    if key!='Detail' and index<int(key[-1]):
                        self.assertEqual(controls[2]['art']['bindings'][0]['binding_name_override'],'#texture')
                        self.assertEqual(controls[2]['art']['collection_index'],index)
