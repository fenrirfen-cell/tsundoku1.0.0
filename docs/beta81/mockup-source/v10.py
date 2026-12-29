s=open('v9.py').read(); exec(s[:s.index("chk=tabs")])
W,A,M,G=S1[0],S1[1],S1[2],S1[3]
css+='''body{width:620px!important;display:block!important;padding:0!important;background:#0A0A0B!important}.lb{font-size:22px;font-weight:700;padding:22px 22px 0}.s{position:relative;height:104px;overflow:hidden}.s .tab{position:absolute;top:30px;margin:0!important}.clip{position:absolute;left:92px;right:0;top:0;bottom:0;overflow:hidden}.fg{position:absolute;width:44px;height:44px;border-radius:50%;background:#ffffff4d;border:3px solid #ffffffb0;z-index:9;opacity:0}.fade{position:absolute;left:88px;top:20px;width:34px;height:76px;background:linear-gradient(90deg,#0A0A0B,#0A0A0B00);opacity:0}'''
def t(x,i): return tb(x).replace('class="tab "',f'class="tab" id="{i}"')
H=hm.replace('margin-left:20px','left:20px;z-index:3')
html=f'<div class="lb">Now</div><div class="s">{H}<div class="clip">{t(A,"a1")}{t(M,"m1")}{t(W,"w1")}</div><div class="fg" id="f1"></div></div><div class="lb">Beta 81</div><div class="s">{H}{t(A,"a2")}{t(M,"m2")}{t(W,"w2")}<div class="fg" id="f2"></div></div><div style="height:16px"></div>'
open('v10.html','w').write(f'<meta charset=utf8><style>{css}</style>{html}')
import os,shutil; shutil.rmtree('fr',ignore_errors=True); os.makedirs('fr')
from playwright.sync_api import sync_playwright
ease=lambda x:x*x*(3-2*x); cl=lambda x:max(0,min(1,x))
with sync_playwright() as p:
    b=p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox']); g=b.new_page(viewport={'width':620,'height':330}); g.goto('file:///tmp/drop/v10.html')
    wa,ww=g.evaluate("[a2.offsetWidth,w2.offsetWidth]"); L=101; g0=11; xw=L+wa+g0; xm=xw+ww+g0
    for n in range(100):
        k=n/20; lift=cl((k-.5)/.2)*(1-cl((k-3.4)/.25)); d=ease(cl((k-.8)/1.2)); fx=xw-d*(xw-L+70)
        back=ease(cl((k-3.4)/.35)); now=fx+(xw-fx)*back
        hold=max(L,fx); sw=ease(cl((xw-fx-70)/50)) ; ax=L+(ww+g0)*sw; new=hold+(L-hold)*back
        g.evaluate("""([L,xm,now,ax,nw,lift,fx])=>{const st=(e,x,l)=>{e.style.left=x+'px';e.style.transform=`translateY(${-7*l}px) scale(${1+.06*l})`;e.style.borderColor=l>.3?'#fff':'#ffffff24';e.style.background=l>.3?'#2C2D33':'#17171a';e.style.zIndex=l>.1?5:1};
        st(a1,L-92,0);st(m1,xm-92,0);st(w1,now-92,lift);st(a2,ax,0);st(m2,xm,0);st(w2,nw,lift);
        for(const f of [f1,f2]){f.style.opacity=lift;f.style.top='44px';f.style.left=(fx+90)+'px'}}""",[L,xm,now,ax,new,lift,fx]); g.screenshot(path=f'fr/{n:03d}.png')
    b.close()
