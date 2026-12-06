#!/usr/bin/env python3
"""Extend the verified P2 pack with fixed-position P3 controls; stdlib only."""
import argparse, hashlib, json, uuid, zipfile
from pathlib import Path

TITLE = 'Twilight Lab P3 r1'
PAGE = 'textures/dialog_lab_p2/page'
SPRITES = ('cnk:item/tomato', 'cnk:item/cornbread', 'cnk:item/egg_fried_rice', 'cnk:item/carrot_cake')
# index, name, x, y, width, height; all are relative to the 142x148 book panel.
SLOTS = ((0,'Tomato',20,24,36,34),(1,'Cornbread',67,24,36,34),
         (2,'Fried Rice',20,66,36,34),(3,'Carrot Cake',67,66,36,34),
         (4,'Previous',17,111,25,21),(5,'Next',81,111,25,21),(6,'Done',45,111,33,21))


def anchored(x,y,w,h):
    return {'size':[w,h], 'anchor_from':'top_left','anchor_to':'top_left','offset':[x,y]}


def tile(slot):
    i,name,x,y,w,h=slot
    # Each explicit index is carried by a collection child. The native light button
    # supplies focus, touch, press, and form response mapping; artwork is noninteractive.
    button={'$pressed_button_name':'button.form_button_click',
            '$button_text':str(i+1) if i<4 else ('<' if i==4 else '>' if i==5 else 'Done'),
            '$button_text_max_size':['100%',20], 'size':['100%','100%'], 'layer':2,
            'bindings':[{'binding_type':'collection_details','binding_collection_name':'form_buttons'}]}
    children=[{'press@common_buttons.light_text_button':button}]
    if i<4:
        # Static icon and label sit above the native button. The number remains visible at bottom.
        button['$button_text']=''
        children.extend([{'art':{'type':'image','texture':f'textures/dialog_lab_p3/icon{i}',
                       'size':[20,20],'anchor_from':'top_middle','anchor_to':'top_middle','offset':[0,2],'layer':3}},
                       {'number':{'type':'label','text':str(i+1),'color':[0.15,0.15,0.15], 'shadow':False,
                        'font_size':'small','anchor_from':'bottom_middle','anchor_to':'bottom_middle','offset':[0,-2],'layer':4}}])
    return {f'slot_{i}':{'type':'panel',**anchored(x,y,w,h),'collection_index':i,'controls':children}}


def patch():
    return {'type':'panel','size':[142,148],'anchor_from':'top_middle','anchor_to':'top_middle',
            'visible':False,'bindings':[{'binding_name':'#title_text','binding_type':'global'},
              {'binding_type':'view','source_property_name':f"(#title_text = '{TITLE}')",'target_property_name':'#visible'}],
            'controls':[{'book':{'type':'image','texture':PAGE,'size':[142,148],'layer':1}},
                        {'heading':{'type':'label','text':'Recipe test','color':[0.25,0.17,0.1],'shadow':False,
                                    'anchor_from':'top_middle','anchor_to':'top_middle','offset':[-9,9],'layer':2}},
                        {'slots':{'type':'panel','size':['100%','100%'],'collection_name':'form_buttons','layer':3,
                                  'controls':[tile(s) for s in SLOTS]}}]}


def build(p2, source, output, sprites=SPRITES):
    if len(sprites)!=4: raise ValueError('Four sprite keys required')
    with zipfile.ZipFile(p2) as z:
        files={p:z.read(p) for p in ('manifest.json','ui/server_form.json',PAGE+'.png')}
    ui=json.loads(files['ui/server_form.json'])
    ui['long_form_scrolling_content']['modifications'].append({'array_name':'controls','operation':'insert_front','value':[{'dialog_lab_p3_book':patch()}]})
    files['ui/server_form.json']=json.dumps(ui,sort_keys=True).encode()
    with zipfile.ZipFile(source) as z:
        catalog=json.loads(z.read('twilight/dialog-glyphs.json'))['sprites']
        for i,key in enumerate(sprites):
            name=catalog[key]
            if not name.startswith('textures/twilight/dialog/s') or not name.rsplit('/',1)[-1][1:].isdigit(): raise ValueError('Invalid sprite reference')
            entry=z.getinfo(name+'.png')
            if entry.file_size>1_000_000: raise ValueError('Oversized sprite')
            png=z.read(entry)
            if not png.startswith(b'\x89PNG\r\n\x1a\n'): raise ValueError('Not PNG')
            files[f'textures/dialog_lab_p3/icon{i}.png']=png
    del files['manifest.json']
    digest=hashlib.sha256(b''.join(k.encode()+v for k,v in sorted(files.items()))).hexdigest()
    manifest={'format_version':2,'header':{'name':'Dialog Lab P3','description':'Fixed indexed controls; includes P2', 'uuid':str(uuid.uuid5(uuid.NAMESPACE_URL,'dialog-lab-p3-header:'+digest)),'version':[1,0,0],'min_engine_version':[1,21,0]},'modules':[{'type':'resources','uuid':str(uuid.uuid5(uuid.NAMESPACE_URL,'dialog-lab-p3-module:'+digest)),'version':[1,0,0]}]}
    files['manifest.json']=json.dumps(manifest,sort_keys=True).encode()
    with zipfile.ZipFile(output,'w',zipfile.ZIP_DEFLATED) as z:
        for name,data in sorted(files.items()):
            entry=zipfile.ZipInfo(name);entry.compress_type=zipfile.ZIP_DEFLATED;z.writestr(entry,data)
    return digest

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('p2',type=Path);p.add_argument('source',type=Path);p.add_argument('--output',type=Path,default=Path('dialog-lab-p3.zip'));p.add_argument('--sprites',nargs=4,default=SPRITES);a=p.parse_args();print(build(a.p2,a.source,a.output,a.sprites))
