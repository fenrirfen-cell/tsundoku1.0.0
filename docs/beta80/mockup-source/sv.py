src=open('/tmp/m2/y.py').read(); exec(src[:src.index("one=h(")])
css=css.replace('width:2004px','width:2004px;flex-wrap:wrap').replace('</style>','''.h em{color:#FF5C63!important}.pg{display:flex;gap:8px;justify-content:center;position:absolute;top:62px;left:0;right:0}.pg i{width:44px;height:5px;border-radius:3px;background:#ffffff26}.pg .y{background:#FF5C63}.skip{position:absolute;top:44px;right:26px;font-size:21px;color:#d5d6da;font-weight:600}
.st1{position:absolute;top:110px;left:26px;right:26px}.st1 h2{font-size:38px;text-align:center;margin:10px 0 6px}.st1 h4{font-size:21px;font-weight:400;color:#b4b5ba;text-align:center;margin-bottom:22px;line-height:29px}.st1 h3{font-size:18px;color:#b4b5ba;margin:22px 4px 10px;font-weight:600}.big{width:104px;height:104px;border-radius:30px;background:#19191B;border:1.5px solid #ffffff22;margin:0 auto 12px;display:flex;align-items:center;justify-content:center;font-size:48px;color:#FF5C63}
.op{display:flex;gap:14px}.op div{flex:1;border-radius:24px;background:#19191B;border:1.5px solid #ffffff1c;padding:18px 8px 14px;text-align:center;font-size:20px;font-weight:600}.op .y{border:2.5px solid #FF5C63;color:#FF5C63}.op small{display:block;font-size:16px;color:#b4b5ba;font-weight:400}.op svg{display:block;margin:0 auto 10px}
.st1 .r{background:#19191B}.r i{width:50px!important;height:50px!important;border-radius:14px!important;font-size:24px!important}.gt{border-radius:22px;padding:9px 22px;font-size:18px;font-weight:700;background:#F5F6F8;color:#17171A;flex:none!important}.gt.o{background:none;border:1.5px solid #ffffff44;color:#F5F6F8}.gt.rd{background:none;border:2px solid #FF5C63;color:#FF5C63}
.tg{display:inline-block!important;font-size:15px!important;color:#d5d6da!important;border:1px solid #ffffff2e;border-radius:9px;padding:2px 9px;margin:7px 6px 0 0}.tg.a{color:#FF797D!important;border-color:#FF797D66}.ck{display:flex;flex-wrap:wrap;gap:12px;justify-content:center;margin-top:20px}.ck span{height:58px;border-radius:29px;padding:0 24px;background:#19191B;border:1.5px solid #ffffff22;display:flex;align-items:center;font-size:21px;font-weight:600}.ck .y{border:2.5px solid #FF5C63;color:#FF5C63}.wm{border:2.5px solid #FF5C63!important}</style>''')
def r(t,s,e,g=''): return f'<div class="r">{g}<div><b>{t}</b><small>{s}</small></div>{e}</div>'
def ic(c,b="#2a3f5c"): return f'<i style="background:{b}">{c}</i>'
def setup(n,b,btn): return '<div class="pg">'+''.join(f'<i class="{"y" if k<n else ""}"></i>' for k in range(5))+f'</div><div class="skip">Skip</div><div class="st1">{b}</div><div class="done">{btn}</div>'
get='<span class="gt">Get</span>'; got='<span class="gt o">✓ Added</span>'
def bars(rows,cols,w,hh,c="#ffffff44"): return f'<svg width="{cols*(w+5)}" height="{rows*(hh+5)}">'+''.join(f'<rect x="{x*(w+5)}" y="{y*(hh+5)}" width="{w}" height="{hh}" rx="3" fill="{c}"/>' for x in range(cols) for y in range(rows))+'</svg>'
R="#FF5C63"

on='<span class="sw y"></span>'; off='<span class="sw"></span>'
def chk(a,y=1): return f'<span class="{"y" if y else ""}">{"✓ " if y else ""}{a}</span>'
css=css.replace('</style>','.ck{justify-content:flex-start!important;margin-top:4px!important}.st1 .r{margin-bottom:0}</style>')
def step(sm): 
    t='<h2>Your shelves</h2><h4>Smart Categories puts each book on the right shelf.</h4>'+r("Smart Categories","Picks the shelf when you save a book",on if sm else off,ic("✧","#2a2b30"))
    if sm: t+='<h3>Sorted for you</h3><div class="ck">'+chk("Manga")+chk("Webtoon")+chk("Comics")+chk("Light Novels")+'</div>'
    t+='<h3>Your own</h3><div class="ck">'+chk("Reading",0)+chk("Plan to read")+chk("Finished",0)+chk("Favorites",0)+'<span>＋ New shelf</span></div>'
    t+='<h4 style="margin-top:26px;text-align:left;padding:0 4px">'+("Not sure about a book? It asks you instead of guessing. You can always move it." if sm else "You pick the shelf each time you save a book.")+'</h4>'
    return t
def sh(n): return f'<div class="r" style="background:#28292d">{ic("✓" if n[1] else "","#2a2b30" if not n[1] else "#F5F6F8;color:#17171A")}<div><b>{n[0]}</b><small>{n[2]}</small></div></div>'
save=home(top)+'<div class="dim"></div><div class="sh" style="top:auto;height:610px"><div class="gr"></div><h2>Add to Library</h2><h3 style="margin-top:8px">✧ Smart Categories picked Webtoon</h3>'+sh(("Webtoon",1,"Picked for you"))+sh(("Manga",0,"Sorted for you"))+sh(("Plan to read",0,"Your own"))+'<div class="done">Save</div></div>'
open('sv.html','w').write(css+ph("Shelves, with yours first",setup(4,step(1),"Make 5 shelves"))+ph("If you turn it off",setup(4,step(0),"Make 1 shelf"))+ph("Later, when you save a book",save))
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    br=p.chromium.launch(); g=br.new_page(viewport={'width':2004,'height':1272}); g.goto('file:///tmp/m2/sv.html'); g.screenshot(path='/home/claude/beta79/setup-shelves.png'); br.close()
