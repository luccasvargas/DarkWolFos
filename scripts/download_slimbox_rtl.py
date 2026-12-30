import json
import os
import urllib.parse
import urllib.request

PUB = "https://disk.yandex.ru/d/myvrl6UFfYDI9Q"
OUT_DIR = r"C:\Users\lucca\.gemini\antigravity\scratch\dark-wolf-os\sdcard_flash"
os.makedirs(OUT_DIR, exist_ok=True)

def api_list(path=""):
    url = "https://cloud-api.yandex.net/v1/disk/public/resources?public_key=" + urllib.parse.quote(PUB, safe="")
    if path:
        url += "&path=" + urllib.parse.quote(path, safe="")
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
    return json.loads(urllib.request.urlopen(req, timeout=25).read().decode("utf-8"))

root = api_list()
print("ROOT NAME:", root.get("name"), "TYPE:", root.get("type"))
embedded = root.get("_embedded", {}).get("items", [])
target_path = None
target_name = None

for item in embedded:
    print("  ITEM:", item.get("name"), "| type=", item.get("type"), "| size=", item.get("size"), "| path=", item.get("path"))
    if item.get("type") == "dir" and "atv" in item.get("name", "").lower():
        sub = api_list(item.get("path"))
        for s in sub.get("_embedded", {}).get("items", []):
            print("    SUB:", s.get("name"), "| size=", s.get("size"), "| path=", s.get("path"))
            if s.get("type") == "file":
                target_path = s.get("path")
                target_name = s.get("name")
    elif item.get("type") == "file" and "atv" in item.get("name", "").lower():
        target_path = item.get("path")
        target_name = item.get("name")

if target_path:
    dl_api = "https://cloud-api.yandex.net/v1/disk/public/resources/download?public_key=" + urllib.parse.quote(PUB, safe="") + "&path=" + urllib.parse.quote(target_path, safe="")
    dl_info = json.loads(urllib.request.urlopen(dl_api, timeout=25).read().decode("utf-8"))
    href = dl_info.get("href")
    print("TARGET:", target_name)
    print("DIRECT_HREF_FOUND:", bool(href))
    with open(os.path.join(OUT_DIR, "rom_download_url.txt"), "w", encoding="utf-8") as f:
        f.write(target_name + "\n" + href + "\n")
else:
    print("NO_TARGET_FOUND")
