"""Trial of "rows from a site's own front page". Learns what a book link looks like from books the source already gave us,
then finds groups of such links and the words above them. Pure rules, to be ported to Kotlin/jsoup if the owner says yes."""
import re
from urllib.parse import urljoin, urlparse
from bs4 import BeautifulSoup, NavigableString, Tag
CH = re.compile(r'\b(?:chapter|episode|chap|ch|ep|vol)\.?\s*#?\d+(?:[.\-]\d+)?|#\d+(?:\.\d+)?', re.I)
AGO = re.compile(r'\b\d+\s*(?:m|h|d|w|min|mins|hours?|days?|weeks?)\b(?:\s*ago)?', re.I)
NOT_ROWS = re.compile(r'\breviews?\b|\bsaved\b|notificat|\bnews\b|genre|categor|tag|comment|discord|history|bookmark|partner|sponsor|advert|follow us|login|sign', re.I)
MIN, MOST = 4, 30

def shape(known):
    """'/series/ID/Name' x several -> (prefix '/series/', how many parts)."""
    parts = [[p for p in urlparse(u).path.split('/') if p] for u in known]
    n = min(len(p) for p in parts); pre = []
    for i in range(n):
        if len({p[i] for p in parts}) == 1: pre.append(parts[0][i])
        else: break
    ends = {p[-1].rsplit('.', 1)[-1] if '.' in p[-1] else '' for p in parts}
    return pre, {len(p) for p in parts}, ends.pop() if len(ends) == 1 else ''

def book_key(href, base, sh):
    u = urlparse(urljoin(base, href)); pre, lens, ext = sh
    if u.netloc.replace('www.', '') != urlparse(base).netloc.replace('www.', ''): return None
    p = [x for x in u.path.split('/') if x]
    if p[:len(pre)] != pre or len(p) <= len(pre) or (len(p) not in lens and len(p) < min(lens)): return None
    if not pre:
        if len(p) not in lens: return None
        if len(p) == 1 and (p[0].rsplit('.', 1)[-1] if '.' in p[0] else '') != ext: return None
        if len(p) == 1 and re.match(r'(latest|hot|new|popular|completed|most|top|genres?|search|login|register|contact|about|privacy|terms|dmca|random|history|home)\b', p[0], re.I): return None
    return '/'.join(p[:min(lens)]) if len(p) > max(lens) else '/'.join(p)

def cover(el):
    for im in el.find_all(['img', 'source']):
        for a in ('data-src', 'data-lazy-src', 'srcset', 'src'):
            v = im.get(a)
            if v and not v.startswith('data:'): return v.split()[0].rstrip(',')

SKIP = re.compile(r'^(view|see|show|load|read)?\s*(all|more)\b.*$|^(daily|weekly|monthly|today|day|week|month|all[- ]?time|all|next|prev(ious)?|home|dark\??|switch mode|filter|search|page \d+|\d+)$', re.I)
HERO = 'Featured'

def tidy(t, site):
    t = re.sub(r'[^\w\s&\'\u2019!?:,.()/+-]', ' ', t); t = re.sub(r'\s+', ' ', t).strip(' -:|.')
    t = re.sub(r'\s*\b((show|view|see) (all|more)|more|show all)$', '', t, flags=re.I).strip(' -:|')
    if len(t) > 34: t = 'Latest updates' if re.search('latest|recent', t, re.I) else HERO      # a sentence, not a name
    if t.isupper() and len(t) > 4: t = t.capitalize()
    plain = lambda x: re.sub(r'\W', '', x).lower()
    return HERO if len(plain(site)) > 3 and len(plain(t)) > 3 and (plain(site) in plain(t) or plain(t) in plain(site)) else t

