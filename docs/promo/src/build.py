import sys; sys.path[:0]=['/tmp/promo/lib','/tmp/promo/straja']
from render import *; from brand import BRAND
R='/home/user/straja-mod/docs/promo/capture/raw/'
F=lambda *a,**k: feature_card(BRAND,*a,**k)
HERO=R+'st_01_hero.png'

BIG=" .bt{font-size:48px} .bd{font-size:34px;margin-top:16px}"
def boxes(items,cols=2,rows=2,extra=""):
    b="".join(f'<div class="box"><div class="bt">{a}</div><div class="bd">{c}</div></div>' for a,c in items)
    return f'<div class="grid" style="grid-template-columns:repeat({cols},1fr);grid-template-rows:repeat({rows},1fr);{extra}">{b}</div>'

# Crime loop diagram
steps=[("Crime","An unlawful kill or a citizen's report writes the incident and a wanted mark. No clerk needed."),
       ("Hunt","Bounties, dispatch calls and wanted posters that update themselves. Masks beat casual recognition."),
       ("Arrest","Patrol NPCs or human officers cuff the suspect. Downed players can surrender or give up."),
       ("Custody","Cells, sentences, prison work, trades between prisoners, bail anyone can pay, parole hearings."),]
flow="".join(f'<div class="box st"><div class="n">{i+1}</div><div class="bt">{a}</div><div class="bd">{c}</div></div>'+('<div class="arr">&#8594;</div>' if i<3 else '') for i,(a,c) in enumerate(steps))
crime=info_card(BRAND,"The law loop","From crime to cell, without an admin online",
  f'<div class="flow">{flow}</div>',
  ".flow{display:flex;align-items:stretch;gap:18px;height:100%} .st{flex:1;padding-top:96px} .arr{align-self:center;font-size:64px;color:var(--accent);font-weight:700}"
  " .bt{font-size:46px} .bd{font-size:31px} .n{position:absolute;top:24px;left:34px;width:56px;height:56px;border-radius:50%;background:var(--accent);color:var(--bg);font-family:'Space Grotesk';font-weight:700;font-size:34px;display:flex;align-items:center;justify-content:center}")

careers=info_card(BRAND,"Careers","Three ladders, announced wages, real coins",
  boxes([("Soldiers","Stagiar, Străjer, Sergent. Join through a 6-question exam at the Instructor, then patrol for an hourly wage."),
         ("Trades","Zilier, Meseriaș, Maistru. Civilians petition for a trade at the Receptionist and earn on work shifts."),
         ("Officers","Locotenent, Căpitan, Maior, Colonel. Promotions are written petitions the Comisar approves or refuses."),
         ("Wages in coins","Paid as physical coins on a 64:1 ladder: bronze, brass, silver, gold. Defaults use Ady's Decorations; any item works.")]),BIG)

dark=info_card(BRAND,"Roleplay depth","Corruption, forgery and disguises",
  boxes([("Bribes are items","A jailed prisoner offers coins to an officer. NPC officers accept by a fixed honesty trait; a witnessed bribe gets the officer relieved."),
         ("Corruption leaves a trail","Every pocketed bribe is logged. Any citizen can denounce a guard, and the ledger decides, not the accusation."),
         ("Papers, please","Registered documents carry serials. Forgers strike fakes on an anvil in 5 quality tiers; trained inspectors catch more of them."),
         ("Masks","A wanted player in a carved pumpkin or head sack walks past a patrol. Up close, or at a checkpoint, you still get caught.")]),BIG)

