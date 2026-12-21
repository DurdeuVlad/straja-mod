"""HTML templates -> PNG via Playwright Chromium. Shared by every mod's promo kit."""
import base64, pathlib, json, sys
import subprocess
FONTS=pathlib.Path('/tmp/promo/fonts/local.css').read_text().replace("url(", "url(file:///tmp/promo/fonts/")

def uri(path):
    p=pathlib.Path(path); ext=p.suffix[1:].replace('jpg','jpeg')
    return f"data:image/{ext};base64,"+base64.b64encode(p.read_bytes()).decode()

BASE_CSS="""
*{margin:0;padding:0;box-sizing:border-box}
body{font-family:'Inter',sans-serif;color:var(--fg);background:var(--bg)}
.word{font-family:'Space Grotesk',sans-serif;font-weight:700;letter-spacing:-0.02em;line-height:.92}
.eyebrow{font-family:'Space Grotesk';font-weight:500;text-transform:uppercase;letter-spacing:.18em;color:var(--accent)}
.chip{display:inline-block;font-weight:600;border:2px solid var(--line);background:rgba(0,0,0,.35);color:var(--fg);border-radius:999px;padding:.3em .9em;margin-right:.45em}
.chip.hl{background:var(--accent);color:var(--bg);border-color:var(--accent)}
"""
def page(brand,body,w,h,extra_css=""):
    v=f"--bg:{brand['bg']};--fg:{brand['fg']};--accent:{brand['accent']};--muted:{brand['muted']};--line:{brand.get('line','rgba(255,255,255,.22)')}"
    return f"<!doctype html><html><head><meta charset=utf-8><style>{FONTS}:root{{{v}}}{BASE_CSS}html,body{{width:{w}px;height:{h}px;overflow:hidden}}{extra_css}</style></head><body>{body}</body></html>"

def chips(brand,scale=1):
    return "".join(f'<span class="chip{" hl" if i==0 else ""}">{c}</span>' for i,c in enumerate(brand['chips']))

def header_banner(brand,hero=None):
    W,H=1668,417
    heroimg=f'<div class="hero" style="background-image:url({uri(hero)})"></div>' if hero else ''
    css=f""".hero{{position:absolute;right:0;top:0;width:52%;height:100%;background-size:cover;background-position:{brand.get('banner_focus','center')};
      -webkit-mask-image:linear-gradient(90deg,transparent 0,#000 45%)}}
    .wrap{{position:absolute;left:64px;top:0;height:100%;display:flex;align-items:center;gap:44px}}
    .icon{{width:236px;height:236px;border-radius:28px;box-shadow:0 10px 40px rgba(0,0,0,.55);image-rendering:auto}}
    .eyebrow{{font-size:26px;margin-bottom:12px}} .word{{font-size:118px}} .tag{{font-size:30px;color:var(--muted);margin:18px 0 24px;max-width:780px}}
    .chip{{font-size:22px}} .bar{{position:absolute;left:0;bottom:0;width:100%;height:8px;background:var(--accent)}}"""
    body=f"""{heroimg}<div class="wrap"><img class="icon" src="{uri(brand['icon'])}"><div>
      <div class="eyebrow">{brand['eyebrow']}</div><div class="word">{brand['name']}</div>
      <div class="tag">{brand['tagline']}</div><div>{chips(brand)}</div></div></div><div class="bar"></div>"""
    return page(brand,body,W,H,css),W,H

def title_card(brand,hero):
    W,H=1920,1080
    css=f""".hero{{position:absolute;inset:0;background:url({uri(hero)}) center/cover}}
    .shade{{position:absolute;inset:0;background:linear-gradient(0deg,rgba(0,0,0,.82) 0,rgba(0,0,0,.35) 38%,transparent 60%)}}
    .wrap{{position:absolute;left:84px;bottom:84px;display:flex;align-items:flex-end;gap:40px}}
    .icon{{width:200px;height:200px;border-radius:24px;box-shadow:0 10px 40px rgba(0,0,0,.6)}}
    .eyebrow{{font-size:28px;margin-bottom:10px}} .word{{font-size:132px;text-shadow:0 4px 30px rgba(0,0,0,.5)}}
    .tag{{font-size:36px;margin:16px 0 22px;color:#fff;max-width:1200px}} .chip{{font-size:24px}}"""
    body=f"""<div class="hero"></div><div class="shade"></div><div class="wrap"><img class="icon" src="{uri(brand['icon'])}"><div>
      <div class="eyebrow">{brand['eyebrow']}</div><div class="word">{brand['name']}</div><div class="tag">{brand['tagline']}</div><div>{chips(brand)}</div></div></div>"""
    return page(brand,body,W,H,css),W,H

