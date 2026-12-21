import json,sys,os
from PIL import Image
W,H=1920,1080
def pct(tok):
    return {'center':.5,'left':0,'top':0,'right':1,'bottom':1}.get(tok) if not tok.endswith('%') else float(tok[:-1])/100
def parse(f):
    t=f.split()
    if len(t)==1: t=t+['center']
    a,b=t
    if a in('top','bottom') or b in('left','right'): a,b=b,a
    return pct(a),pct(b)
def frame(src,focus='center',zoom=None):
    im=Image.open(src).convert('RGB'); w,h=im.size
    if w/h>16/9+0.02 and not zoom: return im
    s=max(W/w,H/h) if not zoom else max(zoom*W/w, H/h)
    nw,nh=round(w*s),round(h*s); im=im.resize((nw,nh),Image.LANCZOS)
    fx,fy=parse(focus or 'center')
    x=round((nw-W)*fx); y=round((nh-H)*fy)
    return im.crop((x,y,x+W,y+H))
if __name__=='__main__':
    spec=json.load(open(sys.argv[1])); out=sys.argv[2]; os.makedirs(out,exist_ok=True)
    for c in spec:
        if c['kind']!='FEATURE': continue
        frame(c['shot'],c['focus'],c['zoom']).save(f"{out}/{c['key']}.jpg",quality=92)
