import json
import urllib.parse
import urllib.request

queries = [
    ("Netflix", "com.netflix.mediaclient"),
    ("Netflix Android TV", "com.netflix.ninja"),
    ("Prime Video Android TV", "com.amazon.amazonvideo.livingroom"),
    ("Amazon Prime Video", "com.amazon.avod.thirdpartyclient"),
    ("Apple TV", "com.apple.atve.androidtv.appletv"),
    ("Max", "com.wbd.stream"),
]

for q, target_pkg in queries:
    url = "https://ws75.aptoide.com/api/7/apps/search?query=" + urllib.parse.quote(q) + "&trusted=true&limit=12"
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
    d = json.loads(urllib.request.urlopen(req, timeout=15).read().decode("utf-8"))
    for item in d.get("datalist", {}).get("list", []):
        if item.get("package") == target_pkg:
            f = item.get("file", {})
            mal = f.get("malware", {}).get("rank")
            owner = f.get("signature", {}).get("owner")
            hw = f.get("hardware", {})
            aab = item.get("aab")
            print(target_pkg, "| ver=", f.get("vername"), "| sdk=", hw.get("sdk"),
                  "| cpus=", hw.get("cpus"), "| rank=", mal, "| splits=", bool(aab),
                  "| MB=", round((item.get("size") or 0) / 1048576, 1), "| owner=", owner)
            print("   PATH:", f.get("path"))
            if aab and aab.get("splits"):
                print("   SPLITS_COUNT:", len(aab.get("splits")))
            break
