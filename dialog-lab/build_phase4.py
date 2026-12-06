#!/usr/bin/env python3
"""Build P4 from the live-tested P3 r2 pack without changing its controls."""
import argparse, copy, hashlib, json, uuid, zipfile
from pathlib import Path

PREFIX = 'Twilight Lab P4 '
NAMES = ('Tomato','Cornbread','Fried Rice','Carrot Cake','Apple Pie','Pizza','Spring Salad','Tomato Soup')
EXTRA = ('cnk:item/apple_pie','cnk:item/pizza','cnk:item/spring_salad','cnk:item/tomato_soup')
PAGE = 'textures/dialog_lab_p2/page'


def title(key, framed=False):
    return PREFIX + ('Safe ' if framed else '') + key


def binding(expr):
    return [{'binding_name':'#title_text','binding_type':'global'},
            {'binding_type':'view','source_property_name':expr,'target_property_name':'#visible'}]


def anchored(x,y,w,h):
    return {'size':[w,h],'anchor_from':'top_left','anchor_to':'top_left','offset':[x,y]}


def text_control(name, text, x, y, w, h, small=False):
    return {name:{'type':'label','text':text,'color':[0.29,0.20,0.13],'shadow':False,
                  'font_size':'small' if small else 'normal','text_alignment':'center',
                  **anchored(x,y,w,h),'layer':4}}


def icon(i):
    return f'textures/dialog_lab_p3/icon{i}' if i<4 else f'textures/dialog_lab_p4/icon{i}'


def tile(base, index, x,y,w,h, caption, sprite=None):
    slot=copy.deepcopy(base)
    slot.update(anchored(x,y,w,h))
    button=slot['controls'][0]['press']
    button['collection_index']=index
    # Preserve all r2 mappings, collection_details, collection_panel and state routing.
    for state in button['controls']:
        name, panel=next(iter(state.items()))
        parts=[{'base':{'type':'image','texture':'textures/ui/white_background',
                       'size':['100%','100%'],'layer':1,
                       'color':{'idle':[0.85,0.78,0.63],'hover':[0.95,0.87,0.65],'pressed':[0.66,0.57,0.41]}[name]}}]
        if sprite is not None:
            parts.append({'art':{'type':'image','texture':icon(sprite),'size':[23,23],
                         'anchor_from':'center','anchor_to':'center','offset':[0,0],'layer':5}})
        else:
            parts.append({'caption':{'type':'label','text':caption,'color':[0.29,0.20,0.13],
                          'shadow':False,'font_size':'small','anchor_from':'center','anchor_to':'center','layer':6}})
        panel['controls']=parts
    return {f'slot_{index}':slot}


