import json
import re
import urllib.parse
import urllib.request

def fetch(url):
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
    return urllib.request.urlopen(req, timeout=20).read().decode("utf-8", "ignore")

for q in ["Card Maker", "2.0.3", "SD карты"]:
    wp = json.loads(fetch("https://slimboxtv.ru/wp-json/wp/v2/posts?search=" + urllib.parse.quote(q)))
    print("=== QUERY:", q, "count=", len(wp))
    for p in wp:
        print("  POST:", p.get("link"), "|", p.get("title", {}).get("rendered"))
        content = p.get("content", {}).get("rendered", "")
        for u in re.findall(r'href="(https?://[^"]+)"', content):
            print("    LINK:", u)
