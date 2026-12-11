"""Opt-in, public-query-only capture for an independent Atlas title dataset. No library data.
One worker per service, no retries, 2.5 seconds minimum between requests. Raw responses stay local.
"""
import concurrent.futures, json, runpy, sys, time, urllib.request, urllib.parse
from pathlib import Path

labels, target = sys.argv[1:3]
offset = int(sys.argv[3]) if len(sys.argv) > 3 else 0
if offset not in (0, 10): raise ValueError("offset must be 0 or 10")
all_queries = runpy.run_path(labels)["TITLES"]
queries = [q for kind in ("manhua", "web novel") for q in [x for x in all_queries if x[0] == kind][offset:offset+10]]
def capture(provider):
    replies = []
    for kind, title, gold in queries:
        start = time.monotonic()
        try:
            if provider == "MangaUpdates":
                request = urllib.request.Request("https://api.mangaupdates.com/v1/series/search",
                    data=json.dumps({"search":title,"perpage":8}).encode(),
                    headers={"Content-Type":"application/json","User-Agent":"MugiVerse public catalog benchmark"})
            else:
                query = urllib.parse.urlencode({"q":title, **({"type":"novel"} if kind.endswith("novel") else {"type_not":"novel"})})
                request = urllib.request.Request("https://api.mangabaka.org/v1/series/search?"+query,
                    headers={"User-Agent":"MugiVerse public catalog benchmark"})
            with urllib.request.urlopen(request,timeout=15) as response:
                payload=json.load(response)
            replies.append({"ok":True,"data":payload})
        except Exception as e:
            replies.append({"ok":False,"error":str(e)})
        print(provider, len(replies), "ok" if replies[-1]["ok"] else "error", flush=True)
        time.sleep(max(0, 2.5-(time.monotonic()-start)))
    return replies
with concurrent.futures.ThreadPoolExecutor(2) as pool:
    a=pool.submit(capture,"MangaUpdates"); b=pool.submit(capture,"MangaBaka")
    result={"queries":queries,"MangaUpdates":a.result(),"MangaBaka":b.result()}
Path(target).write_text(json.dumps(result,ensure_ascii=False),encoding="utf-8")
