src=open('/tmp/m2/pn3.py').read(); exec(src[:src.rindex("h=f'<meta")])
css=css.replace('width:2080px','width:1400px')+'''
.gl.up{left:0;right:0;top:auto;bottom:0;height:940px;border-radius:48px 48px 0 0;padding-top:16px;background:linear-gradient(#2b2c31,#141517);z-index:4}.gl.up .gr{margin-bottom:26px}
.sh .hd2{margin-bottom:22px}.tl .pic .c{position:relative}'''
def look(t,x,ic): return bg+f'<div class="wm"><h2>{t}</h2><h4>{ic}{x}</h4></div>'
keys='<div class="dim" style="background:#0007;z-index:3"></div>'+B[B.index('<div class="gl">'):].replace('<div class="gl">','<div class="gl up"><div class="gr"></div>',1)
L=g("x",24,"#e2e3e6")
h=f'<meta charset=utf8><style>{css}</style>'+ph('1. Pick what and how','u',sheet(1,1,'New, History and Calendar ask for your PIN.'))+ph('2. Closed','u',look('Updates are closed','Tap anywhere to enter your PIN',L))+ph('3. Tap, and the keys slide up','u',look('Updates are closed','',''  )+keys)+ph('4. With One tap instead','c',look('Calendar is closed','Tap anywhere to open',''))
open('/tmp/m2/pn4.html','w').write(h)
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch(); q=b.new_page(viewport=dict(width=1400,height=1300)); q.goto('file:///tmp/m2/pn4.html'); q.screenshot(path='/home/claude/beta79/keep-closed-with-pin.png',full_page=True); b.close()
