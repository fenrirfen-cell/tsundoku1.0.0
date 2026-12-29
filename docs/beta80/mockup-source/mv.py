src=open('/tmp/m2/y.py').read(); exec(src[:src.index("one=h(")])
css=css.replace('width:2004px','width:2004px;flex-wrap:wrap').replace('</style>','''.h em{color:#FF5C63!important}.pg{display:flex;gap:8px;justify-content:center;position:absolute;top:62px;left:0;right:0}.pg i{width:44px;height:5px;border-radius:3px;background:#ffffff26}.pg .y{background:#FF5C63}.skip{position:absolute;top:44px;right:26px;font-size:21px;color:#d5d6da;font-weight:600}
.st1{position:absolute;top:110px;left:26px;right:26px}.st1 h2{font-size:38px;text-align:center;margin:10px 0 6px}.st1 h4{font-size:21px;font-weight:400;color:#b4b5ba;text-align:center;margin-bottom:22px;line-height:29px}.st1 h3{font-size:18px;color:#b4b5ba;margin:22px 4px 10px;font-weight:600}.big{width:104px;height:104px;border-radius:30px;background:#19191B;border:1.5px solid #ffffff22;margin:0 auto 12px;display:flex;align-items:center;justify-content:center;font-size:48px;color:#FF5C63}
.op{display:flex;gap:14px}.op div{flex:1;border-radius:24px;background:#19191B;border:1.5px solid #ffffff1c;padding:18px 8px 14px;text-align:center;font-size:20px;font-weight:600}.op .y{border:2.5px solid #FF5C63;color:#FF5C63}.op small{display:block;font-size:16px;color:#b4b5ba;font-weight:400}.op svg{display:block;margin:0 auto 10px}
.st1 .r{background:#19191B}.r i{width:50px!important;height:50px!important;border-radius:14px!important;font-size:24px!important}.gt{border-radius:22px;padding:9px 22px;font-size:18px;font-weight:700;background:#F5F6F8;color:#17171A;flex:none!important}.gt.o{background:none;border:1.5px solid #ffffff44;color:#F5F6F8}.gt.rd{background:none;border:2px solid #FF5C63;color:#FF5C63}
.tg{display:inline-block!important;font-size:15px!important;color:#d5d6da!important;border:1px solid #ffffff2e;border-radius:9px;padding:2px 9px;margin:7px 6px 0 0}.tg.a{color:#FF797D!important;border-color:#FF797D66}.ck{display:flex;flex-wrap:wrap;gap:12px;justify-content:center;margin-top:20px}.ck span{height:58px;border-radius:29px;padding:0 24px;background:#19191B;border:1.5px solid #ffffff22;display:flex;align-items:center;font-size:21px;font-weight:600}.ck .y{border:2.5px solid #FF5C63;color:#FF5C63}</style>''')
def r(t,s,e,g=''): return f'<div class="r">{g}<div><b>{t}</b><small>{s}</small></div>{e}</div>'
def ic(c,b="#2a3f5c"): return f'<i style="background:{b}">{c}</i>'
def setup(n,b,btn): return '<div class="pg">'+''.join(f'<i class="{"y" if k<n else ""}"></i>' for k in range(5))+f'</div><div class="skip">Skip</div><div class="st1">{b}</div><div class="done">{btn}</div>'
get='<span class="gt">Get</span>'; got='<span class="gt o">✓ Added</span>'
def bars(rows,cols,w,hh,c="#ffffff44"): return f'<svg width="{cols*(w+5)}" height="{rows*(hh+5)}">'+''.join(f'<rect x="{x*(w+5)}" y="{y*(hh+5)}" width="{w}" height="{hh}" rx="3" fill="{c}"/>' for x in range(cols) for y in range(rows))+'</svg>'
R="#FF5C63"
css=css.replace('</style>','''.h em{color:#FF5C63!important}.rw .h{padding:20px 22px 11px;font-size:26px}.rw .row{gap:14px;padding-left:22px}.rw .bk{width:176px}.rw .bk b{white-space:normal;height:auto;max-height:50px;line-height:25px;font-size:19.5px;font-weight:500;color:#d5d6da;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical}.rw small{font-size:16.5px;color:#9b9ea6;display:block;margin-top:3px}</style>''')
def chips(on): return '<div class="cs">'+''.join(f'<span class="{"y" if t==on else ""}"><i>{g}</i>{t}</span>' for g,t in (("⌂","Home"),("A","AniList"),("W",'Weeb Central'),("N","NovelArchive")))+'</div>'
N=["The Hollow Crown War","Iron Orchard","My Sword Drinks Moonlight","Garden of Rust","Second Moon Over Us","The Quiet Blade Returns","Tea at Midnight","Clockwork Hart","A Saint in Low Tide","Fog Harbor","Winter Vow","Paper Lanterns Online","The Last Ferryman","Neon Shrine","Red Kite Run","Dust Parade","Bone Compass Saga","Stray Comet","Violet Hour","Glass Ronin","Sleepless Mage Academy","Moth and Ember","The Ninth Bell","Borrowed Sky"]
css=css.replace('width:2004px','width:2004px')
def cr(t,o,sub=None): return h(t)+'<div class="row">'+''.join(f'<div class="bk">{cover(o+j,176,250,14)}<b>{N[(o+j)%24]}</b>{f"<small>{sub[j]}</small>" if sub else ""}</div>' for j in range(4))+'</div>'
def pg(b,nm='Weeb Central',o=206): return f'<div class="rw" style="position:absolute;top:{o}px;left:0;right:0">{b}</div><div style="position:absolute;top:0;left:0;right:0;height:214px;background:linear-gradient(#0A0A0B 88%,#0A0A0B00)"></div><img class="tp" src="hl.png" style="left:14px"><img class="tp" src="hrr.png" style="left:456px"><div class="ti" style="background:none">{nm}<small>{'Finds books' if nm=='AniList' else 'Online ⌄'}</small></div>{chips(nm)}<div class="fade"></div><img class="hi" src="hi.png">'

