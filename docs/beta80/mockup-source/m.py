from playwright.sync_api import sync_playwright
def st(*n): return '<span class=st>'+''.join(f'<img src="{x}.png" style="z-index:{9-i}">' for i,x in enumerate(n))+'</span>'
def rep(t,s,*n): return f'<div class=r>{st(*n)}<div class=x><b>{t}</b><i>Same as {s}</i></div><a>Show</a></div>'
spark='<svg width=18 height=18 viewBox="0 0 24 24" fill="none" stroke="#c9a7ff" stroke-width=2.2 stroke-linecap=round stroke-linejoin=round><rect x="8" y="8" width="12" height="12" rx="3"/><path d="M4 15V7a3 3 0 0 1 3-3h8"/></svg>'
H=f'''<div class=ph><img class=bg src="f5.6.png"><div class=sn>{spark}<span>2 repeat rows hidden</span><a>Undo</a></div></div>
<div class=ph><img class="bg dim" src="f5.6.png"><div class=s><div class=g></div><h1>Catalogs</h1>
<div class=t><span>All</span><span>Pinned</span><span>Hidden</span><span class=on>Repeats <em>2</em></span></div>
<div class=sw><div class=x><b>Hide repeat rows</b><i>Keeps the first row, hides the copies</i></div><u><q></q></u></div>
<div class=ln></div>
{rep("K-dramas - Latest","DEL Kdrama Series","p0","p1","p2")}{rep("Popular K-Movies","DEL Kdrama Movies","q0","q1")}
</div></div>'''
C='''@font-face{font-family:O;font-weight:400;src:url(node_modules/@fontsource/onest/files/onest-latin-400-normal.woff2)}@font-face{font-family:O;font-weight:600;src:url(node_modules/@fontsource/onest/files/onest-latin-600-normal.woff2)}
*{box-sizing:border-box;margin:0}body{background:#05030a;width:856px;padding:10px;display:flex;gap:16px;font-family:O;color:#F5F7FA}.ph{position:relative;width:410px;height:648px;overflow:hidden;border-radius:28px;background:#0f0a1a}.bg{position:absolute;width:410px;top:0;left:0}.dim{filter:brightness(.38)}
.sn{position:absolute;left:50%;transform:translateX(-50%);bottom:134px;white-space:nowrap;display:flex;align-items:center;gap:10px;padding:12px 18px 12px 16px;border-radius:99px;background:#261a40;border:1px solid rgba(201,167,255,.28);box-shadow:0 10px 30px #000b;font-size:14.5px;font-weight:600}.sn a{margin-left:8px}a{color:#c9a7ff;font-weight:600}
.s{position:absolute;top:196px;bottom:0;width:100%;background:linear-gradient(#251a40,#150e26);border-radius:30px 30px 0 0;border-top:1px solid #ffffff1f;padding:12px 0}.g{width:38px;height:4px;border-radius:9px;background:#ffffff40;margin:0 auto 18px}h1{font-size:24px;font-weight:600;padding:0 22px 14px}
.t{display:flex;gap:22px;padding:0 22px;font-size:15px;color:#a49db5;font-weight:600}.t span{padding-bottom:9px}.t .on{color:#fff;border-bottom:2.5px solid #c9a7ff}.t em{font-style:normal;font-size:12px;color:#c9a7ff;margin-left:3px}
.sw{display:flex;align-items:center;padding:20px 22px 16px}.x{flex:1;min-width:0}b{display:block;font-size:16px;font-weight:600}i{font-style:normal;display:block;font-size:13px;color:#a49db5;margin-top:3px}u{width:50px;height:30px;border-radius:99px;background:#c9a7ff;display:flex;justify-content:end;align-items:center;padding:4px}q{width:22px;height:22px;border-radius:99px;background:#24123f;quotes:none}
.ln{height:1px;background:#ffffff14;margin:0 22px 8px}.r{display:flex;align-items:center;gap:14px;padding:10px 22px}.st{display:flex;width:84px}.st img{width:42px;height:62px;object-fit:cover;border-radius:9px;position:relative;box-shadow:0 0 0 2px #1d1434}.st img+img{margin-left:-21px;filter:brightness(.8)}.r a{font-size:15px}'''
open('m.html','w').write(f'<meta charset=utf8><style>{C}</style>{H}')
with sync_playwright() as p:
    b=p.chromium.launch(); g=b.new_page(viewport={'width':856,'height':668},device_scale_factor=2); g.goto('file:///tmp/m2/m.html'); g.wait_for_timeout(300); g.screenshot(path='/tmp/m/hide-repeat-rows-mockup.png')
