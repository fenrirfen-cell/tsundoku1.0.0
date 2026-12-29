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
def chips(on): return '<div class="cs">'+''.join(f'<span class="{"y" if t==on else ""}"><i>{g}</i>{t}</span>' for g,t in (("⌂","Home"),("A","AniList"),("S","Small site")))+'</div>'
def cc(i,ch,ago,lib=False): return card(i,lib=lib).replace('<i>☆',f'<i><span class="nw">{ch}</span> &nbsp;·&nbsp; {ago} ago &nbsp;&nbsp; ☆').split('&nbsp;&nbsp;▤')[0]+'</i></div>'+cover(60+i,150,225,16,None,'<u class="lib">▥ In Library</u>' if lib else '')+'</div>'
def rc(t,o,sc): return h(t)+'<div class="row">'+''.join(f'<div class="bk">{cover(o+j,167,235,20)}<b>{T[(o+j)%24]}</b><small class="sc">{s}</small></div>' for j,s in enumerate(sc))+'</div>'
hero=f'<div class="hr">{cover(3,620,560,0)}<div class="f"></div><div class="t"><span style="color:#FF5C63;font-size:17px;font-weight:700">#1 POPULAR HERE</span><h1>Iron Orchard</h1><div class="b"><span class="w">Read</span><span>+ Library</span></div></div></div><div class="b3"><span>Popular</span><span>Latest</span><span>Filter</span></div>'
def top(b,o): return f'<div style="position:absolute;top:{o}px;left:0;right:0">{b}</div>'+'<img class="tp" src="hl.png" style="left:14px;mix-blend-mode:lighten"><img class="tp" src="hrr.png" style="left:456px;mix-blend-mode:lighten">'+f'<div class="ti" style="background:none">Small site<small>Online ⌄</small></div>{chips("Small site")}<div class="fade"></div><img class="hi" src="hi.png">'
def ov(b): return b
gen=h("Genres")+'<div class="row">'+''.join(f'<span class="gc" style="height:52px;font-size:20px">{x}</span>' for x in ["Action","Romance","Fantasy","Isekai","Comedy"])+'</div>'

grid='<div style="display:flex;flex-wrap:wrap;gap:16px;padding:0 24px">'+''.join(f'<div class="bk" style="width:180px">{cover(20+j,180,250,20)}<b>{T[(20+j)%24]}</b></div>' for j in range(6))+'</div>'
old=h("Popular")+'<div class="row">'+card(2)+card(3)+'</div>'+h("Everything").replace("›","")+grid
lst=h("Popular").replace("›","")+'<div class="li" style="padding-top:0">'+''.join(card(i,"width:100%",i==0) for i in range(4))+'</div>'
open('x.html','w').write(css+ph("Before: Everything (gone)",top(old,206))+ph("New: top of the page",top(hero+lst,0))+ph("Scroll: just big cards",top(lst,206)))
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    br=p.chromium.launch(); g=br.new_page(viewport={'width':2004,'height':1272}); g.goto('file:///tmp/m2/x.html'); g.screenshot(path='/home/claude/beta79/small-source-page.png'); br.close()