def rows(html, base, known):
    if len(known) < 3: return []
    sh = shape(known); soup = BeautifulSoup(html, 'lxml')
    host = urlparse(base).netloc.replace('www.', '').split('.')[0]
    for bad in soup(['script', 'style', 'footer', 'nav', 'noscript', 'template', 'select', 'option']): bad.decompose()
    # 1. every box: which books are inside it?
    inside = {}
    for a in soup.find_all('a', href=True):
        k = book_key(a['href'], base, sh)
        if k:
            for el in [a, *a.parents]: inside.setdefault(id(el), set()).add(k)
    # 2. walk down the page: the biggest box with one book in it is that book; words in between are section names
    secs, cur = [], dict(name=None, head=False, items=[], box=None, more=None)
    gap, more = [], []
    def goes(links):
        for a in reversed(links):
            t = a.get_text(' ', strip=True) or a.get('title') or a.get('aria-label') or ''
            u = urlparse(urljoin(base, a['href']))
            if re.search(r'\b(all|more)\b|\u00bb|\u203a', t, re.I) and not a['href'].startswith(('#', 'java')) and u.netloc.replace('www.', '') == urlparse(base).netloc.replace('www.', '') and len(u.path) > 1: return urljoin(base, a['href'])
    def walk(el):
        nonlocal cur, gap, more
        for ch in el.children:
            if isinstance(ch, NavigableString):
                t = str(ch).strip()
                if type(ch) is NavigableString and 2 < len(t) <= 45 and re.search(r'[^\W\d_]', t): gap.append((False, el.name == 'a' or el.find_parent('a') is not None, t))
                continue
            if not isinstance(ch, Tag): continue
            if ch.name == 'a' and ch.get('href') and not inside.get(id(ch)): more.append(ch)
            ks = inside.get(id(ch))
            if ks and len(ks) == 1:
                heads = [HERO if h == 'h1' and not KIND.search(t) else t for h, _, t in gap if h]; words = [t for h, link, t in gap if not h and not link and not SKIP.match(t)]
                name = heads[-1] if heads else words[-1] if words and cur['box'] is not el else None
                if name or cur['name'] is None and not cur['items']:
                    cur = dict(name=name, head=bool(heads), items=[], box=el, more=goes(more)); secs.append(cur)
                cur['box'] = el; gap = []; more = []
                cur['items'].append((ch, next(iter(ks)))); continue
            if re.fullmatch(r'h[1-6]', ch.name) and not ks:
                t = label(ch)
                if 2 < len(t) <= 80: gap.append((ch.name == 'h1' and 'h1' or True, False, t))
                for a in ([ch] if ch.name == 'a' else ch.find_all('a', href=True)): more.append(a)
                continue
            walk(ch)
    walk(soup.body or soup)
    # 3. turn sections into rows
    made = {}
    for sec in secs:
        sec['books'] = [(k, book(e, k, host)) for e, k in sec['items']]
        for k, b in sec['books']:
            for i, part in enumerate(k.split('/')):
                if b['cover'] and len(part) >= 4 and part not in sh[0] and b['cover'].count(part) == 1:
                    made.setdefault((i, b['cover'].replace(part, '{}')), set()).add(k)
    have = {k for sec in secs for k, b in sec['books'] if b['cover']}
    way = max(made, key=lambda w: len(made[w])) if made else None
    if way and (len(made[way]) < 8 or len(made[way]) < .9 * len(have)): way = None
    seen_cover = {}
    for sec in secs:
        for k, b in sec['books']:
            if b['cover']: seen_cover.setdefault(k, b['cover'])
    out = []
    for sec in secs:
        name = tidy(sec['name'], host) if sec['name'] else HERO
        if not name or NOT_ROWS.search(name) or re.search(r'order by|sort by|coins|purchase|premium|locked|donat|random', name, re.I): continue
        items = {}
        for k, b in sec['books']:
            if not b['cover']: b['cover'] = seen_cover.get(k) or (way[1].replace('{}', k.split('/')[way[0]]) if way and way[0] < len(k.split('/')) else None)
            if not b: continue
            old = items.get(k)
            if old is None: items[k] = b
            else:                                   # cover and words in separate boxes: put them together
                for f in b: old[f] = old[f] or b[f]
        L = list(items.values())
        if len(L) < MIN or sum(1 for b in L if b['cover']) < .6 * len(L): continue
        L = [b for b in L if b['cover'] and b['title']]
        if len(L) < MIN: continue
        mine = {b['book'] for b in L}
        if any(len(mine & {b['book'] for b in r['items']}) >= .8 * len(mine) for r in out): continue
        same = next((r for r in out if r['name'].lower() == name.lower()), None)
        if same: continue
        out.append(dict(name=name, items=L[:MOST], more=sec.get('more')))
    return out[:ROWS]

ROWS = 8
KIND = re.compile(r'latest|recent|new|updat|popular|hot|top|trend|recommend|complet|rank|best|rising|most|pick|choice|series|novels?$|manga$|comics?$', re.I)

def label(h):
    parts, direct = [], [c for c in h.find_all(True, recursive=False) if c.name not in ('svg', 'img', 'i')]
    for t in h.find_all(string=True):
        if not isinstance(t, NavigableString) or not t.strip(): continue
        ps = [p for p in t.parents if p is not h and h in p.parents]
        if any(p.name == 'button' for p in ps): continue
        if any(p.name == 'a' for p in ps) and SKIP.match(t.strip()): continue
        if parts and SKIP.match(t.strip()): continue         # "Hot Series [Monthly]"
        parts.append(t.strip())
    return ' '.join(' '.join(parts).split())

