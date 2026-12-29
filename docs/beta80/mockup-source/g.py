import random
T=["Paper Lanterns","Iron Orchard","The Ninth Bell","Saltwater Saint","Moth & Ember","Low Tide Duel","Glass Ronin","Borrowed Sky","Hollow Crown","Tea at Midnight","Red Kite Run","Sleepless Mage","Fog Harbor","Clockwork Hart","Winter Vow","Second Moon","Stray Comet","The Quiet Blade","Neon Shrine","Garden of Rust","Last Ferryman","Dust Parade","Violet Hour","Bone Compass"]
def cover(i,w,h,r=12,num=None,extra=""):
    random.seed(i*7+3); a=random.randrange(360); b=(a+random.choice([40,150,200]))%360
    x=random.randrange(25,75); y=random.randrange(25,50); s=random.randrange(16,30)
    svg=f'''<svg viewBox="0 0 100 150" preserveAspectRatio="xMidYMid slice" style="position:absolute;inset:0;width:100%;height:100%"><defs><linearGradient id="g{i}" x1="0" y1="0" x2=".6" y2="1"><stop offset="0" stop-color="hsl({a},55%,52%)"/><stop offset="1" stop-color="hsl({b},50%,20%)"/></linearGradient></defs><rect width="100" height="150" fill="url(#g{i})"/><circle cx="{x}" cy="{y}" r="{s}" fill="hsl({b},80%,82%)" opacity=".85"/><path d="M0 {100-s} Q30 {70+s/2} 55 {98} T100 {84} V150 H0Z" fill="hsl({a},50%,18%)" opacity=".8"/><path d="M0 125 Q40 {100+s/3} 100 122 V150 H0Z" fill="hsl({b},45%,10%)"/></svg>'''
    n=f'<span class="num">{num}</span>' if num else ''
    return f'<div class="cv" style="width:{w}px;height:{h}px;border-radius:{r}px">{svg}{n}{extra}</div>'
k=[0]
def nx(): k[0]+=1; return k[0]
def row(title,num=False,sub=None,n=4):
    o=''
    for j in range(n):
        i=nx(); o+=f'<div class="bk">{cover(i,112,164,13,j+1 if num else None)}<b>{T[i%24]}</b>{f"<i>{sub[j]}</i>" if sub else ""}</div>'
    return f'<div class="h"><span>{title}</span><em>›</em></div><div class="row">{o}</div>'
