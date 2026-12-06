#!/usr/bin/env python3
"""Phase 5: extend the exact live-tested P4 r2 pack with reusable form-bound scenes."""
import argparse, copy, hashlib, json, uuid, zipfile
from pathlib import Path
from build_phase4 import anchored, binding, text_control, tile, PAGE
from revise_phase4 import NATIVE_KEY, NATIVE_VISIBLE

BASE_HASH = 'cb47878a2eb97bca9ec9144717c9ffc8bfbaef12e63e3f944ef5d5e8e8fb8c6d'
PREFIX = 'Twilight Lab P5 '
KEYS = [f'Grid {n}' for n in range(5)] + ['Detail']

def collection(name, index, override=None):
    result = {'binding_name':name, 'binding_type':'collection',
              'binding_collection_name':'form_buttons'}
    if override:
        result['binding_name_override'] = override
    return result

def dynamic_tile(base, index, x, y, w, h, art=False):
    wrapped = tile(base,index,x,y,w,h,'')
    button = wrapped[f'slot_{index}']['controls'][0]['press']
    for state in button['controls']:
        panel = next(iter(state.values()))
        parts = panel['controls']
        caption = parts[1]['caption']
        caption.update(text='#form_button_text', collection_index=index,
                       bindings=[collection('#form_button_text',index)],
                       font_size='small')
        if art:
            caption.update(anchored(0,22,w,10))
            caption['text_alignment']='center'
            parts.append({'art':{'type':'image', 'size':[20,20], 'offset':[0,-5],
                'anchor_from':'center','anchor_to':'center','layer':5,'collection_index':index,
                'bindings':[collection('#form_button_texture',index,'#texture'),
                            collection('#form_button_texture_file_system',index,'#texture_file_system'),
                            {'binding_type':'view','source_property_name':"(not ((#texture = '') or (#texture = 'loading')))",'target_property_name':'#visible'}]}})
    return wrapped

def scene(base, key):
    detail = key == 'Detail'
    n = 0 if detail else int(key[-1])
    body = text_control('body','#form_text',12,7,104,94 if detail else 22,True)
    body['body']['bindings']=[{'binding_name':'#form_text','binding_type':'global'}]
    slots=[]
    for i in range(n):
        slots.append(dynamic_tile(base,i,19+(i%2)*48,31+(i//2)*35,44,33,True))
    if detail:
        slots.extend([dynamic_tile(base,0,17,113,42,19),dynamic_tile(base,1,66,113,40,19)])
    else:
        slots.extend([dynamic_tile(base,n,17,113,25,19),dynamic_tile(base,n+1,81,113,25,19),
                      dynamic_tile(base,n+2,45,113,33,19)])
    return {'type':'panel','size':[142,148],'anchor_from':'center','anchor_to':'center',
            'controls':[{'book':{'type':'image','texture':PAGE,'size':[142,148],'layer':1}},
                        body,{'slots':{'type':'panel','size':['100%','100%'],'layer':3,'controls':slots}}]}

def transform(original):
    ui=copy.deepcopy(original)
    native=ui[NATIVE_KEY]
    if native['bindings'][1]['source_property_name']!=NATIVE_VISIBLE:
        raise ValueError('Expected P4 r2 native visibility definition')
    root=ui['dialog_lab_p4_root']
    base=root['controls'][0]['book_0']['controls'][-1]['slots']['controls'][0]['slot_0']
    if base['controls'][0]['press']['collection_index']!=0:
        raise ValueError('Expected P3 r2 indexed button')
    # Keep all P4 scenes and the one proven factory. Only extend routing.
    native['bindings'][1]['source_property_name']='('+NATIVE_VISIBLE+' and '+ ' and '.join(
        f"(not (#title_text = '{PREFIX}{key}'))" for key in KEYS)+')'
    mods=ui['long_form_scrolling_content']['modifications']
    for i,key in enumerate(KEYS):
        page=scene(base,key)
        page.update(visible=False,bindings=binding(f"(#title_text = '{PREFIX}{key}')"))
        root['controls'].append({f'dynamic_{i}':page})
        safe=scene(base,key)
        wrapper={'type':'panel','size':['100%',148],'visible':False,
                 'bindings':binding(f"(#title_text = '{PREFIX}Safe {key}')"),
                 'controls':[{'centered_book':safe}]}
        mods.append({'array_name':'controls','operation':'insert_front','value':[{f'dialog_lab_p5_safe_{i}':wrapper}]})
    return ui

def build(source, output):
    source,output=Path(source),Path(output)
    if source.resolve()==output.resolve():
        raise ValueError('Never overwrite the known-good source archive')
    if source.stat().st_size>2_000_000 or hashlib.sha256(source.read_bytes()).hexdigest()!=BASE_HASH:
        raise ValueError('Expected exact live-tested Phase 4 r2 ZIP (not r1 or a repacked archive)')
    with zipfile.ZipFile(source) as z:
        files={n:z.read(n) for n in z.namelist()}
    ui=transform(json.loads(files['ui/server_form.json']))
    files['ui/server_form.json']=json.dumps(ui,sort_keys=True).encode()
    manifest=json.loads(files.pop('manifest.json'))
    digest=hashlib.sha256(b''.join(k.encode()+v for k,v in sorted(files.items()))).hexdigest()
    manifest['header'].update(name='Dialog Lab P5',description='Phase 5 dynamic bindings; retains P4 r2',
        uuid=str(uuid.uuid5(uuid.NAMESPACE_URL,'dialog-lab-p5-header:'+digest)),version=[1,0,0])
    manifest['modules'][0].update(uuid=str(uuid.uuid5(uuid.NAMESPACE_URL,'dialog-lab-p5-module:'+digest)),version=[1,0,0])
    files['manifest.json']=json.dumps(manifest,sort_keys=True).encode()
    with zipfile.ZipFile(output,'w',zipfile.ZIP_DEFLATED) as z:
        for name,data in sorted(files.items()):
            info=zipfile.ZipInfo(name);info.compress_type=zipfile.ZIP_DEFLATED;z.writestr(info,data)
    return hashlib.sha256(output.read_bytes()).hexdigest()

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('source',type=Path)
    p.add_argument('--output',type=Path,default=Path('dialog-lab-p5.zip'))
    a=p.parse_args();print(build(a.source,a.output))