def feature_card(brand,shot,title,text,num=None,focus="center",labels=(),zoom=None):
    W,H=1920,1080; IH=890
    bgsize=f"{zoom*100:.0f}% auto" if zoom else "cover"
    css=f""".hero{{position:absolute;left:0;top:0;width:{W}px;height:{IH}px;background:url({uri(shot)}) {focus}/{bgsize} no-repeat}}
    .bar{{position:absolute;left:0;top:{IH}px;width:{W}px;height:{H-IH}px;background:var(--bg);border-top:6px solid var(--accent)}}
    .cap{{position:absolute;left:84px;right:430px;top:{IH+30}px}}
    .t{{font-family:'Space Grotesk';font-weight:700;font-size:56px;line-height:1.02;color:var(--fg)}} .d{{font-size:29px;color:var(--muted);margin-top:12px;line-height:1.3}}
    .mark{{position:absolute;right:84px;top:{IH+60}px;display:flex;align-items:center;gap:16px;font-family:'Space Grotesk';font-weight:700;font-size:30px;color:var(--fg)}}
    .mark img{{width:68px;height:68px;border-radius:12px}}
    .lbl{{position:absolute;transform:translateX(-50%);font-family:'Space Grotesk';font-weight:700;font-size:40px;color:var(--bg);background:var(--accent);padding:6px 22px;border-radius:999px;box-shadow:0 6px 20px rgba(0,0,0,.35)}}"""
    body=f"""<div class="hero"></div><div class="bar"></div><div class="cap"><div class="t">{title}</div><div class="d">{text}</div></div>
      <div class="mark"><img src="{uri(brand['icon'])}">{brand['short']}</div>"""
    body+="".join(f'<div class="lbl" style="left:{x}%;top:{y}%">{t}</div>' for x,y,t in labels)
    return page(brand,body,W,H,css),W,H

def strip(brand,label):
    W,H=1668,96
    css=""".s{position:absolute;inset:0;display:flex;align-items:center;gap:26px;padding-left:0}
    .blk{width:14px;height:100%;background:var(--accent)} .l{font-family:'Space Grotesk';font-weight:700;font-size:44px;letter-spacing:.06em;text-transform:uppercase}
    .line{flex:1;height:3px;background:var(--line);margin-right:40px}"""
    body=f'<div class="s"><div class="blk"></div><div class="l">{label}</div><div class="line"></div></div>'
    return page(brand,body,W,H,css),W,H

def render_all(jobs):
    """jobs: list of (html,w,h,outpath); rendered by node playwright."""
    spec=[]
    for i,(html,w,h,out) in enumerate(jobs):
        hp=pathlib.Path(f'/tmp/promo/_tmp{i}.html'); hp.write_text(html)
        pathlib.Path(out).parent.mkdir(parents=True,exist_ok=True)
        spec.append({"html":str(hp),"w":w,"h":h,"out":out})
    pathlib.Path('/tmp/promo/_jobs.json').write_text(json.dumps(spec))
    subprocess.run(["node","/tmp/promo/lib/shot.js","/tmp/promo/_jobs.json"],check=True)

def info_card(brand,eyebrow,title,inner,css_extra=""):
    """Diagram/infographic card, 1920x1080, same family as feature cards."""
    W,H=1920,1080
    css=""".top{position:absolute;left:96px;top:70px;right:96px}
    .eyebrow{font-size:26px} .h{font-family:'Space Grotesk';font-weight:700;font-size:72px;line-height:1.02;margin-top:10px}
    .inner{position:absolute;left:96px;right:96px;top:270px;bottom:150px}
    .foot{position:absolute;left:0;right:0;bottom:0;height:110px;border-top:6px solid var(--accent);display:flex;align-items:center;justify-content:flex-end;padding-right:84px;gap:16px;font-family:'Space Grotesk';font-weight:700;font-size:30px}
    .foot img{width:64px;height:64px;border-radius:12px}
    .grid{display:grid;gap:28px;height:100%}
    .box{background:rgba(255,255,255,.05);border:2px solid var(--line);border-radius:22px;padding:30px 34px;position:relative;overflow:hidden}
    .bt{font-family:'Space Grotesk';font-weight:700;font-size:40px} .bd{font-size:27px;color:var(--muted);line-height:1.35;margin-top:12px}
    code,.mono{font-family:'DejaVu Sans Mono',monospace}
    .pill{display:inline-block;font-family:'Space Grotesk';font-weight:700;font-size:26px;padding:4px 18px;border-radius:999px}
    """+css_extra
    body=f"""<div class="top"><div class="eyebrow">{eyebrow}</div><div class="h">{title}</div></div><div class="inner">{inner}</div>
      <div class="foot"><img src="{uri(brand['icon'])}">{brand['short']}</div>"""
    return page(brand,body,W,H,css),W,H
