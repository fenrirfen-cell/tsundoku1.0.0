import sys,subprocess,random; sys.path.insert(0,'/tmp/fx'); from run import *
os.makedirs('/tmp/kc/in',exist_ok=True); py={}
fs=sorted(glob.glob('/tmp/fx/pages/*.html')+[f'/tmp/fx/new/{x}.html' for x in('asura-home','mangakatana-home','freewebnovel-home','freewebnovel-latest','novelfull-latest','novgo-latest','demonicscans-r1','mgeko-r2')])
for f in fs:
    h=open(f,encoding='utf8',errors='replace').read(); b,k,_=setup(h); n=os.path.basename(f)[:-5]
    open(f'/tmp/kc/in/{n}.txt','w').write('\n'.join([f,b,*k])); py[n]=F.rows(h,b,k) if len(k)>2 else []
out=subprocess.run(['java','-cp','/tmp/kc/out.jar:/tmp/jout','MainKt','/tmp/kc/in'],capture_output=True,text=True); print(out.stderr[-800:])
same=diff=0; tm=[]; tt=td=0
for l in out.stdout.splitlines():
    n,ms,r=(l.split('\t')+[''])[:3]; tm.append(int(ms)); kt=[x.split('~',4) for x in r.split('|')] if r else []
    A=[(x['name'],len(x['items'])) for x in py[n]]; B=[(x[0],int(x[1])) for x in kt]
    if A==B: same+=1
    else: diff+=1; print(n,'\n   py',A,'\n   kt',B)
    pt={i['book']:i['title'] for x in py[n] for i in x['items']}
    for x in kt:
        for q in x[4].split('^'):
            kk,t=q.split('¤'); 
            if kk in pt: tt+=1; td+=pt[kk].replace('|','')!=t
print('same',same,'different',diff,'| titles compared',tt,'different',td,'| ms avg',sum(tm)/len(tm),'max',max(tm))
