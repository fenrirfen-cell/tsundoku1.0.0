w=open('v18.py').read(); exec(w[:w.index("shoot('v18")])
css+='''.zz{zoom:1.0}.key{display:flex;gap:26px;flex-wrap:wrap;padding:26px 24px}.key div{display:flex;align-items:center;gap:10px;font-size:20px;font-weight:600}.key svg{width:26px;height:26px}'''
bk=[(7,"Leo Marsh","Ch. 13","1 hr","Finished"),(2,"Ines Park","Ch. 48","2 hr","Caught up"),(6,"Aya Morin","Ch. 212","3 hr","3 new"),(8,"Sana Ito","Ch. 10","4 hr",""),(4,"Paul Dean","Ch. 141","5 hr","In Library")]
def row(k,a,p,q,t,big):
    W,H=(100,140) if big else (70,98)
    m=(tag(t).replace('class="tg"','class="tg" style="left:0;right:0;top:auto;bottom:0;height:27px;border-radius:0 0 13px 13px;padding:0;gap:4px;justify-content:center;font-size:14px"').replace('<svg','<svg style="width:15px;height:15px"') if big else dot(t))
    return f'<div class="l2" style="padding:11px 20px"><div style="position:relative;flex:none;width:{W}px;height:{H}px;overflow:hidden;border-radius:13px">{cv(k,N[k],W,H,"border-radius:13px")}{m}</div><div style="flex:1;min-width:0"><b>{N[k]}</b><span>{a}</span></div><div style="text-align:right"><div style="font-size:19px;font-weight:700">{p}</div><span style="font-size:17px">{q}</span></div></div>'
def pg(big,n):
    key='<div class="key">'+''.join(f'<div>{IC[t]}{t}</div>' for t in ("Finished","Caught up","3 new","On a break","In Library"))+'</div>'
    return top(glow(G,40),SX(hA(X,"Just updated")+'<div class="pan2" style="padding:8px 0">'+''.join(row(*b,big) for b in bk[:n])+'</div>')+('' if big else SX('<div class="ha"><h3 style="font-size:24px">What the icons mean</h3></div>'+key)))+fade+isl("Home")
shoot('v19.html',f("A. Only the icon","Covers stay the size they are",pg(False,5))+f("B. Icon and word","Covers get a bit bigger so the word fits",pg(True,5)),'/home/claude/beta79/small-covers.png')
from PIL import Image
p='/home/claude/beta79/small-covers.png';i=Image.open(p).convert('RGB');i.crop((0,0,i.width*2//3+8,i.height)).save(p)
