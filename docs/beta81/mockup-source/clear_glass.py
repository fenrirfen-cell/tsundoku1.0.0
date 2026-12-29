from PIL import Image, ImageFilter, ImageDraw, ImageFont
import numpy as np, glob
from scipy.ndimage import map_coordinates, gaussian_filter
fr=np.asarray(Image.open('/tmp/gl/f1.35.png').convert('RGB')).astype(float)/255
W=1080; H=1010; X0,Y0,X1,Y1=31,800,1049,987; R=93
nav=fr[1585:1708]; bg=fr[0:H].copy()
ic=Image.open('/tmp/gl/icons.png').resize((X1-X0,Y1-Y0),Image.LANCZOS); ic=np.asarray(ic).astype(float)/255
yy,xx=np.mgrid[0:H,0:W].astype(float)
cx=np.clip(xx,X0+R,X1-R); cy=np.clip(yy,Y0+R,Y1-R); dx,dy=xx-cx,yy-cy; r=np.hypot(dx,dy)+1e-6
d=R-r; inside=np.clip(d+.5,0,1); nx,ny=dx/r,dy/r
def glass(blur,tint,lens,fade,shadow=.0,rim=.6):
    b=bg.copy()
    if fade: 
        g=np.clip((yy-(Y0-70))/260,0,1)[...,None]*fade; b=b*(1-g)+0.04*g
    src=np.stack([gaussian_filter(b[...,c],blur) if blur else b[...,c] for c in range(3)],-1)
    k=np.clip(1-d/46,0,1)**2*lens
    q=np.stack([map_coordinates(src[...,c],[yy-ny*k,xx-nx*k],order=1,mode='nearest') for c in range(3)],-1)
    lum=q.mean(-1,keepdims=True); q=np.clip(lum+(q-lum)*1.12,0,1)
    q=q*(1-tint)+np.array([.055,.055,.065])*tint
    sh=gaussian_filter(inside,16); sh=np.roll(sh,8,0)*(1-inside); b=b*(1-.38*sh[...,None])
    edge=np.exp(-((d-1.6)/1.5)**2)*inside; ang=.5+.5*(-(nx*.55+ny*.83)); hi=edge*(.35+.65*np.abs(2*ang-1))*rim
    inner=np.exp(-d/9)*inside*.16
    o=b*(1-inside[...,None])+q*inside[...,None]; w=np.clip(hi+inner*(ang>.4),0,1)[...,None]; o=o*(1-w)+w
    a=np.zeros((H,W)); col=np.ones((H,W,3)); a[Y0:Y1,X0:X1]=ic[...,3]; col[Y0:Y1,X0:X1]=ic[...,:3]
    if shadow:
        s=np.clip(gaussian_filter(a,7)*2.1,0,1)*shadow; o=o*(1-s[...,None])
        gray=(col.max(-1)-col.min(-1))<.12; col[gray]=np.maximum(col[gray],.97)
    o=o*(1-a[...,None])+col*a[...,None]
    return Image.fromarray((np.clip(np.vstack([o,nav]),0,1)*255).astype('uint8'))
V=[("Now","Dark, you can't see through it",glass(26,.80,0,.55,0,.35)),
   ("A. Clear glass","A little soft, so the words stay easy to read",glass(5,.26,30,0,.55)),
   ("B. Crystal clear","No blur at all, the edges bend like real glass",glass(0,.12,38,0,.8,.75))]
F=lambda z:ImageFont.truetype([p for p in glob.glob('/usr/share/fonts/**/*.ttf',recursive=True) if 'DejaVuSans-Bold.ttf' in p][0],z)
try: fb=lambda z:ImageFont.truetype(sorted(p for p in glob.glob('/usr/share/fonts/**/*',recursive=True) if 'oboto' in p and 'old' in p and p.endswith('ttf'))[0],z); fb(20)
except Exception: fb=F
h=H+123; c0=520 # only the lower part: that's where the island is
P=[]; 
for t,u,i in V:
    c=i.crop((0,c0,W,h)); p=Image.new('RGB',(W+80,h-c0+170),(43,44,49)); dr=ImageDraw.Draw(p); dr.text((42,24),t,font=fb(46),fill='white'); dr.text((42,88),u,font=fb(30),fill=(180,181,186))
    m=Image.new('L',c.size,0); ImageDraw.Draw(m).rounded_rectangle((0,0,c.width,c.height),44,fill=255); p.paste(c,(40,140),m); P.append(p)
o=Image.new('RGB',(P[0].width,sum(p.height for p in P)+20),(43,44,49)); y=0
for p in P: o.paste(p,(0,y)); y+=p.height
o.save('/home/claude/beta79/clear-glass-island.png'); print(o.size)
