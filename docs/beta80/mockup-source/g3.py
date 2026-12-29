src=open('/tmp/m2/f.py').read(); pre=src.split("a1=h(")[0]; exec(pre)
css=css.replace('</style>','''.cs{gap:10px;top:146px}.cs span{height:51px;font-size:20.5px;font-weight:600;padding:0 18px 0 14px;gap:8px}.cs i{width:27px;height:27px;font-size:16px;border-radius:7px}.ad{margin:0 20px;height:58px;border-radius:29px;border:1.5px solid #ffffff2e;background:#19191B;display:flex;align-items:center;justify-content:center;font-size:21px;font-weight:700;gap:12px}.ln{height:15px;border-radius:8px;background:#ffffff26;margin-top:12px}.sw{flex:none!important}.und{text-align:center;font-size:20px;color:#b4b5ba;margin-top:18px}.h em.pl{font-size:20px;font-weight:600;margin-right:0;border:1.5px solid #ffffff33;border-radius:22px;padding:6px 16px;color:#F5F6F8;font-style:normal;line-height:1.3}</style>''')
def r(t,s,e,g='<span class="g">≡</span>'): return f'<div class="r">{g}<div><b>{t}</b><small>{s}</small></div>{e}</div>'
def pg(name,on,b): return f'<div style="position:absolute;top:206px;left:0;right:0">{b}</div><img class="tp" src="ht.png"><div class="ti">{name}<small>Online ⌄</small></div>{chips(on)}<div class="fade"></div><img class="hi" src="hi.png">'
def rw(t,o,sc=None): return h(t)+'<div class="row">'+''.join(f'<div class="bk">{cover(o+j,167,215,20)}<b>{T[(o+j)%24]}</b></div>' for j in range(4))+'</div>'
gen=h("Genres")+'<div class="row">'+''.join(f'<span class="gc" style="height:52px;font-size:20px">{x}</span>' for x in ["Superhero","Horror","Crime","Sci-fi","Fantasy"])+'</div>'

def pgn(name,b): return f'<div style="position:absolute;top:206px;left:0;right:0">{b}</div><img class="tp" src="ht.png"><div class="ti">{name}<small>Online ⌄</small></div>{chips(name)}<div class="fade"></div><img class="hi" src="hi.png">'
def chips(on): return '<div class="cs">'+''.join(f'<span class="{"y" if t==on else ""}"><i>{g}</i>{t}</span>' for g,t in (("⌂","Home"),("A","AniList"),("S","Small site"),("W","Weeb Central")))+'</div>'
def S(s): return f'<div class="src" style="margin-top:12px">{s}</div>'
grid='<div style="display:flex;flex-wrap:wrap;gap:16px;padding:0 24px">'+''.join(f'<div class="bk" style="width:180px">{cover(20+j,180,250,20)}<b>{T[(20+j)%24]}</b></div>' for j in range(6))+'</div>'
a=S("AniList")+h("Trending now")+'<div class="row">'+card(0,lib=True)+card(1)+'</div><div class="band">'+S("Weeb Central")+rw("Most followed",5)+'</div>'+S("Weeb Central · Your saved filter")+h("Finished fantasy")
b=h("Popular").replace("›","")+'<div class="row">'+card(2)+card(3)+'</div>'+h("Everything").replace("›","")+grid
m='<span class="m">−</span>'; go='<span class="g">›</span>'; y='<span class="sw y"></span>'; n='<span class="sw"></span>'
c='<h2>‹ &nbsp;Weeb Central</h2><h3>Turn on what you want on Home</h3>'+''.join(r(t,s,y if on else n,'') for t,s,on in (("Just updated","Big cards",0),("Popular","Covers",0),("Most followed","Covers",1),("New here","Covers",0),("Has an anime","Covers",0)))+'<h3>Your saved filters</h3>'+r("Finished fantasy","Fantasy, Complete",y,'')+r("Save a new filter","Pick genres, then save it as a row",go,'<span class="g">＋</span>')
open('g3.html','w').write(css+ph("Home, with smaller buttons",f'<div style="position:absolute;top:206px;left:0;right:0">{a}</div><img class="tp" src="ht.png">{chips("Home")}<div class="fade"></div><img class="hi" src="hi.png">')+ph("A source with few options",pgn("Small site",b))+ph("Your own filter as a row",home(top)+f'<div class="dim"></div><div class="sh"><div class="gr"></div>{c}<div class="done">Done</div></div>'))
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    br=p.chromium.launch(); g=br.new_page(viewport={'width':2004,'height':1272}); g.goto('file:///tmp/m2/g3.html'); g.screenshot(path='/home/claude/beta79/beta80-round-two.png'); br.close()
