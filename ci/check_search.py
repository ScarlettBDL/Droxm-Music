import json, time, urllib.request
body = {"context": {"client": {"clientName": "WEB_REMIX", "clientVersion": "1." + time.strftime("%Y%m%d", time.gmtime()) + ".01.00", "hl": "es", "gl": "AR"}},
        "query": "beach bunny prom queen", "params": "EgWKAQIIAWoMEA4QChADEAQQCRAF"}
req = urllib.request.Request("https://music.youtube.com/youtubei/v1/search?prettyPrint=false", json.dumps(body).encode(),
    {"Content-Type": "application/json", "Origin": "https://music.youtube.com", "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64)"})
data = json.load(urllib.request.urlopen(req, timeout=20))
rows = []
def walk(n):
    if isinstance(n, dict):
        for k, v in n.items():
            if k == "musicResponsiveListItemRenderer": rows.append(v)
            else: walk(v)
    elif isinstance(n, list):
        for v in n: walk(v)
walk(data)
ok = 0
for r in rows:
    vid = r.get("playlistItemData", {}).get("videoId")
    cols = ["".join(x["text"] for x in c["musicResponsiveListItemFlexColumnRenderer"]["text"].get("runs", [])) for c in r.get("flexColumns", [])[:2]]
    th = r.get("thumbnail", {}).get("musicThumbnailRenderer", {}).get("thumbnail", {}).get("thumbnails", [])
    print("RESULT", vid, cols, th[-1]["url"][-30:] if th else None)
    ok += bool(vid and cols and th)
print("RESULT total", len(rows), "completos", ok)
assert ok > 0