on='<span class="sw y"></span>'; off='<span class="sw"></span>'

css=css.replace('</style>','.ls{display:flex;gap:18px;padding:0 0 14px 22px}.ls>div:last-child{flex:1;padding:4px 26px 0 0}.ls b{display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden;font-size:22px;font-weight:600;line-height:28px}.ls small{font-size:18px;color:#9b9ea6;display:block;margin-top:5px}.gp{display:flex;gap:10px;padding:0 0 14px 22px;overflow:hidden}.gp span{flex:none;height:50px;padding:0 20px;border-radius:25px;font-size:20px;font-weight:600;background:#19191B;border:1.5px solid #ffffff22;display:flex;align-items:center}.gp .y{border:2.5px solid #FF5C63;color:#FF5C63}</style>')
def cv(i,t,ch): return f'<div class="ls">{cover(i,78,112,11)}<div><b>{t}</b><small>{ch}</small></div></div>'
def lst(t,rows): return h(t)+''.join(cv(*x) for x in rows)
def covers(o,n=4,sub=None): return '<div class="row">'+''.join(f'<div class="bk">{cover(o+j,176,250,14)}<b>{N[(o+j)%24]}</b>{f"<small>{sub[j]}</small>" if sub else ""}</div>' for j in range(n))+'</div>'
def gn(t,L,o): return h(t)+'<div class="gp">'+''.join(f'<span class="{"y" if i==0 else ""}">{x}</span>' for i,x in enumerate(L))+'</div>'+covers(o)
L4=[(9,"Fog Harbor and the Girl Who Counted Every Single Wave","Chapter 16 · 3h"),(10,"Winter Vow","Chapter 27 · 3h"),(11,"Paper Lanterns Online","Chapter 120 · 3h"),(12,"The Last Ferryman","Chapter 93 · 3h")]
w1=pg(h("Recommended")+'<div class="row">'+card(0,lib=True)+card(1)+'</div>'+lst("Recently updated",L4))
w2=pg(cr("Hot updates",1,["Chapter 257 · 7h","Chapter 124 · 9h","Chapter 640 · 9h","Chapter 289"])+gn("Genres",["Action","Adventure","Comedy","Drama","Fantasy"],14))
n1=pg(h("Trending")+'<div class="row">'+card(2)+card(3)+'</div>'+cr("Top rated",5)+h("Recently added"),"NovelArchive")
blk=pg('<div style="margin:120px 40px 0;text-align:center"><svg width="92" height="92" viewBox="0 0 24 24" fill="none" stroke="#8d8f96" stroke-width="1.4"><path d="M12 3 4 6v6c0 5 3.5 8 8 9 4.500-1 8-4 8-9V6z"/><path d="M9 12l2 2 4-4"/></svg><div style="font-size:31px;font-weight:700;margin:16px 0 10px">This site wants a quick check</div><div style="font-size:21px;line-height:30px;color:#b4b5ba">It wants to know you are a person. Do the check once and the books load.</div><div style="margin:28px auto 0;width:320px;height:72px;border-radius:36px;background:#F5F6F8;color:#17171A;font-size:23px;font-weight:700;display:flex;align-items:center;justify-content:center">Open the check</div><div style="margin-top:22px;font-size:20px;color:#d5d6da;font-weight:600">Try again</div></div>',"NovelArchive").replace("Online ⌄","Needs a check ⌄")
bar='<div class="fade"></div><img class="hi" src="hi.png">'
def head(t,a="＋"): return f'<div style="height:46px"></div><div class="top"><span>‹</span>{t}<span>{a}</span></div>'
arr='<span class="g">›</span>'

