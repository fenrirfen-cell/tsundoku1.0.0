src=open('/tmp/m2/e.py').read(); pre=src.split("s1='<h2>")[0]; exec(pre)
from PIL import Image
im=Image.open('/mnt/user-data/uploads/6c16b25d-image.jpg').convert('RGB'); im=im.resize((620,round(im.height*620/im.width)),Image.LANCZOS)
im.crop((0,0,620,90)).save('ht.png')
css=css.replace('</style>','''.tp{position:absolute;top:44px;left:0}.ti{position:absolute;top:50px;left:210px;width:200px;height:80px;background:#0A0A0B;text-align:center;font-size:33px;font-weight:700}.ti small{display:block;font-size:18px;color:#b4b5ba;font-weight:500}
.cs{position:absolute;top:140px;left:18px;display:flex;gap:12px;width:602px;overflow:hidden}.cs span{flex:none;height:66px;border-radius:33px;background:#19191B;border:1.5px solid #ffffff2e;padding:0 22px;display:flex;align-items:center;gap:12px;font-size:24px;font-weight:700}.cs .y{border:2.5px solid #FF5C63;color:#FF5C63}.cs i,.r i{font-style:normal;width:32px;height:32px;border-radius:9px;background:#2a3f5c;color:#fff;font-size:20px;font-weight:800;display:flex;align-items:center;justify-content:center;flex:none}.r .cv{flex:none!important}.r{position:relative}</style>''')
def chips(on): return '<div class="cs">'+''.join(f'<span class="{"y" if t==on else ""}"><i>{g}</i>{t}</span>' for g,t in (("⌂","Home"),("A","AniList"),("W","Weeb Central"),("B","BatCave")))+'</div>'
def page2(b): return f'<div style="position:absolute;top:222px;left:0;right:0">{b}</div><img class="tp" src="ht.png"><div class="ti">AniList<small>No reading, just finding</small></div>{chips("AniList")}<div class="fade"></div><img class="hi" src="hi.png">'.replace("No reading, just finding","Find books")
def rw(t,o,sc): return h(t)+'<div class="row">'+''.join(f'<div class="bk">{cover(o+j,167,250,20)}<b>{T[(o+j)%24]}</b><small class="sc">{s}</small></div>' for j,s in enumerate(sc))+'</div>'
a1=h("Trending now")+'<div class="row">'+card(0,lib=True)+card(1)+'</div><div class="band">'+rw("All time popular",5,["232 ch · 24 vol","201 ch · 15 vol","☆ 90%","☆ 71%"])+'</div>'+h("Popular manhwa")
m='<span class="m">−</span>'; go='<span class="g">›</span>'; ok='<span class="g">›</span>'
def r(t,s,e,g='<span class="g">≡</span>'): return f'<div class="r">{g}<div><b>{t}</b><small>{s}</small></div>{e}</div>'
def sheet(bg,b,d): return bg+f'<div class="dim"></div><div class="sh"><div class="gr"></div>{b}<div class="done">{d}</div></div>'
s1='<h2>Edit rows</h2><h3>On your Home. Drag to move</h3>'+r("Trending now","AniList · Big cards",m)+r("Just updated","Weeb Central · Big cards",m)+r("Popular","BatCave · Covers",m)+'<h3>Add from a source</h3>'+r("AniList","Trending, Popular, Manhwa, Top rated…",go,'<i>A</i>')+r("Weeb Central","1 of 7 rows on",go,'<i>W</i>')+r("BatCave","1 row on",go,'<i>B</i>')
s2='<h2>Saltwater Saint</h2><h3>AniList has no chapters. Read it from:</h3>'+r("Weeb Central","Found · 41 chapters",go,'<i>W</i>')+r("BatCave","Not found here",'','<i>B</i>')+'<h3>Or</h3>'+r("Search by another name","If none of these is right",go,'<span class="g">⌕</span>')+r("Book details","Story, characters, more like this",go,'<span class="g">▤</span>')
open('f.html','w').write(css+ph("AniList gets its own tab",page2(a1))+ph("Put its rows on Home",sheet(home(top),s1,"Done"))+ph("Tap a book: pick where to read",sheet(page2(a1),s2,"Read on Weeb Central")))
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch(); g=b.new_page(viewport={'width':2004,'height':1272}); g.goto('file:///tmp/m2/f.html'); g.screenshot(path='/home/claude/beta79/anilist-tab.png'); b.close()
