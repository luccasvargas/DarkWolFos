import json
import os
import re
import urllib.parse
import urllib.request

PUB = "https://disk.yandex.ru/d/BLtgLLkukO12ag"
OUT_DIR = r"C:\Users\lucca\.gemini\antigravity\scratch\dark-wolf-os\sdcard_flash\bcm_v203"
os.makedirs(OUT_DIR, exist_ok=True)

# 1. Print clean text of slimBOXtv's official SD card burning post
wp = json.loads(urllib.request.urlopen(
    urllib.request.Request("https://slimboxtv.ru/wp-json/wp/v2/posts?search=" + urllib.parse.quote("Card Maker"),
                           headers={"User-Agent": "Mozilla/5.0"}), timeout=20).read().decode("utf-8"))
if wp:
    txt = re.sub(r"<[^>]+>", "\n", wp[0]["content"]["rendered"])
    txt = re.sub(r"\n{2,}", "\n", txt).strip()
    print("=== OFFICIAL SLIMBOX SD GUIDE ===")
    print(txt[:1600])

# 2. Download Burn Card Maker from Yandex Disk API
meta_url = "https://cloud-api.yandex.net/v1/disk/public/resources?public_key=" + urllib.parse.quote(PUB, safe="")
meta = json.loads(urllib.request.urlopen(meta_url, timeout=20).read().decode("utf-8"))
print("\n=== YANDEX RESOURCE ===")
print("NAME:", meta.get("name"), "TYPE:", meta.get("type"), "SIZE:", meta.get("size"))

dl_url = "https://cloud-api.yandex.net/v1/disk/public/resources/download?public_key=" + urllib.parse.quote(PUB, safe="")
href = json.loads(urllib.request.urlopen(dl_url, timeout=20).read().decode("utf-8"))["href"]

out_file = os.path.join(OUT_DIR, meta.get("name", "bcm203.zip"))
urllib.request.urlretrieve(href, out_file)
print("DOWNLOADED:", out_file, os.path.getsize(out_file))