css=css.replace('</style>','.ic{flex:none!important;border-radius:22px;overflow:hidden;display:flex;align-items:center;justify-content:center;font-weight:800;color:#fff}.ic img{width:100%;height:100%;object-fit:cover}.sum{margin:20px 22px 0;border-radius:28px;background:#19191B;border:1.5px solid #ffffff1c;padding:20px 24px;display:flex;align-items:center;gap:18px}.sum b{font-size:25px;display:block}.sum small{font-size:18px;color:#b4b5ba}.sum>div:first-child{flex:1}.dt{display:inline-block;width:11px;height:11px;border-radius:6px;margin-right:8px;vertical-align:1px}.lb{font-size:19px;color:#b4b5ba;font-weight:600;margin:22px 26px 10px}.ca{margin:0 22px 14px;border-radius:28px;padding:18px;border:1.5px solid #ffffff1f}.ca .t{display:flex;align-items:center;gap:16px}.ca .t>div:nth-child(2){flex:1}.ca b{font-size:24px;display:block}.ca small{font-size:17.5px;color:#ffffffbb}.st{display:flex;gap:9px;margin-top:15px}.gd{display:flex;flex-wrap:wrap;gap:14px;padding:0 22px}.gd>div{width:281px;border-radius:28px;padding:20px;border:1.5px solid #ffffff1c;background:#19191B;height:226px;position:relative}.gd b{font-size:22px;display:block;margin-top:14px;white-space:nowrap}.gd small{font-size:17px;color:#b4b5ba}.gd .gt,.gd .g2{position:absolute;right:16px;top:20px}.box{margin:0 22px;border-radius:28px;background:#19191B;border:1.5px solid #ffffff1c;overflow:hidden}.box .q{display:flex;align-items:center;gap:18px;padding:16px 20px;border-bottom:1.5px solid #ffffff10}.box .q>div:nth-child(2){flex:1}.box b{font-size:23px;display:block}.box small{font-size:17.5px;color:#b4b5ba}</style>')
G="#4CC38A"; Y="#F2B84B"; Z="#8d8f96"
S=[("Weeb Central","Manga",'<img src="xw.png">',"#23233a","#1b1b2a",G,"Online",40,0),("NovelArchive","Novels","N","#3b2f5e","#292142",G,"Online",50,1),("BatCave","Comics",'<img src="xb.png">',"#3a3b3f","#28292c",Y,"Slow",60,0),("Quiet Pages","Manga · Mature","Q","#5a2f3e","#3d212b",G,"Online",70,0),("Paper Boat","Novels","P","#2c4d5a","#1f3640",Z,"Turned off",80,0)]
def icon(x,z,bg): return f'<div class="ic" style="width:{z}px;height:{z}px;background:{bg};font-size:{z//2}px;border-radius:{z*0.27:.0f}px">{x}</div>'
def dot(c,t): return f'<span class="dt" style="background:{c}"></span>{t}'
B={"Weeb Central":"#101018","NovelArchive":"#6d55b8","BatCave":"#c9c9c9","Quiet Pages":"#a34a63","Paper Boat":"#3f8199"}
upb='<span class="gt">Update</span>'; more='<span style="font-size:28px;color:#ffffffaa">⋯</span>'
def A():
    o=head("Extensions")+f'<div class="sum"><div><b>5 extensions</b><small>{dot(G,"3 online")} &nbsp; {dot(Y,"1 slow")}</small></div><span class="gt">Update 1</span></div><div style="height:16px"></div>'
    for n,k,x,c1,c2,d,t,i,u in S[:4]:
        o+=f'<div class="ca" style="background:linear-gradient(120deg,{c1},{c2})"><div class="t">{icon(x,72,B[n])}<div><b>{n}</b><small>{k} &nbsp;·&nbsp; {dot(d,t)}</small></div>{upb if u else more}</div><div class="st">'+''.join(cover(i+j,78,108,11) for j in range(6))+'</div></div>'
    return o+bar
def Bb():
    o=head("Extensions")+f'<div class="lb">Yours</div><div class="gd">'
    for n,k,x,c1,c2,d,t,i,u in S:
        o+=f'<div style="background:linear-gradient(140deg,{c1},{c2})">{icon(x,84,B[n])}<b>{n}</b><small>{k}<br>{dot(d,t)}</small>{upb if u else ""}</div>'
    return o+'<div style="border-style:dashed;border-color:#ffffff33;background:none;display:flex;flex-direction:column;align-items:center;justify-content:center"><span style="font-size:46px;line-height:50px;color:#FF5C63">＋</span><b style="margin-top:8px">Add more</b></div></div>'+bar
def Cc():
    def q(e,btn=None):
        n,k,x,c1,c2,d,t,i,u=e
        return f'<div class="q">{icon(x,68,B[n])}<div><b>{n}</b><small>{k} &nbsp;·&nbsp; {dot(d,t)}</small></div>{btn or arr}</div>'
    return head("Extensions")+'<div class="lb">Update ready</div><div class="box">'+q(S[1],upb)+'</div><div class="lb">Manga and comics</div><div class="box">'+q(S[0])+q(S[2])+q(S[3])+'</div><div class="lb">Novels</div><div class="box">'+q(S[4])+'</div><div class="lb">Get more</div><div class="box"><div class="q">'+icon("＋",68,"#2a2b30")+'<div><b>Browse extensions</b><small>632 in your stores</small></div>'+arr+'</div></div>'+bar

