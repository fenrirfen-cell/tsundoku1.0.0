from PIL import Image
S='/tmp/shotsn/phone/'
for a,b in(('u','n15_updates'),('h','n17_history'),('c','n18_calendar')):
    Image.open(S+b+'.png').convert('RGB').resize((640,1422),Image.LANCZOS).crop((0,0,640,1345)).save(f'/tmp/m2/uc_{a}.png')
I=dict(f="M10 18h4v-2h-4v2zM3 6v2h18V6H3zm3 7h12v-2H6v2z",d="M4 5h16v6H4zM4 13h16v6H4z",
e="M12 7c2.760 0 5 2.240 5 5 0 .65-.13 1.260-.36 1.830l2.920 2.920c1.510-1.260 2.700-2.890 3.430-4.750-1.730-4.390-6-7.500-11-7.500-1.400 0-2.740.25-3.980.7l2.160 2.160C10.740 7.130 11.350 7 12 7zM2 4.270l2.280 2.280.46.46C3.080 8.300 1.780 10.020 1 12c1.730 4.390 6 7.500 11 7.500 1.550 0 3.030-.3 4.380-.84l.42.42L19.730 22 21 20.730 3.270 3 2 4.270z",
x="M18 8h-1V6A5 5 0 0 0 7 6v2H6a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V10a2 2 0 0 0-2-2zM9 6a3 3 0 0 1 6 0v2H9z")
def s(k): 
    fill='none" stroke="#F5F6F8" stroke-width="1.900' if k=='d' else '#F5F6F8'
    return f'<svg width="28" height="28" viewBox="0 0 24 24" fill="{fill}"><path d="{I[k]}"/></svg>'
bk=[("Fog Harbor","2 new · Chapter 16",24),("Winter Vow","1 new · Chapter 27",150),("Paper Lanterns Online","3 new · Chapter 120",265),("Iron Orchard","1 new · Chapter 44",350),("The Ninth Bell","1 new · Chapter 9",205)]
def cards(top=335): return f'<div class="cs" style="top:{top}px"><h5>Today</h5>'+''.join(f'<div class="cd" style="background:linear-gradient(140deg,hsl({h} 22% 24%),hsl({h} 25% 13%))"><i style="background:linear-gradient(150deg,hsl({h} 50% 55%),hsl({(h+60)%360} 45% 22%))"></i><div><b>{t}</b><small>{c}</small></div></div>' for t,c,h in bk)+'</div>'
def ph(cap,img,b,isl=1): return f'<div class="col"><p>{cap}</p><div class="ph"><img src="uc_{img}.png">{b}<div class="is" style="background-image:url(uc_{img}.png)"></div></div></div>'
def closed(name,verb,under): 
    # everything under the three tabs is covered; the small line and the left button go away too
    return f'<div class="wipe"></div><div class="und">{under}</div><div class="nob"></div><div class="sub">Closed</div><div class="mid"><h2>{name} {verb} closed</h2><h4>Tap anywhere to open</h4></div>'
menu='<div class="wipe" style="top:334px"></div>'+cards()+'<div class="dim"></div><div class="mn"><div>'+s('f')+'<b>Filter</b></div><div>'+s('d')+'<b>Show day by day</b></div><hr><div>'+s('e')+'<b>Keep closed</b><span class="sw"></span></div><div>'+s('x')+'<b>Close now</b></div></div>'
css='''*{box-sizing:border-box;margin:0}body{background:#2b2c31;font-family:Roboto,Arial,sans-serif;color:#F5F6F8;width:1400px;padding:30px 40px;display:flex;flex-wrap:wrap;gap:34px 40px}.col p{font-size:32px;font-weight:700;margin:4px 8px 18px}.ph{width:640px;height:1345px;border-radius:50px;overflow:hidden;position:relative;background:#0A0A0B}.ph>img{display:block}
.wipe{position:absolute;left:0;right:0;top:251px;bottom:0;background:#0A0A0B}.und{position:absolute;left:0;right:0;top:251px;bottom:0;overflow:hidden;filter:blur(24px);opacity:.6}.und img{position:absolute;top:-251px;left:0}
.nob{position:absolute;left:8px;top:88px;width:100px;height:84px;background:#0A0A0B}.sub{position:absolute;left:180px;width:280px;top:134px;height:30px;background:#0A0A0B;text-align:center;font-size:19px;color:#b4b5ba;line-height:30px}
.mid{position:absolute;top:590px;left:0;right:0;text-align:center;text-shadow:0 2px 18px #000}.mid h2{font-size:42px}.mid h4{font-size:23px;font-weight:400;color:#d5d6da;margin-top:12px}
.cs{position:absolute;left:19px;right:19px}h5{font-size:27px;margin:12px 8px 18px}.cd{height:150px;border-radius:28px;border:1.5px solid #ffffff2e;margin-bottom:16px;display:flex;align-items:center;gap:20px;padding:0 16px}.cd i{width:84px;height:118px;border-radius:14px}.cd b{font-size:25px}.cd small{display:block;font-size:20px;color:#d5d6da;margin-top:7px}
.dim{position:absolute;inset:0;background:#0005}.mn{position:absolute;right:19px;top:170px;width:392px;border-radius:30px;background:#1D1E21;border:1.5px solid #ffffff2a;padding:12px 0;box-shadow:0 16px 40px #000a}.mn div{display:flex;align-items:center;gap:24px;height:74px;padding:0 24px}.mn b{font-size:24px;font-weight:500;flex:1}.mn hr{border:0;height:1.5px;background:#ffffff1c;margin:6px 0}
.sw{width:60px;height:36px;border-radius:18px;background:#F5F6F8;position:relative}.sw:after{content:"";position:absolute;right:4px;top:4px;width:28px;height:28px;border-radius:14px;background:#19191B}
.is{position:absolute;left:19px;top:1222px;width:602px;height:112px;border-radius:56px;background-position:-19px -1222px}'''
h=f'<meta charset=utf8><style>{css}</style>'+ph('1. The ⋯ menu','u',menu)+ph('2. New, when closed','u',closed('Updates','are',cards(80)))+ph('3. History, when closed','h',closed('History','is',cards(80)))+ph('4. Calendar, when closed','c',closed('Calendar','is','<img src="uc_c.png">'))
open('/tmp/m2/uc.html','w').write(h)
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch(); g=b.new_page(viewport=dict(width=1400,height=1300)); g.goto('file:///tmp/m2/uc.html'); g.screenshot(path='/home/claude/beta79/updates-closed.png',full_page=True); b.close()
