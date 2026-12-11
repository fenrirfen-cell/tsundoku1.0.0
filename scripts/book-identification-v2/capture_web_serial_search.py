"""Optional public-only benchmark capture. Search results are kept local, never bundled."""
import json,sys,time,urllib.parse,urllib.request
from pathlib import Path
data=json.load(open(sys.argv[1],encoding="utf-8"))
results=[]
for kind,title,_ in data["queries"]:
    hits=[]
    if kind=="web novel":
        for query in (title,title+" (web serial)"):
            start=time.monotonic()
            try:
                url="https://www.wikidata.org/w/api.php?"+urllib.parse.urlencode({"action":"wbsearchentities","language":"en","format":"json","limit":8,"search":query})
                req=urllib.request.Request(url,headers={"User-Agent":"MugiVerse public catalog benchmark"})
                with urllib.request.urlopen(req,timeout=12) as f:
                    response=json.load(f)
                hits.append({"ok":isinstance(response.get("search"),list),"data":response.get("search",[])})
            except Exception as exc:
                hits.append({"ok":False,"error":str(exc),"data":[]})
            time.sleep(max(0,2.5-(time.monotonic()-start)))
        print(title, [x["ok"] for x in hits],flush=True)
    results.append(hits)
data["Wikidata search"]=results
Path(sys.argv[2]).write_text(json.dumps(data,ensure_ascii=False),encoding="utf-8")
