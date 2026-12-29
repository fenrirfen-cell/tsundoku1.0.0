exec(open('/home/claude/beta79/row-checker/tools/home.py').read().split("print(collections")[0])
import statistics as st
def home(pick, n=dict(popular=10,latest=10,new=12,rec=12,done=12)):
    """Mixed rows: one book from each source in turn; a book on several of your sources goes first; never the same book twice on the page."""
    used=set(); out={}
    for kind in ('popular','latest','new','rec','done'):
        lists=[[(norm(b['title']),b,s) for x in S[s] if KIND(x['name'])==kind for b in x['items']] for s in pick]; lists=[l for l in lists if l]
        c=collections.Counter(k for l in lists for k in {q[0] for q in l}); row=[]
        first=sorted((q for l in lists for q in l[:15] if c[q[0]]>1), key=lambda q:-c[q[0]]) if kind=='popular' else []
        turn=[l[i] for i in range(max(map(len,lists),default=0)) for l in lists if i<len(l)]
        for q in first+turn:
            if q[0] and q[0] not in used and len(row)<n[kind]: used.add(q[0]); row.append(q)
        if len(row)>=4: out[kind]=row
    return out
random.seed(2)
for size in (1,2,4,6):
    rows=[];ok=[];srcs=[];rep=0
    for _ in range(200):
        h=home(random.sample(names:=list(S),size)); rows.append(len(h)); ok.append('popular' in h and 'latest' in h)
        allk=[q[0] for r in h.values() for q in r]; rep+=len(allk)-len(set(allk))
        if 'popular' in h: srcs.append(len({q[2] for q in h['popular']}))
    print(size,'sources: rows avg %.1f, has Popular+Latest %.0f%%, sources seen in Popular %.1f, repeats %d'%(st.mean(rows),100*st.mean(ok),st.mean(srcs or [0]),rep))
