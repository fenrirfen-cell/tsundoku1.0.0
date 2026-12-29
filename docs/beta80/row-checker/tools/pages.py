import sys; sys.path.insert(0,'/tmp/fx'); from run import *
c=collections.Counter(); more=tot=0; before=collections.Counter(); after=collections.Counter(); show={}
for f in sorted(glob.glob('/tmp/fx/pages/*.html')+['/tmp/fx/new/asura-home.html','/tmp/fx/new/mangakatana-home.html','/tmp/fx/new/freewebnovel-home.html']):
    h=open(f,errors='replace').read(); b,k,_=setup(h); r=F.rows(h,b,k) if len(k)>2 else []
    p=F.page(r,(('Popular','popular'),('Latest updates','latest'),('Genres','genres'),('Finished','done')))
    c[len(p)]+=1; before.update(x['name'] for x in r); after.update(x['name'] for x in p if not x.get('filled'))
    for x in r: tot+=1; more+=bool(x['more'])
    show[os.path.basename(f)[:-5]]=' | '.join(f"{x['name']}:{x['look']}{'+' if x.get('filled') else ''}{'>' if x['more'] else ''}" for x in p)
print('rows per page',sorted(c.items())); print('names before',len(before),'after',len(after)); print(after.most_common(24)); print('rows with a More link',more,'of',tot)
for n in ('mangapill','asura-home','mangakatana-home','freewebnovel-home','rokari','enthunderscanscom','mangatoporg','violetmangacom','manhuanext','culturedworkscom','lilymanga','anisascansin'): print(n,'=>',show.get(n))