css=css.replace('</style>','.mr{display:flex;align-items:center;gap:18px;height:78px;font-size:23px;font-weight:600;border-bottom:1.5px solid #ffffff10}.mr span{width:34px;font-size:26px;color:#b4b5ba;text-align:center}.two{position:absolute;left:26px;right:26px;bottom:30px;display:flex;gap:14px}.two div{flex:1;height:76px;border-radius:38px;display:flex;align-items:center;justify-content:center;font-size:23px;font-weight:700;border:1.5px solid #ffffff44}.two .d{border:2.5px solid #FF5C63;color:#FF797D}.hd3{display:flex;align-items:center;gap:18px;margin-bottom:14px}.hd3 b{font-size:28px;display:block}.hd3 small{font-size:18px;color:#b4b5ba}.pk{width:46px;height:46px;border-radius:23px;border:2.5px solid #ffffff66;flex:none;display:flex;align-items:center;justify-content:center;font-size:24px;font-weight:800}.pk.y{background:#F5F6F8;border-color:#F5F6F8;color:#17171A}</style>')
W=icon('<img src="xw.png">',76,B["Weeb Central"])
def m(a,b,c=''): return f'<div class="mr" style="{c}"><span style="{c}">{a}</span>{b}</div>'
def sh(hh,b): return A()+f'<div class="dim" style="background:#000000b0"></div><div class="sh" style="top:auto;height:{hh}px"><div class="gr"></div>{b}</div>'

def cardx(e,style='',end=None):
    n,k,x,c1,c2,d,t,i,u=e
    return f'<div class="ca" style="background:linear-gradient(120deg,{c1},{c2});{style}"><div class="t">{icon(x,72,B[n])}<div><b>{n}</b><small>{k} &nbsp;·&nbsp; {dot(d,t)}</small></div>{end or (upb+more if u else more)}</div><div class="st">'+''.join(cover(i+j,78,108,11) for j in range(6))+'</div></div>'
TR='<svg width="38" height="38" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"><path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v5M14 11v5"/></svg>'
PW='<svg width="38" height="38" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"><path d="M12 3v8M7 6a8 8 0 1 0 10 0"/></svg>'

S=[("Weeb Central","Manga",'<img src="xw.png">',"#34346a","#17172a",G,"Online",40,0),("NovelArchive","Novels","N","#54408c","#211a36",G,"Online",50,1),("BatCave","Comics",'<img src="xb.png">',"#4b4d54","#1d1e21",Y,"Slow",60,0),("Quiet Pages","Manga · Mature","Q","#7c3a50","#2c181f",G,"Online",70,0)]
css=css.replace('</style>','.k{position:relative;height:216px;border-radius:32px;overflow:hidden;box-shadow:0 14px 34px #000a, inset 0 1.5px 0 #ffffff24}.k .in{position:absolute;left:20px;top:20px;display:flex;align-items:center;gap:16px;z-index:2}.k b{font-size:25px;display:block;white-space:nowrap}.k small{font-size:17.5px;color:#ffffffc4;white-space:nowrap}.k .cz{position:absolute;left:20px;bottom:-26px;display:flex;gap:10px}.k .cz>div{box-shadow:0 6px 16px #0008}.k .fd2{position:absolute;inset:0}.k .rt{position:absolute;right:18px;top:32px;display:flex;align-items:center;gap:16px;z-index:2}.lay{position:relative;margin:0 20px 16px}.rb{width:78px;height:78px;border-radius:39px;display:flex;align-items:center;justify-content:center}.rl{font-size:17px;font-weight:600;margin-top:9px;text-align:center}</style>')
def K(e,w=580,extra='',rt=None,dim=''):
    n,k,x,c1,c2,d,t,i,u=e
    r_=rt if rt is not None else (upb+more if u else more)
    return f'<div class="k" style="width:{w}px;background:radial-gradient(130% 150% at 0% 0%,{c1},{c2} 75%);{extra}"><div class="cz">'+''.join(cover(i+j,92,134,13) for j in range(6))+f'</div><div class="fd2" style="background:linear-gradient(90deg,transparent 62%,{c2} 100%)"></div>{dim}<div class="in">{icon(x,66,B[n])}<div><b>{n}</b><small>{k} &nbsp;·&nbsp; {dot(d,t)}</small></div></div><div class="rt">{r_}</div></div>'
def L(x): return f'<div class="lay">{x}</div>'
TR2=TR.replace('width="38" height="38"','width="34" height="34"'); PW2=PW.replace('width="38" height="38"','width="34" height="34"')
rest=''.join(L(K(e)) for e in S[1:])
def rb(ic_,t,red): return f'<div><div class="rb" style="{"background:linear-gradient(145deg,#ff7a80,#e0444c);color:#fff;box-shadow:0 8px 22px #ff5c6355" if red else "background:#2b2c31;color:#F5F6F8;box-shadow:inset 0 1.5px 0 #ffffff22"}">{ic_}</div><div class="rl" style="color:{"#FF8A8F" if red else "#d5d6da"}">{t}</div></div>'

