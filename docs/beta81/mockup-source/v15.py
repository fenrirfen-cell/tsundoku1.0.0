y=open('v14.py').read(); exec(y[:y.index("shoot(")])
P['h2']=P['home']
house=f'<div class="tab" style="padding:0 17px"><span style="width:26px;height:26px">{ic("home")}</span></div>'
sel=lambda x:tb(x).replace('class="tab "','class="tab" style="border:2.5px solid #FF5C63;color:#FF5C63"')
def page(x,col,body,o):
    t='<span style="display:inline-flex;align-items:center;gap:12px">'+x[2]+f'<b style="width:14px;height:14px;border-radius:7px;background:#4CC27A;display:inline-block"></b></span>'
    return glow(col,60)+head(t)+f'<div style="position:absolute;top:166px;left:0;right:0"><div style="display:flex;gap:11px;overflow:hidden;padding-left:20px">{house}{sel(x)}{o}</div>{body}</div>'+fade+isl("Home")
hD=lambda t:f'<div class="ha" style="display:flex;align-items:center"><h3>{t}</h3><div class="pill" style="margin-left:auto;padding-left:18px">All{go}</div></div>'
bigc=lambda k,a,s,p,c:f'<div style="display:flex;gap:14px;padding:0 20px"><div class="big" style="background:{c}"><div style="flex:1;display:flex;flex-direction:column"><h3 style="font-size:28px">{N[k]}</h3><div style="font-size:18.5px;color:#ffffffb0;margin-top:3px">{a}</div><div style="font-size:18.5px;line-height:26px;color:#ffffffd8;margin-top:10px">{s}</div><div style="font-size:18.5px;margin-top:auto"><span class="sc" style="font-weight:700">★ {p}%</span>  ·  Ongoing</div></div>{cv(k,N[k],150,220)}</div><div class="big" style="background:linear-gradient(120deg,#3a2f55,#2b2330)"></div></div>'
SX=lambda a:'<div class="sec">'+a+'</div>'
p1=page(X,"linear-gradient(90deg,#17605f,#24406e)",SX(hD("Popular")+bigc(2,"Ines Park","A lighthouse keeper finds out that every ship she saved comes from tomorrow.",84,"linear-gradient(120deg,#1f5552,#22303a)"))+SX(hD("Just updated")+'<div class="pan">'+rows+'</div>'+dots),tb(S1[0])+tb(S1[1]))
gen='<div style="display:flex;gap:10px;padding:0 20px 16px">'+''.join(f'<div style="height:52px;border-radius:26px;padding:0 20px;display:flex;align-items:center;font-size:19px;font-weight:600;border:{"2.5px solid #FF5C63;color:#FF5C63" if i==0 else "1.5px solid #ffffff24"};background:#17171a">{t}</div>' for i,t in enumerate(("Action","Romance","Fantasy","Comedy","Drama")))+'</div>'
p2=page(S1[0],"linear-gradient(90deg,#4b4f7a,#7a3b52)",SX(hD("Hot now")+covs(lst))+SX(hD("Latest updates")+'<div class="pan">'+r(5,"Jonas Reed","Ch. 64","8 min")+r(6,"Aya Morin","Ch. 212","20 min")+r(3,"Tom Vale","Ch. 38","1 hr")+r(0,"Mira Holt","Ch. 120","2 hr")+'</div>'+dots)+SX(hD("Genres")+gen),tb(X)+tb(S1[1]))
shoot('v15.html',f("Home","Plugin name in the button (A)",A)+f("Comix page","Same look. The plugin name is already on top",p1)+f("Weeb Central page","Every source and plugin gets it",p2),'/home/claude/beta79/every-source-page.png')
