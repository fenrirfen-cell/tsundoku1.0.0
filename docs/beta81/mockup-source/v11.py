s=open('v9.py').read(); exec(s[:s.index("chk=tabs")])
css+='''body{width:660px!important;display:block!important;padding:26px 24px 34px!important;background:#0A0A0B!important}.big{width:612px;height:276px;margin-bottom:34px}.q{font-size:25px;font-weight:700}.q small{display:block;font-size:19px;color:#b4b5ba;font-weight:400;margin:5px 0 14px}.sk{height:13px;border-radius:7px;background:#ffffff1f;margin-top:13px}.gt{display:inline-flex;height:42px;border-radius:21px;background:#ffffff1c;align-items:center;padding:0 16px;font-size:18px;font-weight:600;margin:0 8px 8px 0}'''
def card(k,name,bg,body,foot): return f'<div class="big" style="background:{bg}"><div style="flex:1;display:flex;flex-direction:column"><h3 style="font-size:28px">{name}</h3>{body}<div style="font-size:19px;color:#ffffffd0;margin-top:auto">{foot}</div></div>{cv(k,name,162,234)}</div>'
q=lambda t,u:f'<div class="q">{t}<small>{u}</small></div>'
b1="linear-gradient(120deg,#5a3a35,#2b2a38)"; b2="linear-gradient(120deg,#4a2a1a,#2b2620)"
story='<div style="font-size:19.5px;line-height:28px;color:#ffffffd8;margin-top:10px">The last trees on earth are made of metal, and one of them just bloomed. Mira is the only one who heard it.</div>'
h=q("First second","You can tell it is loading")+card(0,"Iron Orchard",b1,'<div class="sk" style="width:95%;margin-top:22px"></div><div class="sk" style="width:88%"></div><div class="sk" style="width:60%"></div>',"")+q("Then","The story comes in, and is saved for next time")+card(0,"Iron Orchard",b1,story,"☆ 88%  ·  Ongoing")+q("No story anywhere","It shows what we do know, never an empty card")+card(4,"Saint of Rust",b2,'<div style="margin-top:16px"><span class="gt">Action</span><span class="gt">Drama</span></div><div style="font-size:20px;color:#ffffffd8;margin-top:6px">Newest: chapter 141</div>',"Ongoing")
shoot('v11.html',h,'/home/claude/beta79/story-on-cards.png')
from PIL import Image
im=Image.open('/home/claude/beta79/story-on-cards.png').convert('RGB'); im=im.crop((0,0,660,min(im.height,1180))); im.save('/home/claude/beta79/story-on-cards.png')
D='/home/claude/beta79/library/docs/beta81/'; im.save(D+'story-on-cards.webp',quality=84)