css=css.replace('</style>','.k{height:222px;border-radius:34px}.k .cz{bottom:-18px;gap:9px}.k .in{left:22px;top:22px}.hdr{display:flex;align-items:center;justify-content:space-between;margin:22px 24px 18px}.hdr b{font-size:20px;font-weight:600;color:#d5d6da}.bed{position:absolute;inset:0;border-radius:34px;background:#121214;box-shadow:inset 0 0 0 1.5px #ffffff10, inset 0 6px 18px #000a}</style>')
IC={"NovelArchive":'<svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="1.8" stroke-linejoin="round"><path d="M12 6c-2-1.500-5-2-8-1.500V18c3-.5 6 0 8 1.500 2-1.500 5-2 8-1.500V4.500C17 4 14 4.500 12 6zM12 6v13.500"/></svg>',"Quiet Pages":'<svg width="38" height="38" viewBox="0 0 24 24" fill="#fff"><path d="M20 14.500A8.500 8.500 0 0 1 9.500 4 8.500 8.500 0 1 0 20 14.500z"/></svg>'}
S=[tuple([e[0],e[1],IC.get(e[0],e[2])]+list(e[3:])) for e in S]
def K(e,w=580,extra='',rt=None,dim=''):
    n,k,x,c1,c2,d,t,i,u=e
    r_=rt if rt is not None else (upb+more if u else more)
    return f'<div class="k" style="width:{w}px;background:radial-gradient(120% 170% at 0% 0%,{c1} 0%,{c2} 80%);{extra}"><div class="cz">'+''.join(cover(i+j,94,130,14) for j in range(6))+f'</div><div class="fd2" style="background:linear-gradient(90deg,transparent 58%,{c2}ee 100%)"></div><div class="fd2" style="background:linear-gradient(transparent 80%,{c2}cc 100%)"></div><div class="in">{icon(x,68,B[n])}<div><b>{n}</b><small>{k} &nbsp;·&nbsp; {dot(d,t)}</small></div></div><div class="rt">{r_}</div></div>'
rest=''.join(L(K(e)) for e in S[1:])
def b2(ic_,t,red,z=1.0,op=1): return f'<div style="transform:scale({z});opacity:{op}"><div class="rb" style="{"background:#4a2027;color:#FF9296" if red else "background:#2a2b30;color:#F5F6F8"};box-shadow:0 6px 16px #0009, inset 0 1.5px 0 #ffffff26">{ic_}</div><div class="rl" style="color:{"#FF9296" if red else "#d5d6da"}">{t}</div></div>'
def op(w,z,o): return L(f'<div class="bed"></div><div style="position:absolute;right:26px;top:0;height:222px;display:flex;align-items:center;gap:22px">{b2(PW2,"Turn off",0,z,o)}{b2(TR2,"Delete",1,min(1,z+.12),min(1,o+.25))}</div>'+K(S[0],w,'box-shadow:14px 0 30px #000b, inset 0 1.5px 0 #ffffff24;',''))
top_=head("Extensions")+f'<div class="hdr"><b>5 added &nbsp;·&nbsp; {dot(G,"3 online")}</b><span class="gt">Update 1</span></div>'
hand='<div style="position:absolute;left:392px;top:268px;width:76px;height:76px;border-radius:38px;background:#ffffff3a;border:3px solid #ffffffa8;z-index:5"></div><div style="position:absolute;left:330px;top:274px;font-size:48px;color:#fff;z-index:5;text-shadow:0 2px 8px #000">←</div>'
css=css.replace('</style>','.lay .k{position:relative}</style>')

bB=L(f'<div class="bed" style="background:linear-gradient(90deg,#160f11 50%,#3a191e 74%,#5a242c 100%);box-shadow:inset 0 0 0 1.5px #ff929622, inset 0 6px 20px #0009"></div><div style="position:absolute;right:0;width:150px;top:0;height:222px;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:10px;color:#FFB3B6;font-size:19px;font-weight:700">{TR.replace(chr(34)+"38"+chr(34),chr(34)+"44"+chr(34))}Delete</div>'+K(S[0],430,'box-shadow:16px 0 34px #000c, inset 0 1.5px 0 #ffffff24;',''))

PWb=PW.replace('width="38" height="38"','width="44" height="44"')
bed2='<div class="bed" style="background:linear-gradient(270deg,#101114 50%,#26282e 74%,#3a3d45 100%);box-shadow:inset 0 0 0 1.5px #ffffff1c, inset 0 6px 20px #0009"></div>'
def right(e,t): return L(bed2+f'<div style="position:absolute;left:0;width:150px;top:0;height:222px;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:10px;color:#F5F6F8;font-size:19px;font-weight:700">{PWb}{t}</div><div style="margin-left:150px">'+K(e,430,'box-shadow:-16px 0 34px #000c, inset 0 1.5px 0 #ffffff24;','')+'</div>')
def off(e):
    n,k,x,c1,c2,d,t,i,u=e
    z=(n,k,x,"#26272b","#141416",Z,"Off",i,0)
    return L(K(z,580,'','<span class="gt o" style="font-size:18px">Turn on</span>').replace('<div class="cz">','<div class="cz" style="filter:grayscale(1) brightness(.42)">').replace('<div class="in">','<div class="in" style="opacity:.72">'))
