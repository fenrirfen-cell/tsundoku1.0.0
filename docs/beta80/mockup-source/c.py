from PIL import Image
im=Image.open('/tmp/v0.png').convert('RGB')
im.crop((0,0,620,908)).save('now.png'); im.crop((0,0,620,222)).save('head.png'); im.crop((19,790,601,895)).save('isl.png')
im.crop((350,299,471,481)).save('ju.png')
for n,x in enumerate((24,207,390,573)): im.crop((x,582,min(x+167,620),786)).save(f'c{n}.png')
src=open('g.py').read().split("top='''")[0]; ns={}; exec(src,ns); cover=ns['cover'];T=ns['T']
k=[0]
def bk(c,t): return f'<div class="bk">{c}<b>{t}</b></div>'
def H(t,new=0): return f'<div class="h"><span>{t}{"<u>NEW</u>" if new else ""}</span><em>›</em></div>'
def new(t):
    o=''
    for _ in range(4): k[0]+=1; o+=bk(cover(k[0],167,250,20),T[k[0]%24])
    return H(t,1)+f'<div class="row">{o}</div>'
def real(n,t): return bk(f'<div class="cv" style="width:167px;height:250px;border-radius:20px;background:#111"><img src="c{n}.png" style="display:block"><s></s><q>{n+1}</q></div>',t)
ju=f'<div class="row"><div class="jc"><img src="ju.png"><b>Iinazuke ga Dekita to Omottara, Sono Iina…</b></div><div class="jc" style="background:#55352f">{cover(40,80,120,12)}<b>Sotsugy…</b></div></div>'
pop=H("Popular")+'<div class="row">'+real(0,"One Piece")+real(1,"Blue Lock")+real(2,"Overgeared")+real(3,"")+'</div>'
gen=H("Genres",1)+'<div class="row">'+''.join(f'<span class="gc">{x}</span>' for x in ["Action","Romance","Fantasy","Isekai","Comedy"])+'</div>'
def ph(c,b): return f'<div class="col"><p>{c}</p><div class="ph">{b}</div></div>'
def pg(b,o=222): return f'<div style="position:absolute;top:{o}px;left:0;right:0">{b}</div><img class="hd" src="head.png"><div class="fade"></div><img class="isl" src="isl.png">'
css='''<meta charset=utf8><style>*{box-sizing:border-box;margin:0}body{background:#2b2c30;font-family:Roboto,"Noto Sans",sans-serif;color:#F5F6F8;display:flex;gap:36px;padding:34px;width:2004px}
.col p{font-size:32px;font-weight:700;margin:0 0 18px 8px}.ph{width:620px;height:908px;background:#0A0A0B;border-radius:44px;overflow:hidden;position:relative}
.hd{position:absolute;top:0;left:0}.isl{position:absolute;left:19px;bottom:13px;border-radius:52px}.fade{position:absolute;left:0;right:0;bottom:0;height:150px;background:linear-gradient(#0A0A0B00,#0A0A0B 60%)}
.h{display:flex;justify-content:space-between;align-items:center;padding:14px 24px 14px;font-size:29px;font-weight:700}.h em{font-style:normal;color:#b4b5ba;font-size:36px;line-height:30px;margin-right:12px}.h u{text-decoration:none;color:#FF5C63;border:2px solid #FF5C63;border-radius:14px;font-size:15px;padding:3px 10px;margin-left:14px;vertical-align:4px}
.row{display:flex;gap:16px;padding-left:24px;overflow:hidden}.bk{width:167px;flex:none}.bk b{display:block;font-size:20px;margin-top:9px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;height:26px}.cv{position:relative;overflow:hidden;flex:none}.cv s{position:absolute;left:0;right:0;bottom:0;height:120px;background:linear-gradient(#0000,#0b0b0d 58%)}.cv q{quotes:none;position:absolute;left:12px;bottom:2px;font-size:58px;font-weight:900}
.jc{flex:none;width:400px;display:flex;gap:16px;align-items:center;padding:14px;border-radius:24px;background:#4a3440}.jc img{width:80px;height:120px;object-fit:cover;border-radius:12px}.jc b{font-size:23px;line-height:30px}
.gc{flex:none;height:62px;padding:0 26px;border-radius:31px;border:1.5px solid #ffffff2e;background:#19191B;display:flex;align-items:center;font-size:22px;font-weight:600}</style>'''
open('c.html','w').write(css+ph("Now (your screen)",'<img src="now.png">')+ph("After: same page, fixed",pg(H("Just updated")+ju+pop))+ph("Keep scrolling: new rows",pg(gen+new("Most followed")+'<div style="height:220px"></div>')))
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch(); g=b.new_page(viewport={'width':2004,'height':1030}); g.goto('file:///tmp/m2/c.html'); g.screenshot(path='/home/claude/beta79/source-page-now-and-after.png'); b.close()
