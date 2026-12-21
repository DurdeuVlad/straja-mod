"""Tiny pixel-art toolkit: paint material ids, then auto outline + top-left light shading."""
from PIL import Image
RAMPS = {  # outline, dark, mid, light, highlight
 'bronze': ['#33160a','#6b3318','#9c5328','#c97a43','#edae78'],
 'coingold': ['#6b3d00','#c07d0a','#f0b81e','#ffd94a','#fff8c0'],
 'silver': ['#2c3038','#68707e','#9aa3b1','#c9d0da','#f5f8fc'],
 'steel':  ['#25262d','#4a4e59','#767c89','#a7adb8','#dde1e7'],
 'dsteel': ['#1b1c21','#33353d','#4d505a','#6b6f7a','#8d929c'],
 'wood':   ['#3a230f','#5c3a1b','#87582a','#ad7a3d','#cf9c58'],
 'dwood':  ['#24160b','#3b2613','#55381d','#71502b','#8c683c'],
 'paper':  ['#5e5038','#b3a27c','#d7c9a2','#ece2c3','#fbf6e6'],
 'white':  ['#4d4f57','#a9adb7','#d2d5dc','#eceef2','#ffffff'],
 'red':    ['#3e0c0c','#6f1414','#a12121','#cc3a30','#ec6a52'],
 'gold':   ['#4a3006','#83570f','#bb861b','#e2b738','#fff08a'],
 'navy':   ['#10142b','#1d2850','#2e4180','#4661aa','#7690d4'],
 'green':  ['#10261a','#1c4029','#2c5e3a','#447f52','#6ea876'],
 'burlap': ['#3a2b17','#655032','#8b7047','#ad9160','#ccb07e'],
 'rope':   ['#3f2a12','#6e4b22','#9c7038','#c29550','#e0b977'],
 'leather':['#140f0c','#241b16','#382a21','#4e3b2e','#6a5240'],
 'black':  ['#0e0e12','#1c1c22','#2c2c35','#3e3e4a','#56566a'],
 'purple': ['#24103a','#43206b','#6a35a3','#9558d0','#c494f2'],
 'cyan':   ['#0b343a','#136168','#1e979c','#4fd0c9','#b3fff4'],
 'manila': ['#4f3a17','#9a7a3c','#c9a45a','#e2c27a','#f4dea0'],
 'pink':   ['#4a1c26','#9a4558','#d47288','#ec9cad','#ffd0da'],
 'blueink':['#0f1e3c','#1e3a78','#2f58b0','#5683d8','#9ab8f2'],
 'brass':  ['#3d2a08','#7a5612','#b08420','#d8ad3c','#f6dc84'],
}
def hexrgb(h): h=h.lstrip('#'); return tuple(int(h[i:i+2],16) for i in (0,2,4))+(255,)
class S:
    def __init__(s, n=16): s.n=n; s.m=[[None]*n for _ in range(n)]; s.ov={}; s.noshade=set(); s.soft=True
    def p(s,x,y,mat):
        if 0<=x<s.n and 0<=y<s.n: s.m[y][x]=mat
    def rect(s,x0,y0,x1,y1,mat):
        for y in range(y0,y1+1):
            for x in range(x0,x1+1): s.p(x,y,mat)
    def line(s,x0,y0,x1,y1,mat,w=1):
        n=max(abs(x1-x0),abs(y1-y0)) or 1
        for i in range(n+1):
            x=round(x0+(x1-x0)*i/n); y=round(y0+(y1-y0)*i/n)
            for dx in range(w):
                for dy in range(w): s.p(x+dx,y+dy,mat)
    def diag(s,x0,y0,x1,mat,w=3):
        """band going up-right from (x0,y0) to column x1, w pixels thick measured on x+y"""
        for i in range(x1-x0+1):
            x=x0+i; y=y0-i
            for k in range(w):
                s.p(x+k//2, y+(k+1)//2, mat)
    def disc(s,cx,cy,r,mat,ring=None):
        for y in range(s.n):
            for x in range(s.n):
                d=((x-cx)**2+(y-cy)**2)**.5
                if d<=r and (ring is None or d>=ring): s.p(x,y,mat)
    def rows(s,x0,y0,rows,key):
        """rows: list of strings; key maps char->material; '.' skip"""
        for j,r in enumerate(rows):
            for i,c in enumerate(r):
                if c!='.' and c!=' ': s.p(x0+i,y0+j,key[c] if key[c]!='_' else None)
    def c(s,x,y,col):  # explicit colour override: (mat,shade) or hex
        s.ov[(x,y)]=col
    def render(s, outline=True):
        n=s.n; img=Image.new('RGBA',(n,n),(0,0,0,0)); m=s.m
        def mat(x,y): return m[y][x] if 0<=x<n and 0<=y<n else None
        edge=set()
        if outline:
            for y in range(n):
                for x in range(n):
                    if m[y][x] is not None and any(mat(x+dx,y+dy) is None for dx,dy in ((1,0),(-1,0),(0,1),(0,-1))): edge.add((x,y))
        def diff(x,y,k): return mat(x,y)!=k or (x,y) in edge
        for y in range(n):
            for x in range(n):
                k=m[y][x]
                if k is None: continue
                r=RAMPS[k]
                if (x,y) in edge:
                    lr = mat(x+1,y) is None or mat(x,y+1) is None
                    ul = mat(x-1,y) is None or mat(x,y-1) is None
                    col = r[1] if (ul and not lr and s.soft) else r[0]
                elif (x,y) in s.noshade: col=r[2]
                else:
                    up=diff(x,y-1,k); lf=diff(x-1,y,k); dn=diff(x,y+1,k); rt=diff(x+1,y,k)
                    if (up or lf) and not (dn or rt): col=r[3]
                    elif (dn or rt) and not (up or lf): col=r[1]
                    else: col=r[2]
                img.putpixel((x,y),hexrgb(col))
        for (x,y),col in s.ov.items():
            if col is None: img.putpixel((x,y),(0,0,0,0)); continue
            if isinstance(col,tuple): col=RAMPS[col[0]][col[1]]
            img.putpixel((x,y),hexrgb(col))
        return img
def sheet(items, path, scale=8, cols=6):
    from PIL import ImageDraw
    cw=16*scale+24; ch=16*scale+40
    W=Image.new('RGB',(cols*cw,((len(items)+cols-1)//cols)*ch),(139,139,139)); d=ImageDraw.Draw(W)
    for k,(name,img) in enumerate(items):
        x,y=(k%cols)*cw,(k//cols)*ch
        big=img.resize((16*scale,16*scale),Image.NEAREST); W.paste(big,(x+12,y+4),big)
        d.text((x+12,y+16*scale+8),name,fill='black')
    W.save(path)
def hotbar(items,path,scale=4):
    """vanilla-like slot strip at given gui scale"""
    from PIL import ImageDraw
    n=len(items); s=18*scale
    W=Image.new('RGB',(n*s+8,s+8),(198,198,198)); d=ImageDraw.Draw(W)
    for k,(name,img) in enumerate(items):
        x=4+k*s; d.rectangle([x,4,x+s-1,4+s-1],fill=(139,139,139))
        d.line([x,4,x+s-1,4],fill=(55,55,55),width=scale); d.line([x,4,x,4+s-1],fill=(55,55,55),width=scale)
        d.line([x,4+s-1,x+s-1,4+s-1],fill=(255,255,255),width=scale); d.line([x+s-1,4,x+s-1,4+s-1],fill=(255,255,255),width=scale)
        big=img.resize((16*scale,16*scale),Image.NEAREST); W.paste(big,(x+scale,4+scale),big)
    W.save(path)
