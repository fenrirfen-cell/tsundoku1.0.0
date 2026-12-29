import sys; sys.path.insert(0,'/tmp/fx'); from run import *
import random; random.seed(3)
bad=n=nc=nh=0; susp=[]
for f in sorted(glob.glob('/tmp/fx/pages/*.html')):
    h=open(f,errors='replace').read(); base,known,s=setup(h); nm=os.path.basename(f)[:-5]
    if nm in('mangatoporg','lilymanga','ito-thunderscans-home','comicasuranet','manhwaclan','novelusb','ito-asurascans-home_islands','novelscraper'):
        print('==',nm,base,'known',known[:2],'| title:',(s.title.get_text(strip=True) if s.title else '')[:50],'| links',len(s.find_all('a',href=True)),'| imgs',len(s.find_all('img')))
        if known: print('   ',F.shape(known), [ (a['href'][:70]) for a in s.find_all('a',href=True) if a.find('img')][:3])
    for r in F.rows(h,base,known) if len(known)>2 else []:
        for i in r['items']:
            n+=1; nc+=bool(i['chapter'])
            slug=re.sub(r'[^a-z0-9]','',i['book'].split('/')[-1].lower()); t=re.sub(r'[^a-z0-9]','',i['title'].lower())
            import difflib
            if t and difflib.SequenceMatcher(None,slug,t).ratio()<.45 and t[:8] not in slug: susp.append((nm,r['name'][:14],i['title'][:50],i['book'].split('/')[-1][:40]))
            if not re.search(r'\.(jpe?g|png|webp|avif|gif)|image|cdn|wp-content|/api/|cover',i['cover'],re.I): nh+=1
print(n,'books, with chapter',nc,'odd titles',len(susp),'odd covers',nh)
for x in random.sample(susp,min(22,len(susp))): print(x)
