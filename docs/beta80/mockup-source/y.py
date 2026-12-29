src=open('/tmp/m2/f.py').read(); pre=src.split("a1=h(")[0]; exec(pre)
css=css.replace('</style>','''.cs{gap:10px;top:146px}.cs span{height:51px;font-size:20.5px;font-weight:600;padding:0 18px 0 14px;gap:8px}.cs i{width:27px;height:27px;font-size:16px;border-radius:7px}.ad{margin:0 20px;height:58px;border-radius:29px;border:1.5px solid #ffffff2e;background:#19191B;display:flex;align-items:center;justify-content:center;font-size:21px;font-weight:700;gap:12px}.ln{height:15px;border-radius:8px;background:#ffffff26;margin-top:12px}.sw{flex:none!important}.und{text-align:center;font-size:20px;color:#b4b5ba;margin-top:18px}.h em.pl{font-size:20px;font-weight:600;margin-right:0;border:1.5px solid #ffffff33;border-radius:22px;padding:6px 16px;color:#F5F6F8;font-style:normal;line-height:1.3}</style>''')
def r(t,s,e,g='<span class="g">≡</span>'): return f'<div class="r">{g}<div><b>{t}</b><small>{s}</small></div>{e}</div>'
def pg(name,on,b): return f'<div style="position:absolute;top:206px;left:0;right:0">{b}</div><img class="tp" src="ht.png"><div class="ti">{name}<small>Online ⌄</small></div>{chips(on)}<div class="fade"></div><img class="hi" src="hi.png">'
def rw(t,o,sc=None): return h(t)+'<div class="row">'+''.join(f'<div class="bk">{cover(o+j,167,215,20)}<b>{T[(o+j)%24]}</b></div>' for j in range(4))+'</div>'
gen=h("Genres")+'<div class="row">'+''.join(f'<span class="gc" style="height:52px;font-size:20px">{x}</span>' for x in ["Superhero","Horror","Crime","Sci-fi","Fantasy"])+'</div>'

def pgn(name,b): return f'<div style="position:absolute;top:206px;left:0;right:0">{b}</div><img class="tp" src="ht.png"><div class="ti">{name}<small>Online ⌄</small></div>{chips(name)}<div class="fade"></div><img class="hi" src="hi.png">'
def chips(on): return '<div class="cs">'+''.join(f'<span class="{"y" if t==on else ""}"><i>{g}</i>{t}</span>' for g,t in (("⌂","Home"),("A","AniList"),("S","Small site"),("W","Weeb Central")))+'</div>'
def S(s): return f'<div class="src" style="margin-top:12px">{s}</div>'

css=css.replace('</style>','.nw{color:#F5F6F8;font-weight:700}.hr{position:relative;height:560px;overflow:hidden}.hr .f{position:absolute;inset:0;background:linear-gradient(#0A0A0Bdd,#0A0A0B55 35%,#0A0A0B00 50%,#0A0A0Bcc 80%,#0A0A0B)}.hr .t{position:absolute;left:26px;bottom:14px}.hr h1{font-size:42px;margin:2px 0 14px}.hr .b{display:flex;gap:14px}.hr .b span{height:64px;border-radius:32px;padding:0 38px;display:flex;align-items:center;font-size:22px;font-weight:700;border:1.5px solid #ffffff55}.hr .b .w{background:#F5F6F8;color:#111}.b3{display:flex;gap:12px;padding:12px 22px 0}.b3 span{flex:1;height:58px;border:1.5px solid #ffffff22;border-radius:29px;display:flex;align-items:center;justify-content:center;font-size:21px;font-weight:600;background:#141416}</style>')
def chips(on): return '<div class="cs">'+''.join(f'<span class="{"y" if t==on else ""}"><i>{g}</i>{t}</span>' for g,t in (("⌂","Home"),("A","AniList"),("W","Weeb Central"),("S","Small site")))+'</div>'
def cc(i,ch,ago,lib=False): return card(i,lib=lib).replace('<i>☆',f'<i><span class="nw">{ch}</span> &nbsp;·&nbsp; {ago} ago &nbsp;&nbsp; ☆').split('&nbsp;&nbsp;▤')[0]+'</i></div>'+cover(60+i,150,225,16,None,'<u class="lib">▥ In Library</u>' if lib else '')+'</div>'
def rc(t,o,sc): return h(t)+'<div class="row">'+''.join(f'<div class="bk">{cover(o+j,167,235,20)}<b>{T[(o+j)%24]}</b><small class="sc">{s}</small></div>' for j,s in enumerate(sc))+'</div>'
hero=f'<div class="hr">{cover(3,620,560,0)}<div class="f"></div><div class="t"><span style="color:#FF5C63;font-size:17px;font-weight:700">#1 POPULAR HERE</span><h1>Iron Orchard</h1><div class="b"><span class="w">Read</span><span>+ Library</span></div></div></div><div class="b3"><span>Popular</span><span>Latest</span><span>Filter</span></div>'
def top(b,o,nm='Weeb Central'): return f'<div style="position:absolute;top:{o}px;left:0;right:0">{b}</div>'+'<img class="tp" src="hl.png" style="left:14px"><img class="tp" src="hrr.png" style="left:456px;mix-blend-mode:lighten">'+f'<div class="ti" style="background:none">{nm}<small>Online ⌄</small></div>{chips(nm)}<div class="fade"></div><img class="hi" src="hi.png">'
def ov(b): return b
gen=h("Genres")+'<div class="row">'+''.join(f'<span class="gc" style="height:52px;font-size:20px">{x}</span>' for x in ["Action","Romance","Fantasy","Isekai","Comedy"])+'</div>'

css=css.replace('</style>','.h em{color:#FF5C63!important}</style>')
one=h("Hot updates")+'<div class="row">'+cc(0,"Ch. 257","7h",True)+cc(1,"Ch. 124","9h")+'</div><div class="band">'+rc("Just updated",7,["Ch. 16 · 3h","Ch. 27 · 3h","Ch. 120 · 3h","Ch. 93"])+'</div>'+h("Recommended")
small=h("Popular")+'<div class="row">'+card(2)+card(3)+'</div><div class="band">'+rc("Latest updates",20,["","","",""])+'</div>'+gen
m=''
def it(a,b,l=''): return f'<div style="display:flex;align-items:center;gap:18px;height:74px;padding:0 24px;font-size:23px;{l}"><span style="width:30px;color:#b4b5ba;font-size:25px">{a}</span>{b}</div>'
menu='<div class="dim" style="background:#0006"></div><div style="position:absolute;top:140px;right:18px;width:400px;background:#1D1E21;border:1.5px solid #ffffff2e;border-radius:30px;padding:12px 0">'+it("☰","Filter")+it("▦","Browse all books")+it("≡","Edit rows on Home")+it("↻","Check again")+it("↗","Open website")+'</div>'
open('y.html','w').write(css+ph("Weeb Central: straight to rows",top(one,206))+ph("A small source: same style",top(small,206,"Small site"))+ph("Filter moves into ⋯",top(one,206)+menu))
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    br=p.chromium.launch(); g=br.new_page(viewport={'width':2004,'height':1272}); g.goto('file:///tmp/m2/y.html'); g.screenshot(path='/home/claude/beta79/source-page-like-paperback.png'); br.close()
