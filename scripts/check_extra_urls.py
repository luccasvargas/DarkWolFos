import json
import re
import urllib.request

cs = json.loads(urllib.request.urlopen(
    urllib.request.Request("https://api.github.com/repos/recloudstream/cloudstream/releases/latest",
                           headers={"User-Agent": "Mozilla/5.0"}), timeout=15).read().decode("utf-8"))
print("CloudStream tag:", cs.get("tag_name"))
for a in cs.get("assets", []):
    if a.get("name", "").endswith(".apk"):
        print("  CS:", a.get("browser_download_url"))

st_html = urllib.request.urlopen(
    urllib.request.Request("https://www.stremio.com/downloads",
                           headers={"User-Agent": "Mozilla/5.0"}), timeout=15).read().decode("utf-8", "ignore")
for m in sorted(set(re.findall(r"https://dl\.strem\.io/[^\"'\s]+\.apk", st_html))):
    print("  STREMIO:", m)