hd=lambda x,y,a: f'<div style="position:absolute;left:{x}px;top:{y}px;width:76px;height:76px;border-radius:38px;background:#ffffff3a;border:3px solid #ffffffa8;z-index:5"></div><div style="position:absolute;left:{x+(-62 if a=="←" else 88)}px;top:{y+6}px;font-size:48px;color:#fff;z-index:5;text-shadow:0 2px 8px #000">{a}</div>'
topoff=head("Extensions")+f'<div class="hdr"><b>5 added &nbsp;·&nbsp; {dot(G,"2 online")} &nbsp;·&nbsp; {dot(Z,"1 off")}</b><span class="gt">Update 1</span></div>'
msg='<div style="position:absolute;left:18px;right:18px;bottom:134px;height:76px;border-radius:38px;background:#1D1E21;border:1.5px solid #ffffff2e;display:flex;align-items:center;justify-content:space-between;padding:0 14px 0 28px;font-size:21px;font-weight:600;z-index:6"><span>Weeb Central is off</span><span style="height:50px;border-radius:25px;background:#F5F6F8;color:#17171A;padding:0 24px;display:flex;align-items:center">Undo</span></div>'

css=css.replace('</style>','.heroE{position:absolute;left:0;right:0;top:0;height:560px;overflow:hidden}.heroE .strip{position:absolute;left:-20px;top:0;display:flex;gap:12px;transform:rotate(-6deg) translateY(-34px)}.ttl{position:absolute;left:26px;right:26px;top:286px;display:flex;gap:22px;align-items:flex-end}.ttl b{font-size:36px;display:block;line-height:42px}.ttl small{font-size:19px;color:#ffffffc8}.acts{display:flex;gap:12px;margin:0 22px}.acts>div{height:72px;border-radius:36px;display:flex;align-items:center;justify-content:center;font-size:23px;font-weight:700}.stt{display:flex;margin:22px 22px 0;border-radius:28px;background:#ffffff0d;border:1.5px solid #ffffff14}.stt div{flex:1;text-align:center;padding:16px 0}.stt b{font-size:25px;display:block}.stt small{font-size:17px;color:#b4b5ba}.stt div+div{border-left:1.5px solid #ffffff12}.bx2{margin:0 22px;border-radius:28px;background:#19191B;border:1.5px solid #ffffff14;overflow:hidden}.bx2 .q{display:flex;align-items:center;gap:18px;padding:0 22px;min-height:78px;border-bottom:1.5px solid #ffffff0e}.bx2 .q:last-child{border:0}.bx2 .q>div{flex:1}.bx2 b{font-size:22px;font-weight:600;display:block}.bx2 small{font-size:17.5px;color:#b4b5ba}.bx2 .g{color:#8d8f96}</style>')
circ=lambda t: f'<span style="width:70px;height:70px;border-radius:35px;background:#0008;border:1.5px solid #ffffff2a;display:flex;align-items:center;justify-content:center;font-size:32px">{t}</span>'
def heroE(e,sub,col,gray=False):
    n,k,x,c1,c2,d,t,i,u=e; f='filter:grayscale(1) brightness(.5);' if gray else ''
    return f'<div class="heroE" style="background:{c2}"><div class="strip" style="{f}">'+''.join(cover(i+j,150,226,18) for j in range(5))+f'</div><div style="position:absolute;inset:0;background:linear-gradient(180deg,#0a0a0b88 0%,{c1}55 25%,{c2}dd 52%,#0A0A0B 92%)"></div></div><div style="position:absolute;left:20px;right:20px;top:46px;display:flex;justify-content:space-between">{circ("‹")}{circ("⋯")}</div><div class="ttl">{icon(x,112,B[n])}<div><b>{n}</b><small>{sub}</small></div></div>'
wh='background:#F5F6F8;color:#17171A'; gl='background:#ffffff17;border:1.5px solid #ffffff2e'
def q(t,s_,e): return f'<div class="q"><div><b>{t}</b>'+(f'<small>{s_}</small>' if s_ else '')+f'</div>{e}</div>'
def box(*r): return '<div class="bx2">'+''.join(r)+'</div>'
lb=lambda t: f'<div class="lb" style="margin:24px 28px 10px">{t}</div>'
strip=lambda o: '<div class="row" style="gap:12px;padding-left:22px">'+''.join(cover(o+j,128,186,14) for j in range(5))+'</div>'
st=lambda *a: '<div class="stt">'+''.join(f'<div><b>{x}</b><small>{y}</small></div>' for x,y in a)+'</div>'
body=lambda t,b: f'<div style="position:absolute;top:{t}px;left:0;right:0">{b}</div>'
on='<span class="sw y"></span>'
sw0='<span class="sw"></span>'
p1=heroE(S[0],f'Manga · English · {dot(G,"Online")}',0)+body(426,f'<div class="acts"><div style="flex:1;{wh}">Open source</div><div style="width:72px;{gl}">⚙</div></div>'+st(("14","your books"),("0.8s","speed"),("2.1","version"))+f'<div class="h" style="padding:26px 24px 12px"><span>Your books from here</span><em>›</em></div>'+strip(20)+lb("Languages")+box(q("English","",on),q("Spanish","",sw0)))+bar
sw0='<span class="sw"></span>'
p2=heroE(S[0],f'Manga · English · {dot(G,"Online")}',0).replace('class="heroE"','class="heroE" style2').replace('height:560px','height:560px')
p2='<div style="height:46px"></div><div class="top"><span>‹</span>Weeb Central<span>⋯</span></div>'+lb("Languages")+box(q("English","",on),q("Spanish","",sw0))+lb("Settings")+box(q("Image quality","Best",arr),q("Site address","weebcentral.com",arr),q("Read without history","Nothing from here is saved in History",sw0))+lb("More")+box(q("Open website","",arr),q("Its store","Manga store",arr),q("Clear its cookies","Helps when a site stops loading",arr))+f'<div class="acts" style="margin-top:22px"><div style="flex:1;{gl}">Turn off</div><div style="flex:1;background:#3a1d22;color:#FF9EA2">Delete</div></div>'+bar
p3=heroE(S[1],f'Novels · English · {dot(G,"Online")}',0)+body(426,f'<div class="acts"><div style="flex:1;{wh}">Update to 2.2</div><div style="flex:1;{gl}">Open source</div></div>'+st(("6","your books"),("1.4s","speed"),("2.1","version"))+f'<div class="h" style="padding:26px 24px 12px"><span>Your books from here</span><em>›</em></div>'+strip(28)+lb('Settings')+box(q('Site address','The one it came with',arr),q('Read without history','Nothing from here is saved in History',sw0)))+bar