JUNK = re.compile(r'^(new|hot|up|end|18\+|full|completed|ongoing|\d+ \w+ ago)$', re.I)
def book(e, k, site=''):
    t = e.get_text(' ', strip=True); ch = CH.search(t); ago = AGO.search(t)
    links = ([e] if e.name == 'a' else []) + e.find_all('a', href=True)
    # best first: the link's own title, a heading in the box, words of the link that aren't a chapter, the picture's words
    cand = [a.get('title') for a in links if k in a['href']] + [x.get_text(' ', strip=True) for x in e.find_all(re.compile(r'^h[1-6]$'))]
    cand += [x.get_text(' ', strip=True) for x in e.find_all(class_=re.compile(r'(^|[-_ ])(tt|title|name)($|[-_ ])', re.I))]
    cand += [a.get_text(' ', strip=True) for a in links if k in a['href']] + [i.get('alt') or i.get('title') for i in e.find_all('img')]
    for n in cand:
        n = re.sub(r'\s*\b(cover|poster|thumbnail)$', '', CH.split(n or '')[0], flags=re.I); n = re.sub(r'\s+on \S+(\.\w+)?$', '', n) if site and re.search(r'\bon \W*' + re.escape(site), n, re.I) else n; n = re.sub(r'^((18\+|hot|new|up|end|manga|manhwa|manhua|comic|novel)\s+)+(?=\S)', '', n, flags=re.I).strip(' -:|\u2013')
        if 1 < len(n) <= 160 and not n.isdigit() and not SKIP.match(n) and not JUNK.match(n):
            return dict(book=k, title=n, cover=cover(e), chapter=ch.group(0) if ch else None, ago=ago.group(0) if ago else None)
    return dict(book=k, title=None, cover=cover(e), chapter=ch.group(0) if ch else None, ago=ago.group(0) if ago else None)


# ---- how a source's page looks ----
def kind(n):
    for k, p in (('done', 'complet|finish'), ('new', r'new (series|manga|manhwa|comic|novel|title|volume)s?$|recently added|latest (novels|series)$|\bnew$'), ('latest', 'latest|updat|recent|new chap|new episode|what.?s new|releases?$'),
                 ('rec', 'recommend|for you|editor|choice|pick'), ('popular', 'popular|hot|top|trend|most|rank|best|rising'), ('feat', '^featured$')):
        if re.search(p, n, re.I): return k
    return 'other'

def plain_name(n, k):
    """The same thing gets the same name on every source; a name that says something of its own stays."""
    if k == 'latest': return 'Hot updates' if re.search('hot|popular', n, re.I) else n if re.search('project|novel|comic|volume', n, re.I) else 'Latest updates'
    if k == 'rec': return "Editor's picks" if re.search('editor', n, re.I) else 'Recommended'
    if k == 'popular':
        for w, t in (('today|daily|day', 'Popular today'), ('week', 'Popular this week'), ('month', 'Popular this month'), ('all.?time', 'Popular of all time'), ('trend', 'Trending'), ('rating|rated|best', 'Top rated')):
            if re.search(w, n, re.I): return t
        return 'Popular'
    if k == 'done': return 'Finished'
    if k == 'new': return 'New here' if re.search('added', n, re.I) else 'New series'
    return n

def page(found, fill=()):
    """Order and look. One row of big cards, one list with chapters, the rest covers; thin pages get rows from the source's own filters."""
    L = []
    for r in found:
        k = kind(r['name']); n = plain_name(r['name'], k)
        if any(x['name'] == n for x in L): n = r['name']
        if any(x['name'] == n for x in L): continue
        L.append(dict(r, kind=k, name=n))
    for n, k in fill:
        if len(L) >= 4: break
        if not any(x['kind'] == k for x in L): L.append(dict(name=n, kind=k, items=[], more=None, filled=True))
    big = next((x for w in ('feat', 'rec', 'popular') for x in L if x['kind'] == w and len(x['items']) >= 4), None)
    lst = next((x for x in L if x['kind'] == 'latest' and sum(1 for b in x['items'] if b['chapter']) >= .6 * max(1, len(x['items']))), None)
    rest = [x for x in L if x is not big and x is not lst]
    out = ([dict(big, look='big')] if big else []) + ([dict(lst, look='list')] if lst else []) + [dict(x, look='genres' if x['kind'] == 'genres' else 'covers') for x in rest]
    for x in out:
        if x['look'] == 'big' and x['name'] == 'Featured': pass
    return out
