src=open('m.py').read(); exec(src[:src.index("def bk(i)")])
css+='''.two{display:flex;gap:12px;margin-top:22px}.two div{flex:1;border-radius:24px;background:#29292e;border:1.5px solid #ffffff1c;padding:16px 8px;text-align:center;font-size:22px;font-weight:700}.two small{display:block;font-size:17px;color:#b4b5ba;font-weight:400;margin-top:3px}.two .y{border:2.5px solid #FF5C63;color:#FF5C63;background:#ff5c6314}
.hp{background:#29292e;border-radius:24px;padding:20px 22px;margin-top:20px;display:flex;align-items:center;gap:16px}.hp b{font-size:22px}.hp small{display:block;font-size:18px;color:#b4b5ba;margin-top:4px;line-height:24px}.gt{margin-left:auto;flex:none;border:1.5px solid #ffffff44;border-radius:24px;padding:11px 20px;font-size:18px;font-weight:700}'''
I["On a break"]=S('<path d="M8 5v14M16 5v14"/>','#F2C66D'); I["3 new"]=S('<path d="M12 5v14M5 12h14"/>','#FF5C63')
page=f'''<div style="position:absolute;inset:0 0 560px;background:linear-gradient(#7a5a3c,#0A0A0B)"></div><div style="position:absolute;top:70px;left:0;right:0;display:flex;justify-content:center">{cv("#2f6b8f","#e0a468",250,356)}</div>'''
def sheet(tags,on,extra): return page+'<div class="dim"></div><div class="sh"><h2>Stop reading?</h2><div class="s">Iron Orchard, chapter 34 of 120</div><div class="two"><div>Take a break<small>I may come back</small></div><div class="y">Drop it<small>Not for me</small></div></div><div class="l">Why? Pick any, or skip</div><div class="t">'+''.join(f'<span class="{"y" if t in on else ""}">{"✓&nbsp; " if t in on else ""}{t}</span>' for t in tags)+f'</div>{extra}<div class="b">Drop book</div><div class="n">Cancel</div></div>'
T=["Slow or boring","Weak writing","Lost interest","Characters","The art","Bad translation","Updates too slow","Too dark","+ Your own","+ Note"]
one=sheet(T,["Slow or boring"],'<div class="s" style="margin-top:22px">Your place is kept. It stops checking for new chapters and leaves Continue Reading. Only you see why.</div>')
def hp(t,s,b): return f'<div class="hp"><div><b>{t}</b><small>{s}</small></div>{b}</div>'
two=sheet(T,["Bad translation","Updates too slow"],hp("Try another source?","NovelArchive and Harbor have it too",'<div class="gt">Look</div>')+hp("Tell me when it's complete","Then you can read it in one go",'<div class="sw"></div>'))
B=[("Garden of Rust",None,"Ch. 12"),("Paper Moon Hotel","Finished","61 chapters"),("Second Moon","3 new","Ch. 47"),("Clockwork Hart","Caught up","Ch. 27"),("Saint of Low Tide","Dropped","Ch. 140"),("Winter Vow","In Library","Ch. 203"),("Tea at Midnight","On a break","Ch. 88"),("Fog Harbor",None,"Ch. 9"),("Red Kite Run",None,"Ch. 31")]
def bk(i):
    t,m,s=B[i]; a,b=C[i]
    return f'<div class="{"fin" if m in ("Finished","Dropped") else ""}" style="position:relative">{f"<div class=k>{I[m]}{m}</div>" if m else ""}{cv(a,b,176,250)}<b>{t}</b><small>{s}</small></div>'
bar='<div class="hd"><div class="c">⌕</div><h2 style="font-size:30px">Weeb Central<small>Online</small></h2><div class="c">⋯</div></div>'
isl='<div class="isl"><span class="y">Home</span><span>Updates</span><span>Library</span><span>Settings</span><span>Worlds</span></div>'
three=bar+'<div style="position:absolute;top:166px;left:0;right:0"><div class="sec">Popular<em>›</em></div><div class="g3">'+''.join(bk(i) for i in range(9))+'</div></div>'+isl
f=lambda t,s,b:f'<div class="w"><h1>{t}</h1><p>{s}</p><div class="p">{b}</div></div>'
open('n.html','w').write(f'<meta charset=utf8><style>{css}</style>'+f("1. Break or drop","Two choices, because they mean different things",one)+f("2. A reason can help you","Some reasons get an offer right away",two)+f("3. Marks in every source","Also when another source has the same book",three))
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox']); g=b.new_page(viewport={'width':2004,'height':1530}); g.goto('file:///tmp/drop/n.html'); g.screenshot(path='/home/claude/beta79/drop-and-marks.png',full_page=True); b.close()