def chips(title,L): return f'<div class="h"><span>{title}</span><em>›</em></div><div class="row ch">'+''.join(f'<span class="gc">{x}</span>' for x in L)+'</div>'
top='''<div class="st"><b>4:02</b><span>▾ 57%</span></div><div class="bar"><span class="rd">⌕</span><div class="tt"><b>Weeb Central <i class="dot"></i></b><small>Online ⌄</small></div><span class="cap">⚉ &nbsp; ⋯</span></div><div class="tabs"><span>⌂ Home</span><span class="on">Weeb Central</span><span>BatCave</span></div>'''
isl='<div class="isl"><span class="on">⌂<small>Home</small></span><span>♪<small>Updates</small></span><span>▤<small>Library</small></span><span>⚙<small>Settings</small></span><span>▥<small>Worlds</small></span></div>'
def phone(cap,body,solid=True): return f'<div class="col"><p>{cap}</p><div class="ph"><div class="pg">{body}</div><div class="hd {"so" if solid else ""}">{top}</div>{isl}</div></div>'
i=nx()
hero=f'''<div class="hero">{cover(i,390,400,0)}<div class="fd"></div><div class="ht"><u>#1 POPULAR HERE</u><h1>{T[i%24]}</h1><div class="bt"><span class="w">Read</span><span class="o">+ Library</span></div></div></div><div class="b3"><span>Popular</span><span>Latest</span><span>Filter</span></div>'''
A=hero+row("Just updated")
B='<div style="height:128px"></div>'+chips("Genres",["Action","Romance","Fantasy","Isekai","Comedy"])+row("Popular",num=True)+row("Most followed")
C='<div style="height:34px"></div>'+row("New here")+row("Has an anime")+row("Finished, read it all")
open('p.html','w').write('''<meta charset=utf8><style>*{box-sizing:border-box;margin:0}body{background:#2b2c30;font-family:Roboto,"Noto Sans",sans-serif;color:#F5F6F8;display:flex;gap:26px;padding:26px;width:1274px}
.col p{font-size:19px;font-weight:600;margin:0 0 12px 6px}.ph{width:390px;height:844px;background:#0A0A0B;border-radius:36px;overflow:hidden;position:relative;border:1px solid #444}.pg{position:absolute;inset:0}
.hd{position:absolute;top:0;left:0;right:0;padding:10px 12px 8px}.so{background:linear-gradient(#0A0A0B 82%,#0A0A0B00)}.st{display:flex;justify-content:space-between;font-size:13px;padding:0 8px 6px}
.bar{display:flex;align-items:center;justify-content:space-between}.rd,.cap{height:44px;background:#19191Bee;border:1px solid #ffffff22;border-radius:22px;display:flex;align-items:center;justify-content:center;font-size:19px}.rd{width:44px}.cap{padding:0 14px}
.tt{text-align:center}.tt b{font-size:19px}.tt small{display:block;font-size:11px;color:#c5c6ca}.dot{display:inline-block;width:8px;height:8px;border-radius:4px;background:#4CC38A;margin-left:3px;vertical-align:2px}
.tabs{display:flex;gap:8px;margin-top:9px}.tabs span{height:38px;padding:0 14px;border-radius:19px;background:#19191Bdd;border:1px solid #ffffff22;font-size:14px;font-weight:600;display:flex;align-items:center;white-space:nowrap}.tabs .on{border:1.5px solid #FF5C63;color:#FF5C63}
.hero{position:relative;height:400px;overflow:hidden}.fd{position:absolute;inset:0;background:linear-gradient(#0A0A0Bdd,#0A0A0B66 30%,#0A0A0B00 45%,#0A0A0Bcc 78%,#0A0A0B)}.ht{position:absolute;left:18px;bottom:12px}.ht u{text-decoration:none;color:#FF5C63;font-size:11px;font-weight:700;letter-spacing:.8px}h1{font-size:28px;margin:2px 0 10px}
.bt{display:flex;gap:10px}.bt span{height:44px;border-radius:22px;padding:0 26px;display:flex;align-items:center;font-weight:700;font-size:15px}.w{background:#F5F6F8;color:#111}.o{border:1px solid #ffffff55}
.b3{display:flex;gap:8px;padding:8px 14px 0}.b3 span{flex:1;height:40px;border:1px solid #ffffff22;border-radius:20px;display:flex;align-items:center;justify-content:center;font-size:14px;font-weight:600;background:#141416}
.h{display:flex;justify-content:space-between;align-items:center;padding:16px 16px 9px;font-size:19px;font-weight:700}.h em{font-style:normal;color:#9B9EA6;font-size:24px;line-height:20px}
.row{display:flex;gap:11px;padding-left:16px;overflow:hidden}.bk{width:112px;flex:none}.bk b{display:block;font-size:13px;font-weight:600;margin-top:7px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.bk i{font-style:normal;font-size:12px;color:#B4B5BA}
.cv{position:relative;overflow:hidden}.num{position:absolute;left:7px;bottom:-4px;font-size:46px;font-weight:900;text-shadow:0 2px 10px #000}.ch{gap:8px}.gc{flex:none;height:42px;padding:0 17px;border-radius:21px;border:1px solid #ffffff26;background:#19191B;display:flex;align-items:center;font-size:14px;font-weight:600}
.isl{position:absolute;left:12px;right:12px;bottom:14px;height:66px;border-radius:33px;background:#1b1b1ef5;border:1px solid #ffffff33;display:flex;justify-content:space-around;align-items:center}.isl span{text-align:center;font-size:19px;color:#d9dade}.isl small{display:block;font-size:10.5px;font-weight:600}.isl .on{border-bottom:3px solid #FF5C63;border-radius:2px}
.pg::after{content:"";position:absolute;left:0;right:0;bottom:0;height:96px;background:linear-gradient(#0A0A0B00,#0A0A0B)}</style>'''+phone("1. Top of the page",A,False)+phone("2. Scroll down",B)+phone("3. Bottom: nothing hidden",C))
