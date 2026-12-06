#!/usr/bin/env python3
"""Revise P3 r1 into r2 without changing server title or button order."""
import argparse, hashlib, json, uuid, zipfile
from pathlib import Path


def revise(source, output):
    with zipfile.ZipFile(source) as z:
        files = {n:z.read(n) for n in z.namelist()}
    ui = json.loads(files['ui/server_form.json'])
    mods = ui['long_form_scrolling_content']['modifications']
    book = next(m['value'][0]['dialog_lab_p3_book'] for m in mods if 'dialog_lab_p3_book' in m['value'][0])
    book['controls'][1]['heading']['text'] = 'Recipe test r2'
    slots = book['controls'][2]['slots']
    slots.pop('collection_name', None)
    for entry in slots['controls']:
        slot = next(iter(entry.values()))
        index = slot.pop('collection_index')
        slot.update(type='collection_panel', collection_name='form_buttons')
        label = str(index+1) if index<4 else ('<' if index==4 else '>' if index==5 else 'Done')
        states = []
        for state,color in [('idle',[0.77,0.77,0.77]),('hover',[0.37,0.65,0.32]),('pressed',[0.52,0.52,0.52])]:
            parts=[{'base':{'type':'image','texture':'textures/ui/white_background','color':color,'size':['100%','100%'],'layer':1}}]
            if index<4:
                parts.append({'art':{'type':'image','texture':f'textures/dialog_lab_p3/icon{index}','size':[20,20],'anchor_from':'top_middle','anchor_to':'top_middle','offset':[0,2],'layer':5}})
            parts.append({'caption':{'type':'label','text':label,'color':[0.12,0.12,0.12],'shadow':False,'layer':6,'anchor_from':'bottom_middle' if index<4 else 'center','anchor_to':'bottom_middle' if index<4 else 'center','offset':[0,-2] if index<4 else [0,0],'font_size':'small' if index<4 else 'normal'}})
            states.append({state:{'type':'panel','size':['100%','100%'],'controls':parts}})
        slot['controls']=[{'press':{'type':'button','size':['100%','100%'],'collection_index':index,'layer':2,
            'default_control':'idle','hover_control':'hover','pressed_control':'pressed','sound_name':'random.click',
            'bindings':[{'binding_type':'collection_details','binding_collection_name':'form_buttons'}],
            'button_mappings':[{'from_button_id':'button.menu_select','to_button_id':'button.form_button_click','mapping_type':'pressed','button_up':True}, {'from_button_id':'button.menu_ok','to_button_id':'button.form_button_click','mapping_type':'focused'}],
            'controls':states}}]
    files['ui/server_form.json']=json.dumps(ui,sort_keys=True).encode()
    manifest=json.loads(files.pop('manifest.json'))
    digest=hashlib.sha256(b''.join(k.encode()+v for k,v in sorted(files.items()))).hexdigest()
    manifest['header'].update(description='Phase 3 revision 2; direct indexed buttons',uuid=str(uuid.uuid5(uuid.NAMESPACE_URL,'dialog-lab-p3-r2-header:'+digest)),version=[1,0,1])
    manifest['modules'][0].update(uuid=str(uuid.uuid5(uuid.NAMESPACE_URL,'dialog-lab-p3-r2-module:'+digest)),version=[1,0,1])
    files['manifest.json']=json.dumps(manifest,sort_keys=True).encode()
    with zipfile.ZipFile(output,'w',zipfile.ZIP_DEFLATED) as z:
        for name,data in sorted(files.items()):
            info=zipfile.ZipInfo(name);info.compress_type=zipfile.ZIP_DEFLATED;z.writestr(info,data)
    return digest

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('source',type=Path);p.add_argument('output',type=Path);a=p.parse_args();print(revise(a.source,a.output))
