w=open('v16.py').read(); exec(w[:w.index("shoot('v16a")])
css+='''.lead{position:relative;overflow:hidden;border-radius:30px 30px 0 0;height:236px}.lead .bg{position:absolute;inset:-60px;filter:blur(38px) saturate(1.25);opacity:.75}.lead .sh{position:absolute;inset:0;background:linear-gradient(90deg,#0a0a0b55,#0a0a0b99),linear-gradient(#0a0a0b00 55%,#151517)}
.lead .in{position:relative;display:flex;gap:20px;padding:20px}.pan2{margin:0 20px;border-radius:30px;background:#151517;border:1.5px solid #ffffff14;overflow:hidden;box-shadow:0 18px 40px #00000080}
.nw{display:inline-flex;height:34px;border-radius:17px;padding:0 14px;align-items:center;font-size:17.5px;font-weight:700;background:#ffffff26}
.l2{display:flex;align-items:center;gap:16px;padding:10px 20px}.l2 b{display:block;font-size:22px;font-weight:650}.l2 span{font-size:18px;color:#9fa0a8}'''
def lead(k,a,s,p,q): return f'<div class="lead"><div class="bg">{cv(k,"",700,360)}</div><div class="sh"></div><div class="in"><div style="box-shadow:0 12px 28px #000000a0;border-radius:18px">{cv(k,N[k],136,194,"border-radius:18px")}</div><div style="flex:1;min-width:0;display:flex;flex-direction:column;height:194px"><div style="font-size:29px;font-weight:750;line-height:34px">{N[k]}</div><div style="font-size:18.5px;color:#ffffffb8;margin-top:3px">{a}</div><div style="font-size:18px;line-height:25px;color:#ffffffd0;margin-top:9px">{s}</div><div style="margin-top:auto;display:flex;align-items:center;gap:12px"><span class="nw">{p}</span><span style="font-size:18px;color:#ffffffc0">{q}</span></div></div></div></div>'
l2=lambda k,a,p,q:f'<div class="l2">{cv(k,N[k],70,98,"border-radius:13px")}<div style="flex:1;min-width:0"><b>{N[k]}</b><span>{a}</span></div><div style="text-align:right"><div style="font-size:19px;font-weight:700">{p}</div><span style="font-size:17px">{q}</span></div></div>'
def pan2(L,*ls): return '<div class="pan2">'+lead(*L)+''.join(l2(*x) for x in ls)+'<div style="height:10px"></div></div>'
def cov2(k,n): return f'<div style="flex:none;width:190px;position:relative"><div style="border-radius:22px;box-shadow:0 14px 28px #00000090">{cv(k,N[k],190,272,"border-radius:22px")}</div><div style="position:absolute;left:0;right:0;top:172px;height:100px;border-radius:0 0 22px 22px;background:linear-gradient(#0000,#000000c8)"></div><span style="position:absolute;left:14px;top:234px;font-size:18px;font-weight:700"><i class="sc" style="font-style:normal;margin:0;display:inline">★</i> {n}%</span><b style="display:block;font-size:20px;margin-top:11px;white-space:nowrap;overflow:hidden">{N[k]}</b></div>'
c2='<div style="display:flex;gap:15px;padding:0 20px">'+cov2(0,88)+cov2(5,81)+cov2(6,79)+cov2(3,90)+'</div>'
L=(2,"Ines Park","A lighthouse keeper finds out every ship she saved comes from tomorrow.","Ch. 48","12 min ago")
R=[(7,"Leo Marsh","Ch. 13","1 hr"),(8,"Sana Ito","Ch. 10","3 hr"),(4,"Paul Dean","Ch. 141","5 hr")]
G="linear-gradient(90deg,#1d7d7b,#2b4a80)"
H=top(glow(G,40),SX(hA(X,"Just updated")+pan2(L,*R)+dots)+SX(hA(S1[0],"Popular")+c2))+fade+isl("Home")
Q=page(X,"linear-gradient(90deg,#a4553f,#4a3a6a)",SX(hD("Popular")+c2)+SX(hD("Just updated")+pan2(L,*R)+dots),tb(S1[0])+tb(S1[1]))
shoot('v17.html',f("Home, better","The first book is big, the next three under it",H)+f("Source room, better","Bigger covers, rating on the cover",Q),'/home/claude/beta79/better-look.png')
from PIL import Image
p='/home/claude/beta79/better-look.png';i=Image.open(p).convert('RGB');i.crop((0,0,i.width*2//3+8,i.height)).save(p)
