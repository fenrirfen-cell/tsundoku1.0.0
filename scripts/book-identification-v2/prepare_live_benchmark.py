"""Convert captured public API responses into TSV; mirrors the search parser fields, not detail lookups."""
import base64,json,sys
from pathlib import Path
data=json.load(open(sys.argv[1],encoding="utf-8"))
def row(items):
    return "\t".join(base64.b64encode(str(v or "").encode()).decode() for v in items)
out=[]
for i,(kind,title,gold) in enumerate(data["queries"]):
    out.append(row(["Q",kind,title,*gold]))
    for provider in ("MangaUpdates","MangaBaka"):
        reply=data[provider][i]
        out.append(row(["S",provider,"ok" if reply["ok"] else "error"]))
        if not reply["ok"]: continue
        raw=reply["data"]
        for hit in raw.get("results" if provider=="MangaUpdates" else "data",[]):
            if provider=="MangaUpdates":
                r=hit["record"]; names=[r.get("title"),hit.get("hit_title")]
                ids={"mu":r.get("series_id")}; staff=[]; al=0
            else:
                r=hit
                if r.get("merged_with") is not None: continue
                names=[x.get("title") for x in (r.get("titles") or [])]+[r.get("title")]
                if sys.argv[3]=="expanded":
                    names += [r.get("native_title"),r.get("romanized_title")]+[x.get("title") for g in (r.get("secondary_titles") or {}).values() for x in g]
                source=r.get("source") or {}
                al=(source.get("anilist") or {}).get("id") or 0
                ids={"mb":r.get("id"),"mu":(source.get("manga_updates") or {}).get("id"),"mal":(source.get("my_anime_list") or {}).get("id")}
                staff=(r.get("authors") or [])+(r.get("artists") or [])
            out.append(row(["C",provider,al,r.get("type"),r.get("year"),json.dumps({k:str(v) for k,v in ids.items() if v}),"|".join(str(x) for x in staff),"|".join(dict.fromkeys(str(x) for x in names if x))]))
    for response in data.get("Wikidata search",[[] for _ in data["queries"]])[i]:
        out.append(row(["S","Wikidata search","ok" if response["ok"] else "error"]))
        for hit in response.get("data",[]):
            out.append(row(["W",hit.get("id"),hit.get("label"),hit.get("description")]))
Path(sys.argv[2]).write_text("\n".join(out),encoding="utf-8")
