from PIL import Image
src=open('/tmp/m2/d.py').read(); pre=src.split("p1=h(")[0]; exec(pre)
im=Image.open('/mnt/user-data/uploads/6c16b25d-image.jpg').convert('RGB'); k_=620/im.width
im=im.resize((620,round(im.height*k_)),Image.LANCZOS)
im.crop((0,0,620,178)).save('hh.png'); im.crop((18,735,602,841)).save('hi.png')
for n,x in enumerate((18,217,415)): im.crop((x,260,x+187,518)).save(f'r{n}.png')
css=css.replace('</style>','''.src{color:#FF5C63;font-size:19px;font-weight:600;margin:16px 0 -10px 24px}.hd2{position:absolute;top:44px;left:0}.hi{position:absolute;left:18px;bottom:16px;border-radius:53px}.ed{margin:14px 24px 0;height:64px;border-radius:36px;border:1.5px solid #ffffff2e;background:#19191B;display:flex;align-items:center;justify-content:center;font-size:23px;font-weight:700}
.dim{position:absolute;inset:0;background:#000a}.sh{position:absolute;left:0;right:0;bottom:0;top:120px;background:#1D1E21;border-radius:44px 44px 0 0;padding:20px 26px}.gr{width:64px;height:6px;border-radius:3px;background:#ffffff40;margin:0 auto 20px}.sh h2{font-size:32px;margin-bottom:4px}.sh h3{font-size:19px;color:#b4b5ba;font-weight:600;margin:24px 0 10px}
.r{display:flex;align-items:center;gap:18px;min-height:84px;background:#28292d;border-radius:22px;padding:10px 18px;margin-bottom:10px}.r div{flex:1}.r b{display:block;font-size:23px}.r small{font-size:18px;color:#b4b5ba}.r .g{font-size:28px;color:#b4b5ba}.r .m{width:44px;height:44px;border-radius:22px;border:2px solid #ffffff55;display:flex;align-items:center;justify-content:center;font-size:28px;line-height:1}
.sw{width:74px;height:42px;border-radius:21px;background:#ffffff22;position:relative}.sw::after{content:"";position:absolute;width:32px;height:32px;border-radius:16px;background:#b4b5ba;left:5px;top:5px}.sw.y{background:#F5F6F8}.sw.y::after{background:#17171A;left:37px}
.seg{display:flex;gap:10px}.seg span{flex:1;height:64px;border-radius:32px;background:#28292d;display:flex;align-items:center;justify-content:center;font-size:21px;font-weight:600}.seg .y{border:2.5px solid #FF5C63;color:#FF5C63}.done{position:absolute;left:26px;right:26px;bottom:30px;height:76px;border-radius:38px;background:#F5F6F8;color:#17171A;font-size:24px;font-weight:700;display:flex;align-items:center;justify-content:center}</style>''')
def S(s): return f'<div class="src">{s}</div>'
def rb(n,t): return f'<div class="bk"><div class="cv" style="width:167px;height:178px;border-radius:20px"><img src="r{n}.png" style="width:167px;display:block"></div><b>{t}</b></div>'
def home(b): return f'<div style="position:absolute;top:222px;left:0;right:0">{b}</div><img class="hd2" src="hh.png"><div class="fade"></div><img class="hi" src="hi.png">'
top=S("Weeb Central")+h("Popular")+'<div class="row">'+rb(0,"One Piece")+rb(1,"Blue Lock")+rb(2,"Overgeared")+'</div>'
h1=S("Weeb Central")+h("Just updated")+'<div class="row">'+card(0,lib=True)+card(1)+'</div><div class="band">'+top+'</div><div class="ed">Edit rows</div>'
def r(t,s,e,g='<span class="g">≡</span>'): return f'<div class="r">{g}<div><b>{t}</b><small>{s}</small></div>{e}</div>'
m='<span class="m">−</span>'; y='<span class="sw y"></span>'; n='<span class="sw"></span>'; go='<span class="g">›</span>'
def sheet(b,d="Done"): return home(top)+f'<div class="dim"></div><div class="sh"><div class="gr"></div>{b}<div class="done">{d}</div></div>'
s1='<h2>Edit rows</h2><h3>On your Home. Drag to move</h3>'+r("Just updated","Weeb Central · Big cards",m)+r("Popular","Weeb Central · Covers",m)+r("Popular","BatCave · Covers",m)+'<h3>Add from a source</h3>'+r("Weeb Central","2 of 7 rows on",go,'')+r("BatCave","1 row on",go,'')
s2='<h2>‹ &nbsp;Weeb Central</h2><h3>Turn on what you want on Home</h3>'+''.join(r(t,s,y if on else n,'') for t,s,on in (("Just updated","Big cards",1),("Popular","Covers",1),("Most followed","Covers",0),("New here","Covers",0),("Has an anime","Covers",0)))+'<h3>How “Just updated” looks</h3><div class="seg"><span class="y">Big cards</span><span>Covers</span></div>'
open('e.html','w').write(css+ph("Home: only rows you picked",home(h1))+ph("Edit rows",sheet(s1))+ph("Pick rows from a source",sheet(s2)))
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch(); g=b.new_page(viewport={'width':2004,'height':1272}); g.goto('file:///tmp/m2/e.html'); g.screenshot(path='/home/claude/beta79/home-edit-rows.png'); b.close()