css=css.replace('</style>','.cs i img{width:100%;height:100%;object-fit:cover;border-radius:7px}.bg2{flex:none;width:536px;height:262px;border-radius:34px;position:relative;overflow:hidden;box-shadow:0 14px 32px #000a, inset 0 1.5px 0 #ffffff26}.bg2 .w{position:absolute;left:24px;top:22px;bottom:20px;width:300px;display:flex;flex-direction:column}.bg2 small{font-size:18px;color:#ffffffb8}.bg2 b{font-size:29px;line-height:34px;margin:4px 0 6px}.bg2 p{font-size:19px!important;font-weight:400!important;line-height:26px;margin:0!important;color:#ffffffd4;display:-webkit-box;-webkit-line-clamp:3;-webkit-box-orient:vertical;overflow:hidden}.bg2 .z{margin-top:auto;font-size:18px;color:#ffffffd0;font-weight:600}.bg2 .c{position:absolute;right:18px;top:18px;box-shadow:0 10px 26px #000a;border-radius:18px}.sec{display:flex;justify-content:space-between;align-items:center;padding:24px 24px 14px;font-size:27px;font-weight:700}.sec em{font-style:normal;color:#FF5C63;font-size:34px;line-height:24px}.cvr{display:flex;gap:14px;padding-left:22px;overflow:hidden}.cvr>div{width:172px;flex:none}.cvr .cv{box-shadow:0 8px 20px #0009}.cvr b{display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden;font-size:20px;line-height:25px;font-weight:600;margin-top:11px}.cvr small,.lx small{font-size:17px;color:#9b9ea6;display:block;margin-top:3px}.lx{display:flex;gap:18px;align-items:center;margin:0 22px;padding:10px 0}.lx .cv{box-shadow:0 6px 14px #0009}.lx>div:last-child{flex:1}.lx b{font-size:22px;line-height:28px;font-weight:600;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}.ngo{display:flex;gap:10px;padding:0 0 16px 22px;overflow:hidden}.ngo span{flex:none;height:50px;padding:0 20px;border-radius:25px;font-size:20px;font-weight:600;background:#19191B;border:1.5px solid #ffffff1c;display:flex;align-items:center}.ngo .y{border:2.5px solid #FF5C63;color:#FF5C63}</style>')
def chips(on):
    L=[('<svg width="24" height="24" viewBox="0 0 24 24" fill="%s"><path d="M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z"/></svg>'%"#F5F6F8","Home","none"),("A","AniList","#2a3f5c"),('<img src="xw.png">',"Weeb Central","#111"),('<img src="xb.png">',"BatCave","#c9c9c9")] if on!="NovelArchive" else [('<svg width="24" height="24" viewBox="0 0 24 24" fill="#F5F6F8"><path d="M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z"/></svg>',"Home","none"),(IC["NovelArchive"].replace('width="40" height="40"','width="20" height="20"'),"NovelArchive",B["NovelArchive"]),("R","ReadNovel","#8a4b2a")]
    return '<div class="cs">'+''.join(f'<span class="{"y" if t==on else ""}"><i style="background:{b}">{g}</i>{t}</span>' for g,t,b in L)+'</div>'
SX=lambda t: f'<div class="sec"><span>{t}</span><em>›</em></div>'
def big(i,c1,c2,sm,t,p_,z,lib=False):
    tag='<u class="lib">▥ In Library</u>' if lib else ''
    return f'<div class="bg2" style="background:radial-gradient(130% 160% at 0% 0%,{c1},{c2} 85%)"><div class="w"><small>{sm}</small><b>{t}</b><p>{p_}</p><span class="z">{z}</span></div><div class="c">{cover(i,150,226,18,None,tag)}</div></div>'
