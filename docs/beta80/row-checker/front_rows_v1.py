"""Trial of "rows from a site's own front page". Learns what a book link looks like from books the source already gave us,
then finds groups of such links and the words above them. Pure rules, to be ported to Kotlin/jsoup if the owner says yes."""
import re
from urllib.parse import urljoin, urlparse
from bs4 import BeautifulSoup, NavigableString, Tag
CH = re.compile(r'\b(?:chapter|episode|chap|ch|ep|vol)\.?\s*#?\d+(?:[.\-]\d+)?|#\d+(?:\.\d+)?', re.I)
AGO = re.compile(r'\b\d+\s*(?:m|h|d|w|min|mins|hours?|days?|weeks?)\b(?:\s*ago)?', re.I)
NOT_ROWS = re.compile(r'news|genre|categor|tag|comment|discord|history|bookmark|partner|sponsor|advert|follow us|login|sign', re.I)
MIN, MOST = 4, 30

def shape(known):
    """'/series/ID/Name' x several -> (prefix '/series/', how many parts)."""
    parts = [[p for p in urlparse(u).path.split('/') if p] for u in known]
    n = min(len(p) for p in parts); pre = []
    for i in range(n):
        if len({p[i] for p in parts}) == 1: pre.append(parts[0][i])
        else: break
    return pre, {len(p) for p in parts}

def book_key(href, base, sh):
    u = urlparse(urljoin(base, href)); pre, lens = sh
    if u.netloc.replace('www.', '') != urlparse(base).netloc.replace('www.', ''): return None
    p = [x for x in u.path.split('/') if x]
    if p[:len(pre)] != pre or len(p) <= len(pre) or (len(p) not in lens and len(p) < min(lens)): return None
    if not pre and len(p) not in lens: return None
    return '/'.join(p[:min(lens)]) if len(p) > max(lens) else '/'.join(p)

def cover(el):
    for im in el.find_all(['img', 'source']):
        for a in ('data-src', 'data-lazy-src', 'srcset', 'src'):
            v = im.get(a)
            if v and not v.startswith('data:'): return v.split()[0].rstrip(',')

def words_above(box):
    """The nearest short words before the group: a heading, or a plain label."""
    el = box
    for _ in range(4):
        prev = el.previous_sibling
        while prev is not None:
            if isinstance(prev, Tag):
                if prev.find('a', href=True) and len(prev.get_text(strip=True)) > 60: break
                hs = ([prev] if re.fullmatch(r'h[1-6]', prev.name) else prev.find_all(re.compile(r'^h[1-6]$')))
                t = (hs[-1] if hs else prev).get_text(' ', strip=True)
                t = re.sub(r'\s*(view (all|more)|see (all|more)|more)\W*$', '', t, flags=re.I).strip()
                if 2 < len(t) <= 40: return t
            prev = prev.previous_sibling
        el = el.parent
        if el is None or el.name in ('body', 'html'): return None

def rows(html, base, known):
    sh = shape(known); soup = BeautifulSoup(html, 'lxml')
    for bad in soup(['script', 'style', 'footer', 'nav', 'noscript']): bad.decompose()
    links = [(a, k) for a in soup.find_all('a', href=True) if (k := book_key(a['href'], base, sh))]
    # the smallest box that holds several books, each in its own child
    boxes = {}
    for a, k in links:
        el = a
        while el.parent is not None and el.parent.name not in ('html', '[document]'):
            par = el.parent; boxes.setdefault(id(par), (par, {}))[1].setdefault(id(el), (el, set()))[1].add(k); el = par
    out, used = [], set()
    good = []
    for par, kids in boxes.values():
        ones = [(e, next(iter(ks))) for e, ks in kids.values() if len(ks) == 1]
        if len({k for _, k in ones}) >= MIN and len(ones) >= .7 * len(kids): good.append((par, ones))
    order = {id(e): i for i, e in enumerate(soup.find_all(True))}
    for par, ones in sorted(good, key=lambda g: order[id(g[0])]):
        if any(id(x) in used for x in [par, *par.parents]): continue
        name = words_above(par)
        if not name or NOT_ROWS.search(name): continue
        items, seen = [], set()
        ones.sort(key=lambda o: order[id(o[0])])
        for e, k in ones:
            if k in seen: continue
            t = e.get_text(' ', strip=True); ch = CH.search(t); ago = AGO.search(t)
            names = [a.get('title') or a.get_text(' ', strip=True) for a in e.find_all('a', href=True)] + [i.get('alt') or '' for i in e.find_all('img')]
            if e.name == 'a': names.insert(0, e.get('title') or '')
            names += [x.get_text(' ', strip=True) for x in e.find_all(re.compile(r'^h[1-6]$'))]
            names = [re.sub(r'\s*cover$', '', CH.split(n)[0], flags=re.I).strip(' -:|') for n in names]
            names = [n for n in names if len(n) > 1 and not n.isdigit()]
            if not names: continue
            seen.add(k); items.append(dict(book=k, title=min(names, key=len) if len(set(names)) > 1 and max(map(len, names)) > 90 else max(names, key=len),
                                           cover=cover(e), chapter=ch.group(0) if ch else None, ago=ago.group(0) if ago else None))
        if len(items) < MIN: continue
        if sum(1 for i in items if i['cover']) < .6 * len(items): continue      # words only: can't make a nice row
        mine = {i['book'] for i in items}
        if any(len(mine & {i['book'] for i in r['items']}) >= .8 * len(mine) for r in out): continue   # same books again
        used.add(id(par)); out.append(dict(name=name, items=items[:MOST]))
    return out
