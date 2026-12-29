from PIL import Image
im=Image.open('/mnt/user-data/uploads/6c16b25d-image.jpg').convert('RGB'); im=im.resize((824,round(im.height*824/im.width)),Image.LANCZOS)
im.crop((0,0,824,740)).save('b0.png'); im.crop((0,0,824,118)).save('b1.png'); im.crop((0,262,824,740)).save('b2.png')
im.crop((257,152,301,196)).save('i1.png'); im.crop((588,152,633,196)).save('i2.png')
open('c2.html','w').write('''<meta charset=utf8><style>*{box-sizing:border-box;margin:0}body{background:#2b2c30;font-family:Roboto,sans-serif;color:#F5F6F8;width:884px;padding:26px 30px}p{font-size:30px;font-weight:700;margin:0 0 14px}.b{width:824px;height:690px;overflow:hidden;border-radius:30px;background:#0A0A0B;margin-bottom:30px}.b img{display:block}
.c{display:flex;gap:14px;padding:12px 24px 0;overflow:hidden;height:88px}.c span{flex:none;height:68px;border-radius:34px;border:2px solid #ffffff2a;background:#19191B;display:flex;align-items:center;gap:11px;padding:0 24px 0 18px;font-size:27px;font-weight:600}.c .y{border:3px solid #FF5C63;color:#FF5C63}.c img{width:36px;height:36px;border-radius:9px}.c i{font-style:normal;width:36px;height:36px;border-radius:9px;background:#2a3f5c;color:#fff;display:flex;align-items:center;justify-content:center;font-size:22px;font-weight:800}</style>
<p>Now</p><div class="b"><img src="b0.png"></div><p>Smaller</p><div class="b"><img src="b1.png"><div class="c"><span class="y"><svg width="32" height="32" viewBox="0 0 24 24" fill="#FF5C63"><path d="M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z"/></svg>Home</span><span><i>A</i>AniList</span><span><img src="i1.png">Weeb Central</span><span><img src="i2.png">BatCave</span></div><img src="b2.png" style="margin-top:16px"></div>''')
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch(); g=b.new_page(viewport={'width':884,'height':1560}); g.goto('file:///tmp/m2/c2.html'); g.screenshot(path='/home/claude/beta79/smaller-source-buttons.png'); b.close()
