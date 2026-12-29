from front_rows import rows
def bk(p,i,ch='',cov=True,tag='article',alt=None):
    im=f'<img data-src="/c/{i}.jpg" src="data:x" alt="{alt or f"Book {i} cover"}">' if cov else ''
    c=f'<a href="/chapters/x{i}"><span>{ch}</span><time>{i%9+1}h</time></a>' if ch else ''
    return f'<{tag}><a href="{p}{i}/Book-{i}">{im}</a><a href="{p}{i}/Book-{i}">Book {i}</a>{c}</{tag}>'
R=lambda a,b,**k:''.join(bk('/series/A',i,**k) for i in range(a,b))
K=[f'https://s.com/series/A{i}/Book-{i}' for i in (500,501,502,503)]
def go(b,base='https://s.com/',k=K): return rows(f'<html><body>{b}</body></html>',base,k)
names=lambda r:[x['name'] for x in r]
def test_like_weeb_central():
    r=go(f'<nav>{R(900,910)}</nav><main><section><h2>Hot Updates <a href="/hot-updates">More</a></h2><div>{R(1,13,ch="Chapter 257")}</div></section><section><div><h2>Latest Updates</h2></div><div>{R(20,52,ch="Episode 16.1")}</div></section>'
         f'<section><h2>Recently Added</h2><ul>{R(60,70,cov=False,tag="li")}</ul></section><section><h2>Recommendations</h2><div><ul>{R(80,95,tag="li")}</ul></div></section></main>')
    assert names(r)==['Hot Updates','Latest Updates','Recommendations'],names(r)
    b=r[0]['items'][0]; assert (b['title'],b['chapter'],b['cover'])==('Book 1','Chapter 257','/c/1.jpg'),b
    assert r[1]['items'][0]['chapter']=='Episode 16.1' and len(r[1]['items'])==30 and r[0]['items'][0]['ago']
def test_plain_label_not_a_heading():
    k=[f'https://s.com/fiction/{i}/book' for i in (1,22,333)]
    b=''.join(f'<div><a href="/fiction/{i}/book-{i}"><img src="/c{i}.jpg"></a><a href="/fiction/{i}/book-{i}">Tale {i}</a></div>' for i in range(10,20))
    assert names(go(f'<div><div class="caption"><span>Rising Stars</span></div><div class="body">{b}</div></div>',k=k))==['Rising Stars']
def test_traps():
    news=''.join(f'<li><a href="/news/{i}"><img src="/n.jpg">Post {i}</a></li>' for i in range(9))
    gen=''.join(f'<li><a href="/genre/{i}">G{i}</a></li>' for i in range(50))
    ads=''.join(f'<div><a href="https://shop.com/series/A{i}/Book-{i}"><img src="/a.jpg">Ad {i}</a></div>' for i in range(8))
    r=go(f'<h2>Latest News</h2><ul>{news}</ul><h2>Genres</h2><ul>{gen}</ul><h2>Buy these</h2><div>{ads}</div><h2>Trending</h2><div>{R(1,11)}</div><h2>Trending this week</h2><div>{R(1,11)}</div><h2>Partner books</h2><div>{R(30,40)}</div><footer><h2>Popular</h2><div>{R(40,50)}</div></footer>')
    assert names(r)==['Trending'],names(r)
def test_nothing_to_read():
    assert go('<div id="app"></div>')==[] and go(f'<h2>Hot</h2><div>{R(1,4)}</div>')==[] and go('<h1>Sign in to keep reading</h1>')==[]
def test_two_groups_under_one_parent():
    r=go(f'<div><h3>New</h3><div>{R(1,8)}</div><h3>Completed</h3><div>{R(8,16)}</div></div>'); assert names(r)==['New','Completed'],names(r)
def weeb():
    """The real nesting of weebcentral.com (seen Dec 28, 2026), with made-up books."""
    id_=lambda i: f'01J76XY{i:03d}WA55C7XTZHP1HN'
    pic=lambda i: f'<picture><source srcset="https://c.x/cover/small/{id_(i)}.webp"><img src="https://c.x/cover/fallback/{id_(i)}.jpg" alt="Book {i} cover"></picture>'
    art=lambda i,c: f'<article data-tip="Book {i}"><a href="/series/{id_(i)}/Book-{i}">{pic(i)}</a><a href="/chapters/01MAYJ{i}"><div>Book {i}</div><div><svg></svg><span>{c}</span></div><div><time>9h</time></div></a></article>'
    row=lambda i: f'<a href="/series/{id_(i)}/Book-{i}"><span>Book {i}</span></a>'
    li=lambda i: f'<li><a href="/series/{id_(i)}/Book-{i}">{pic(i)}<div>Book {i}</div></a></li>'
    h=lambda t,x='': f'<h2><div><svg></svg><span>{t}</span></div>{x}</h2>'
    J=lambda f,a,b,*k: ''.join(f(i,*k) for i in range(a,b))
    return (f'<header><nav><a href="/">Home</a><a href="/series/random">Random</a></nav></header><main><section><div><p>Add to Home Screen</p><p>Open Weeb Central like an app.</p></div><button>Install</button></section>'
      f'<section>{h("Hot Updates","<a href=/hot-updates><span>More</span></a>")}<div>{J(art,100,112,"Chapter 257")}</div></section><section><section>{h("Latest Updates","<button>preferences</button>")}<div><div>{J(art,200,232,"Episode 16.1")}<button>View More...</button></div></div></section>'
      f'<section><div><a href="https://ad.com">Fear Index</a></div><section>{h("History")}<div>You have not read anything yet!</div></section><section>{h("Hot Series","<div><span>Monthly</span></div>")}<div></div></section><section>{h("Recently Added")}<div>{J(row,300,310)}<button>View More...</button></div></section></section></section>'
      f'<section>{h("Recommendations")}<div><div><ul>{J(li,400,415)}</ul></div></div></section></main>'), [f'https://weebcentral.com/series/{id_(i)}/Book-{i}' for i in (500,501,502,503)]
def test_weeb_central_real_shape():
    b,k=weeb(); r=go(b,'https://weebcentral.com/',k)
    assert names(r)==['Hot Updates','Latest Updates','Recently Added','Recommendations'],names(r)
    assert [len(x['items']) for x in r]==[12,30,10,15],[len(x['items']) for x in r]
    assert r[2]['items'][0]['cover'].endswith('01J76XY300WA55C7XTZHP1HN.webp') or r[2]['items'][0]['cover'].endswith('01J76XY300WA55C7XTZHP1HN.jpg'), r[2]['items'][0]
    assert r[0]['items'][0]['title']=='Book 100' and r[1]['items'][0]['chapter']=='Episode 16.1'
if __name__=='__main__':
    import traceback; ok=0
    for n,f in list(globals().items()):
        if n.startswith('test_'):
            try: f(); ok+=1; print('ok  ',n)
            except Exception: print('FAIL',n); traceback.print_exc(limit=1)
    print(ok,'passed')
