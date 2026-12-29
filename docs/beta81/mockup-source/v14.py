z=open("v13.py").read(); exec(z[:z.index("up=top(")])
css+='''.ha{margin:0 22px 16px}.ha h3{font-size:32px;line-height:38px}.sm{width:26px;height:26px;border-radius:8px;font-style:normal;font-weight:800;font-size:15px;color:#fff;display:inline-flex;align-items:center;justify-content:center;flex:none}
.pill{height:46px;border-radius:23px;background:#ffffff14;border:1.5px solid #ffffff1f;display:flex;align-items:center;gap:9px;padding:0 13px 0 10px;font-size:18.5px;font-weight:600}.pill svg{width:20px;height:20px}'''
si=lambda x:f'<i class="sm" style="background:{x[1]}">{x[0]}</i>'
arr=f'<span style="width:30px;height:30px;margin-left:8px;display:inline-flex">{go}</span>'
hA=lambda x,t:f'<div class="ha" style="display:flex;align-items:center"><h3>{t}</h3><div class="pill" style="margin-left:auto">{si(x)}{x[2]}{go}</div></div>'
hB=lambda x,t:f'<div class="ha"><div style="display:flex;align-items:center"><h3>{t}</h3>{arr}</div></div>'
hC=lambda x,t:f'<div class="ha" style="display:flex;align-items:center"><h3>{t}</h3>{arr}</div>'
rows=r(2,"Ines Park","Ch. 48","12 min")+r(7,"Leo Marsh","Ch. 13","1 hr")+r(8,"Sana Ito","Ch. 10","3 hr")+r(4,"Paul Dean","Ch. 141","5 hr")
lst=[(0,"☆ 88%"),(5,"☆ 81%"),(6,"☆ 79%"),(3,"☆ 90%")]
g=glow("linear-gradient(90deg,#17605f,#24406e)",60)
A=top(g,'<div class="sec">'+hA(X,"Just updated")+'<div class="pan">'+rows+'</div>'+dots+'</div><div class="sec">'+hA(S1[0],"Popular")+covs(lst)+'</div>')+fade+isl("Home")
foot=lambda x:f'<div style="display:flex;align-items:center;justify-content:center;gap:10px;height:62px;border-top:1.5px solid #ffffff14;font-size:19px;color:#c9cad0;font-weight:600">{si(x)}See all on {x[2]}</div>'
B=top(g,'<div class="sec">'+hB(X,"Just updated")+'<div class="pan">'+rows+foot(X)+'</div>'+dots+'</div><div class="sec">'+hB(S1[0],"Popular")+covs(lst)+'</div>')+fade+isl("Home")
def badge(h,x): return h.replace('</svg></div>','</svg><i class="sm" style="position:absolute;left:7px;bottom:7px;box-shadow:0 0 0 3px #000000a0;background:%s">%s</i></div>'%(x[1],x[0]))
C=top(g,'<div class="sec">'+hC(X,"Just updated")+'<div class="pan">'+badge(rows,X)+'</div>'+dots+'</div><div class="sec">'+hC(S1[0],"Popular")+badge(covs(lst),S1[0])+'</div>')+fade+isl("Home")
shoot('v14.html',f("A. One button","Icon and name in the button that opens it all",A)+f("B. Under the books","The name is at the bottom of the list",B)+f("C. Only the icon","A small icon on each cover, no name",C),'/home/claude/beta79/plugin-name-spots.png')