admin=info_card(BRAND,"For server owners","Built to run a real server",
  boxes([("Setup in 3 commands","/straja setup here, setup patrol, setup npcs. A checklist always shows what is left."),
         ("Tune it live","About 120 rules change in game with /straja policy set, no restart. Everything else lives in one TOML."),
         ("Audited","Every arrest, payment, promotion and admin action is written to an audit log. /straja backup snapshots the data."),
         ("Admin tools as items","NPC Wand, Patrol Wand, Survey Rod, Prison and Room Markers, NPC Cloner. Useless in a normal player's hands."),
         ("No scripting runtime","Native NeoForge. No KubeJS and no CustomNPCs needed; CustomNPCs hosts are supported if you use them."),
         ("Tested before release","Each release passes GameTests, dedicated-server boots and an RCON scenario suite on a real server.")],cols=3,rows=2)," .bt{font-size:42px} .bd{font-size:30px}")

cards=[
 ('01-title',title_card(BRAND,HERO)),
 ('02-officials',F(R+'st_02_officials.png',"A station staffed by NPCs","Receptionist, Instructor, Secretary, Armorer, Archivist and Comandant, with the Jailer by the cells. Each one is a desk players use.")),
 ('03-desk',F(R+'st_03_desk_civilian.png',"Right-click a desk, pick an action","Every official opens its own screen: labeled actions, tooltips and a yes/no page before anything costly. No commands to learn.",zoom=1.12,focus="50% 36%")),
 ('04-form',F(R+'st_04_form_incident.png',"Forms for anything you write","Citizens report incidents, file complaints and appeal fines in native form screens. In-game text is Romanian.",zoom=1.3,focus="50% 40%")),
 ('05-exam',F(R+'st_06_quiz_passed.png',"Pass the exam, join the force","Six questions at the Instructor, five to pass. New recruits become Stagiar with a kit and a signing bonus.",focus="center 70%")),
 ('06-patrol',F(R+'st_13_patrol_checkpoint.png',"Patrols that pay","On duty, wages accrue every minute in real coins. Walk the checkpoint loop; patrol NPCs keep their own posts.",focus="center 65%")),
 ('07-armorer',F(R+'st_10_armorer.png',"Gear by rank","The Armorer sells rank-gated equipment for coins or requisition points: batons, the Service Whip, cuffs and kits.",zoom=1.25,focus="50% 45%")),
 ('08-bounty',F(R+'st_15_bounty_post.png',"Post a bounty, raise the alarm","A bounty goes out to every player and opens an urgent dispatch call for the officers on duty.",focus="center 60%")),
 ('10-jailer',F(R+'st_21_jailer_desk.png',"The Jailer runs custody","Custody and sentence status, release files, and bail that any friend can pay for a prisoner.",focus="50% 40%")),
 ('11-crime',crime),
 ('12-army',F(R+'st_26_army.png',"Police and army","Military members enlist at the Comandant. Units schedule drills and sweeps; turnout raises readiness and pays service points.",zoom=1.25,focus="50% 55%")),
 ('13-emergency',F(R+'st_25_emergency.png',"Emergency mode","The Comisar declares an emergency: hazard pay doubles and every new patrol must run two full rounds.",focus="center 70%")),
 ('14-careers',careers),
 ('15-dark',dark),
 ('16-setup',F(R+'st_07_setup_checklist_complete.png',"Three commands to a working station","/straja setup walks you through it: commissioner, desk locations, patrol checkpoints, NPCs, cells and coins.",focus="center 80%")),
 ('17-admin',admin),
]
O2='/tmp/promo/straja/gallery/'
import shutil; shutil.rmtree(O2,ignore_errors=True)
only=sys.argv[1:]
J=[(*c,O2+f'gallery-{k}.png') for k,c in cards if not only or k in only]
B2=dict(BRAND,tagline='A law institution for roleplay servers that runs itself.',chips=["NeoForge 1.21.1","Forge 1.20.1","Police","Prison","Army"])
if not only: J.append((*header_banner(B2,HERO),O2+'banner.png'))
render_all(J)
from PIL import Image
import os
for f in sorted(os.listdir(O2)):
    p=O2+f
    if f.startswith('gallery') and f.endswith('.png') and os.path.getsize(p)>1_400_000:
        Image.open(p).convert('RGB').save(p[:-4]+'.jpg',quality=92); os.remove(p)
