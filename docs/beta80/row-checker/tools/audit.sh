D=/home/claude/beta79/library/app/src/main/java/eu/kanade/tachiyomi/ui/browse/frontpage
/tmp/kt/kotlinc/bin/kotlinc /tmp/kc/Dump.kt $D/MugiFrontRows.kt -cp /tmp/jout -include-runtime -d /tmp/kc/d.jar 2>&1 | grep error
java -cp /tmp/kc/d.jar:/tmp/jout DumpKt /tmp/kc/in 2>/dev/null > /tmp/kc/dump.tsv
python3 - <<'P'
import collections,re
R=[l.rstrip('\n').split('\t') for l in open('/tmp/kc/dump.tsv',encoding='utf8')]; print('books',len(R),'sites',len({r[0] for r in R}),'rows',len({(r[0],r[1]) for r in R}))
def show(n,f,k=4):
    x=[r for r in R if f(r)]; print(f'{n}: {len(x)} books, {len({r[0] for r in x})} sites', [ (r[0][:14],r[3][:34],r[4][-46:],r[5],r[6]) for r in x[:k]])
show('tiny cover (size in name)',lambda r:(m:=re.search(r'-(\d+)x(\d+)\.\w+$',r[4])) and int(m[1])<200)
show('size in address',lambda r:re.search(r'[?&](w|width|resize|h|height)=\d+',r[4]))
c=collections.defaultdict(set)
for r in R: c[(r[0],r[4])].add(r[2])
bad={k for k,v in c.items() if len(v)>=3}; show('same picture on 3+ books',lambda r:(r[0],r[4]) in bad)
show('cut-off title',lambda r:re.search(r'(\.\.\.|…)$',r[3]))
show('non-latin address',lambda r:re.search(r'[^\x00-\x7f]',r[7])); show('percent address',lambda r:'%' in r[7])
show('time inside the title',lambda r:r[6] and r[6].lower() in r[3].lower()); show('volume instead of chapter',lambda r:re.match(r'vol',r[5],re.I))
show('chapter/number words left in title',lambda r:re.search(r'\b(chapter|ch\.|episode)\b',r[3],re.I)); show('very short title',lambda r:len(r[3])<4)
t=collections.defaultdict(set)
for r in R: t[(r[0],r[2])].add(r[3])
print('one book, different titles on the same page:',sum(len(v)>1 for v in t.values()), [list(v)[:2] for v in t.values() if len(v)>1][:5])
P
