src=open('/tmp/m2/c.py').read(); a=src.split("ju=f'''")[0].split("ju=f'")[0]; css0=src.split("css='''")[1].split("'''")[0]; exec(a)
css=css0
B=[("Mara Quill","The Ninth Bell","When the harbor bell rings a ninth time, a clock mender finds a door that was never on the map…","88%","Ongoing","#77684f","#5b4f3d"),
("Ito Renn, Sae Holt","Saltwater Saint","A diver who cannot drown is asked to bring back a drowned town, one house at a time…","76%","Ongoing","#4d5f80","#39486a"),
("J. Orlan","Moth & Ember","Two rival candle makers must share one shop, one winter and one very bad secret…","81%","Finished","#7a4d47","#5c3936"),
("Hana Vey","Low Tide Duel","Every low tide the old fencing school rises from the sea, and it wants new students…","79%","Ongoing","#655083","#4b3b66")]
def card(i,w="width:540px",lib=False):
    au,t,d,r,s,c1,c2=B[i]
    tag='<u class="lib">▥ In Library</u>' if lib else ''
    return f'<div class="bc" style="{w};background:linear-gradient(135deg,{c1},{c2})"><div class="tx"><small>{au}</small><b>{t}</b><p>{d}</p><i>☆ {r} &nbsp;&nbsp;▤ {s}</i></div>{cover(60+i,150,225,16,None,tag)}</div>'
def h(t): return f'<div class="h"><span>{t}</span><em>›</em></div>'
def row(t,o,sc): return h(t)+'<div class="row">'+''.join(f'<div class="bk">{cover(o+j,167,250,20)}<b>{T[(o+j)%24]}</b><small class="sc">☆ {s}</small></div>' for j,s in enumerate(sc))+'</div>'
pop=h("Popular")+'<div class="row">'+''.join(real(n,t).replace('</b></div>',f'</b><small class="sc">☆ {s}</small></div>') for n,t,s in ((0,"One Piece","91%"),(1,"Blue Lock","82%"),(2,"Overgeared","80%"),(3,"","")))+'</div>'
gen=h("Genres")+'<div class="row">'+''.join(f'<span class="gc">{x}</span>' for x in ["Action","Romance","Fantasy","Isekai","Comedy"])+'</div>'
css=css.replace('</style>','''.ph{height:1150px}.bc{flex:none;height:253px;border-radius:28px;border:1.5px solid #ffffff1f;padding:14px 14px 14px 22px;display:flex;gap:16px}.tx{flex:1;display:flex;flex-direction:column;min-width:0}.tx small{font-size:18px;color:#ffffffbf;margin-top:4px;white-space:nowrap}.tx b{font-size:27px;line-height:33px;margin:3px 0}.col .tx p{font-size:18.5px;font-weight:400;line-height:25px;margin:2px 0 0;color:#ffffffd8;display:-webkit-box;-webkit-line-clamp:3;-webkit-box-orient:vertical;overflow:hidden}.tx i{font-style:normal;font-size:18px;color:#ffffffcc;margin-top:auto;margin-bottom:4px}
.lib{position:absolute;left:7px;top:7px;background:#D9363E;border-radius:14px;font-size:15px;font-weight:600;text-decoration:none;padding:4px 10px}.sc{font-size:17px;color:#b4b5ba}.band{background:#151517;padding:8px 0 22px;margin-top:20px}.top{display:flex;align-items:center;justify-content:space-between;padding:0 20px;font-size:30px;font-weight:700}.top span{width:70px;height:70px;border-radius:35px;background:#19191B;border:1.5px solid #ffffff22;display:flex;align-items:center;justify-content:center;font-size:32px}.li{padding:16px 20px;display:flex;flex-direction:column;gap:16px}</style>''')
def ph(c,b): return f'<div class="col"><p>{c}</p><div class="ph">{b}</div></div>'
def page(b): return f'<div style="position:absolute;top:222px;left:0;right:0">{b}</div><img class="hd" src="head.png"><div class="fade"></div><img class="isl" src="isl.png">'
p1=h("Just updated")+'<div class="row">'+card(0,lib=True)+card(1)+'</div><div class="band">'+pop+'</div>'
p2='<div style="height:64px"></div><div class="top"><span>‹</span>Just updated<span>⋯</span></div><div class="li">'+''.join(card(i,"width:100%",i==0) for i in range(4))+'</div><div class="fade"></div><img class="isl" src="isl.png">'
p3=gen+'<div class="band">'+row("Most followed",5,["84%","77%","90%","71%"])+'</div>'+row("New here",11,["68%","74%","80%","72%"])
open('d.html','w').write(css+ph("Source page: cards filled in",page(p1))+ph("Tap the arrow: full list",p2)+ph("Keep scrolling: more rows",page(p3)))
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch(); g=b.new_page(viewport={'width':2004,'height':1272}); g.goto('file:///tmp/m2/d.html'); g.screenshot(path='/home/claude/beta79/source-page-filled-cards.png'); b.close()