def cvs(o,sub=None): return '<div class="cvr">'+''.join(f'<div>{cover(o+j,172,246,18)}<b>{N[(o+j)%24]}</b>{f"<small>{sub[j]}</small>" if sub else ""}</div>' for j in range(4))+'</div>'
def lx(i,t,c): return f'<div class="lx">{cover(i,82,116,14)}<div><b>{t}</b><small>{c}</small></div></div>'
def page(nm,b): return f'<div style="position:absolute;top:200px;left:0;right:0">{b}</div><div style="position:absolute;top:0;left:0;right:0;height:210px;background:linear-gradient(#0A0A0B 90%,#0A0A0B00)"></div><img class="tp" src="hl.png" style="left:14px"><img class="tp" src="hrr.png" style="left:456px"><div class="ti" style="background:none">{nm}<small>{dot(G,"Online")} ⌄</small></div>{chips(nm)}<div class="fade"></div><img class="hi" src="hi.png">'
b1=big(61,"#8a7350","#2e2619","Mara Quill","The Ninth Bell","When the harbor bell rings a ninth time, a clock mender finds a door that was never on the map…","☆ 88% &nbsp;·&nbsp; Ongoing",True)
b2_=big(62,"#4f679c","#1c2438","Ito Renn","Saltwater Saint","A diver…","☆ 76%")
w1=page("Weeb Central",SX("Recommended")+f'<div class="row" style="gap:16px;padding-left:22px;padding-bottom:20px">{b1}{b2_}</div>'+SX("Recently updated").replace("24px 24px 14px","0")+lx(9,"Fog Harbor and the Girl Who Counted Every Wave","Chapter 16 · 3h")+lx(10,"Winter Vow","Chapter 27 · 3h")+lx(11,"Paper Lanterns Online","Chapter 120 · 3h")+lx(12,"The Last Ferryman","Chapter 93"))
w2=page("Weeb Central",SX("Hot updates")+cvs(1,["Chapter 257 · 7h","Chapter 124 · 9h","Chapter 640 · 9h","Chapter 289"])+SX("Genres")+'<div class="ngo">'+''.join(f'<span class="{"y" if i==0 else ""}">{x}</span>' for i,x in enumerate(["Action","Adventure","Comedy","Drama","Fantasy"]))+'</div>'+cvs(14))
b3=big(63,"#8d4a45","#331b1a","Fantasy, Romance","Moth & Ember","Two rival candle makers must share one shop, one winter and one very bad secret…","☆ 81% &nbsp;·&nbsp; Finished")
n1=page("NovelArchive",SX("Trending")+f'<div class="row" style="gap:16px;padding-left:22px;padding-bottom:20px">{b3}{b2_}</div>'+SX("Top rated")+cvs(5,["☆ 92%","☆ 90%","☆ 89%","☆ 88%"])+SX("Recently added"))

def dr(L,lift,hint):
    o='<div class="cs" style="overflow:visible">'
    for g,t,b in L:
        up=t==lift
        o+=f'<span style="{"transform:translateY(-7px) scale(1.09);background:#2c2d33;border:2.5px solid #F5F6F8;box-shadow:0 14px 30px #000;z-index:9;position:relative" if up else "transform:rotate(-1.2deg)" if t!="Home" else "opacity:.45"}"><i style="background:{b}">{g}</i>{t}</span>'
    return o+'</div>'
HM=('<svg width="24" height="24" viewBox="0 0 24 24" fill="#F5F6F8"><path d="M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z"/></svg>',"Home","none"); AL=("A","AniList","#2a3f5c"); WC=('<img src="xw.png">',"Weeb Central","#111"); BC=('<img src="xb.png">',"BatCave","#c9c9c9")
def swap(pg_,new,extra=''): 
    i=pg_.index('<div class="cs">'); j=pg_.index('<div class="fade">',i); return pg_[:i]+new+extra+pg_[j:]
dimm='<div style="position:absolute;left:0;right:0;top:212px;bottom:0;background:#0a0a0bb0"></div>'
note='<div class="tip" style="top:236px"><b>Drag to move</b><p>The first ones show first. Home always stays in front.</p></div>'
finger='<div style="position:absolute;left:%dpx;top:176px;width:66px;height:66px;border-radius:33px;background:#ffffff40;border:3px solid #ffffffb0;z-index:10"></div>'
m1=swap(w1,dr([HM,AL,WC,BC],"Weeb Central",0),dimm+note+finger%400)
m2=swap(w1,dr([HM,WC,AL,BC],"Weeb Central",0),dimm+note+finger%250)
m3=swap(w1,'<div class="cs">'+''.join(f'<span class="{"y" if t=="Weeb Central" else ""}"><i style="background:{b}">{g}</i>{t}</span>' for g,t,b in (HM,WC,AL,BC))+'</div>')
open('mv.html','w').write(css+ph("1. Hold a tab",m1)+ph("2. Drag it where you want",m2)+ph("3. Let go: saved",m3))
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    br=p.chromium.launch(); g=br.new_page(viewport={'width':2004,'height':1272}); g.goto('file:///tmp/m2/mv.html'); g.screenshot(path='/home/claude/beta79/move-tabs.png'); br.close()
