import sys,random,glob,os,re,collections,importlib
sys.path.insert(0,'/home/claude/beta79/row-checker')
import front_rows as F
from bs4 import BeautifulSoup
from urllib.parse import urlparse,urljoin
def setup(html):
    s=BeautifulSoup(html,'lxml')
    c=s.find('link',rel='canonical') or s.find('meta',property='og:url'); base=(c.get('href') or c.get('content')) if c else None
    hosts=collections.Counter(urlparse(a['href']).netloc for a in s.find_all('a',href=True) if a['href'].startswith('http'))
    if not base or not base.startswith('http'): base='https://'+(hosts.most_common(1)[0][0] if hosts else 'x.com')+'/'
    by=collections.defaultdict(dict)
    for a in s.find_all('a',href=True):
        u=urlparse(urljoin(base,a['href'])); p=[x for x in u.path.split('/') if x]
        if u.netloc.replace('www.','')!=urlparse(base).netloc.replace('www.',''): continue
        if len(p)>=2 and a.find(['img','picture']) and not re.search('genre|tag|chapter|categor|author|news|blog|user|upload|page|team',p[0]): by[(p[0],len(p))][u.path]=1
    if not by:
        for a in s.find_all('a',href=True):
            u=urlparse(urljoin(base,a['href'])); p=[x for x in u.path.split('/') if x]
            if u.netloc.replace('www.','')!=urlparse(base).netloc.replace('www.','') or not a.get('title') and not a.find_parent(['h3','h4']): continue
            if len(p)==1 and p[0].endswith('.html') and len(p[0])>14: by[('',1)][u.path]=1
            if len(p)>=2 and re.match('series|novel|book|fiction',p[0]): by[(p[0],len(p))][u.path]=1
    if not by: return base,[],s
    k=max(by,key=lambda x:len(by[x])); short=[x for x in by if x[0]==k[0] and x[1]<k[1] and len(by[x])>2]; k=min(short,key=lambda x:x[1]) if short else k; return base,[urljoin(base,x) for x in list(by[k])[:12]],s
if __name__=='__main__':
    tot=collections.Counter()
    for f in sorted(glob.glob('/tmp/fx/pages/*.html')):
        h=open(f,errors='replace').read(); base,known,s=setup(h); n=os.path.basename(f)[:-5]
        if len(known)<3: print(f'{n:28} -- no book links ({len(h)//1000}k)'); tot['none']+=1; continue
        r=F.rows(h,base,known); tot['rows' if len(r)>1 else 'one' if r else 'zero']+=1
        heads=[x.get_text(' ',strip=True)[:28] for x in s.find_all(re.compile('^h[1-4]$'))]; heads=[x for x in dict.fromkeys(heads)][:9] if len(r)<2 else ''
        print(f'{n:28}',' | '.join(f"{x['name'][:30]} {len(x['items'])}{'c' if sum(1 for i in x['items'] if i['chapter'])>len(x['items'])/2 else ''}" for x in r) or 'ZERO',f'   heads:{heads}' if heads else '')
    print(tot)