def scene(base, key):
    page={'type':'panel','size':[142,148],'anchor_from':'center','anchor_to':'center',
          'controls':[{'book':{'type':'image','texture':PAGE,'size':[142,148],'layer':1}}]}
    controls=page['controls']
    slots=[]
    if key.startswith('Page '):
        p=int(key[-1])-1
        controls.append(text_control('heading','The Craft of Cooking',12,9,100,12,True))
        controls.append(text_control('page_number',f'{p+1} / 2',38,101,48,10,True))
        for i in range(4):
            slots.append(tile(base,i,21+(i%2)*47,26+(i//2)*36,36,31,'',p*4+i))
        slots.extend([tile(base,4,17,113,25,19,'<'),tile(base,5,81,113,25,19,'>'),tile(base,6,45,113,33,19,'Done')])
    else:
        i=int(key.split()[-1])
        controls.append(text_control('heading',NAMES[i],12,10,100,13,True))
        controls.append({'recipe_art':{'type':'image','texture':icon(i),**anchored(44,29,36,36),'layer':3}})
        controls.append(text_control('detail','Recipe preview',12,72,100,12,True))
        controls.append(text_control('note','Ingredients not loaded',12,88,100,12,True))
        slots.extend([tile(base,0,17,113,42,19,'Back'),tile(base,1,66,113,40,19,'Done')])
    controls.append({'slots':{'type':'panel','size':['100%','100%'],'layer':3,'controls':slots}})
    return page


def build(r2, source, output):
    with zipfile.ZipFile(r2) as z:
        files={n:z.read(n) for n in z.namelist()}
    ui=json.loads(files['ui/server_form.json'])
    mods=ui['long_form_scrolling_content']['modifications']
    book=next(m['value'][0]['dialog_lab_p3_book'] for m in mods if 'dialog_lab_p3_book' in m['value'][0])
    assert book['controls'][1]['heading']['text']=='Recipe test r2', 'Use verified P3 r2'
    base=book['controls'][2]['slots']['controls'][0]['slot_0']
    assert base['type']=='collection_panel' and base['controls'][0]['press']['collection_index']==0
    keys=['Page 1','Page 2']+[f'Detail {i}' for i in range(len(NAMES))]
    # The separate factory is an additive, fixed-control test, not a replacement of the original factory.
    # Native long forms are suppressed ONLY for the ten exact frameless titles. Safe titles retain vanilla.
    expr='('+' and '.join(f"(not (#title_text = '{title(k)}'))" for k in keys)+')'
    ui['long_form']={'modifications':[{'array_name':'bindings','operation':'insert_back','value':binding(expr)}]}
    ui['main_screen_content']={'modifications':[{'array_name':'controls','operation':'insert_back','value':[
        {'dialog_lab_p4_factory':{'type':'panel','factory':{'name':'server_form_factory','control_ids':{'long_form':'@server_form.dialog_lab_p4_root'}}}}]}]}
    root={'type':'panel','size':[142,148],'anchor_from':'center','anchor_to':'center','controls':[]}
    for i,k in enumerate(keys):
        p=scene(base,k)
        p.update(visible=False,bindings=binding(f"(#title_text = '{title(k)}')"))
        root['controls'].append({f'book_{i}':p})
        safe=scene(base,k)
        wrapper={'type':'panel','size':['100%',148],'visible':False,
                 'bindings':binding(f"(#title_text = '{title(k,True)}')"),'controls':[{'centered_book':safe}]}
        mods.append({'array_name':'controls','operation':'insert_front','value':[{f'dialog_lab_p4_safe_{i}':wrapper}]})
    ui['dialog_lab_p4_root']=root
    with zipfile.ZipFile(source) as z:
        sprites=json.loads(z.read('twilight/dialog-glyphs.json'))['sprites']
        for i,key in enumerate(EXTRA,4):
            name=sprites[key]
            if not name.startswith('textures/twilight/dialog/s') or not name.rsplit('/',1)[-1][1:].isdigit(): raise ValueError('Invalid sprite reference')
            entry=z.getinfo(name+'.png')
            if entry.file_size>1_000_000: raise ValueError('Oversized sprite')
            data=z.read(entry)
            if not data.startswith(b'\x89PNG\r\n\x1a\n'): raise ValueError('Not PNG')
            files[icon(i)+'.png']=data
    files['ui/server_form.json']=json.dumps(ui,sort_keys=True).encode()
    manifest=json.loads(files.pop('manifest.json'))
    digest=hashlib.sha256(b''.join(k.encode()+v for k,v in sorted(files.items()))).hexdigest()
    manifest['header'].update(name='Dialog Lab P4',description='Phase 4 cookbook prototype; includes P3 r2',uuid=str(uuid.uuid5(uuid.NAMESPACE_URL,'dialog-lab-p4-header:'+digest)),version=[1,0,0])
    manifest['modules'][0].update(uuid=str(uuid.uuid5(uuid.NAMESPACE_URL,'dialog-lab-p4-module:'+digest)),version=[1,0,0])
    files['manifest.json']=json.dumps(manifest,sort_keys=True).encode()
    with zipfile.ZipFile(output,'w',zipfile.ZIP_DEFLATED) as z:
        for name,data in sorted(files.items()):
            info=zipfile.ZipInfo(name);info.compress_type=zipfile.ZIP_DEFLATED;z.writestr(info,data)
    return digest

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('r2',type=Path);p.add_argument('source',type=Path);p.add_argument('--output',type=Path,default=Path('dialog-lab-p4.zip'));a=p.parse_args();print(build(a.r2,a.source,a.output))
