s=open("v5.py").read(); exec(s[:s.index("D=[(3")])
css+='''.strip{display:flex;will-change:transform}.col{flex:none;width:620px}.col .li{padding:0 26px 15px 22px}.dots{display:flex;justify-content:center;gap:9px;height:8px;margin-top:3px}.dots i{width:8px;height:8px;border-radius:4px;background:#ffffff3d}.fg{position:absolute;width:74px;height:74px;border-radius:50%;background:#ffffff4d;border:3px solid #ffffffb0;z-index:9;opacity:0}'''
E1=[(3,"Ch. 22",W_,"3h",0),(5,"Ch. 204",N_,"5h",1),(6,"Ch. 32",W_,"8h",0),(1,"Ch. 9",W_,"11h",0)]
E2=[(7,"Ch. 13",N_,"14h",0),(0,"Ch. 121",W_,"16h",1),(8,"Ch. 10",N_,"18h",0),(4,"Ch. 141",W_,"21h",0)]
E3=[(2,"Ch. 48",N_,"1d",0),(3,"Ch. 21",W_,"1d",0),(6,"Ch. 31",W_,"1d",0),(5,"Ch. 203",N_,"2d",1)]
col=lambda l:'<div class="col">'+''.join(li(*x) for x in l)+'</div>'
ph=head("Home")+f'<div style="position:absolute;top:166px;left:0;right:0">{chips}'+R("Just updated","All my sources")+f'<div style="overflow:hidden"><div class="strip" id="s">{col(E1)}{col(E2)}{col(E3)}</div></div><div class="dots" id="d"><i></i><i></i><i></i></div>'+R("Popular","Weeb Central").replace('margin:26px','margin:12px')+'<div style="display:flex;gap:14px;padding:0 20px">'+''.join(cv(i,N[i],172,246) for i in (0,2,4,8))+'</div></div><div style="position:absolute;left:0;right:0;bottom:0;height:200px;background:linear-gradient(#0A0A0B00,#0A0A0B 80%)"></div>'+isl("Home")+'<div class="fg" id="f"></div>'
open('v7.html','w').write(f'<meta charset=utf8><style>{css}body{{width:620px;padding:0;background:#0A0A0B}}.p{{border-radius:0}}</style><div class="p">{ph}</div>')
import os,shutil
shutil.rmtree('fr',ignore_errors=True); os.makedirs('fr')
W0=620; ease=lambda t:1-(1-t)**3
def state(t):  # seconds -> (offset, finger x or None)
    for t0,a,b in ((.9,0,1),(2.7,1,2),(4.5,2,1),(5.6,1,0)):
        d=t-t0; dirn=1 if b>a else -1
        if d<0: return a*W0,None
        if d<.38:
            u=d/.38; drag=230*u; return a*W0+dirn*drag,(430-drag if dirn>0 else 160+drag)
        if d<1.0: return a*W0+dirn*(230+(W0-230)*ease((d-.38)/.62)),None
        last=b
    return 0,None
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox']); g=b.new_page(viewport={'width':620,'height':1344}); g.goto('file:///tmp/drop/v7.html')
    for n in range(int(7*20)):
        o,x=state(n/20); g.evaluate("([o,x])=>{s.style.transform=`translateX(${-o}px)`;[...d.children].forEach((q,i)=>{const k=Math.max(0,1-Math.abs(o/620-i));q.style.width=(8+14*k)+'px';q.style.background=k>.5?'#FF5C63':'#ffffff3d'});f.style.opacity=x===null?0:1;if(x!==null){f.style.left=x+'px';f.style.top='590px'}}",[o,x]); g.screenshot(path=f'fr/{n:03d}.png')
    b.close()
