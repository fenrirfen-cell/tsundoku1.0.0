import sys,re,glob,os,collections,random
sys.path.insert(0,'/tmp/fx'); from run import *
norm=lambda t: re.sub(r'\b(the|a|an|manga|manhwa|manhua|novel|official|colored|uncensored)\b|[^a-z0-9]','',re.sub(r"[’']",'',t.lower()))
S={}
for f in sorted(glob.glob('/tmp/fx/pages/*.html')+['/tmp/fx/new/asura-home.html','/tmp/fx/new/mangakatana-home.html']):
    h=open(f,errors='replace').read(); b,k,_=setup(h); r=F.rows(h,b,k) if len(k)>2 else []
    if len(r)>1: S[os.path.basename(f)[:-5]]=r
KIND=lambda n:'popular' if re.search('popular|hot|top|trend|most',n,re.I) else 'latest' if re.search('latest|updat|recent|new chap|what.s new',n,re.I) else 'new' if re.search(r'\bnew\b',n,re.I) else 'rec' if re.search('recom|for you|editor|choice|pick',n,re.I) else 'done' if re.search('complet',n,re.I) else 'feat' if n=='Featured' else 'other'
print(collections.Counter(KIND(x['name']) for r in S.values() for x in r))
random.seed(1); names=list(S); dup=[];multi=[]
for _ in range(300):
    pick=random.sample(names,6); seen=collections.Counter(); tot=0
    for n in pick:
        u={norm(i['title']) for x in S[n] for i in x['items'][:10]}; seen.update(u)
    first=[norm(i['title']) for n in pick for x in S[n] for i in x['items'][:10]]
    dup.append(1-len(set(first))/len(first)); multi.append(sum(1 for v in seen.values() if v>1))
print('6 sources: repeated books on Home %.0f%%'%(100*sum(dup)/300),' books on 2+ sources avg',sum(multi)/300,'  with 4+:',sum(m>=4 for m in multi)/3,'%')
within=[1-len({norm(i['title']) for x in r for i in x['items'][:10]})/sum(len(x['items'][:10]) for x in r) for r in S.values()]
print('inside one site repeated %.0f%%'%(100*sum(within)/len(within)))
