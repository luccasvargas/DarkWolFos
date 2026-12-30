import json
import re
import urllib.parse
import urllib.request

req = urllib.request.Request("https://slimboxtv.ru/amlogic-s905x/", headers={"User-Agent": "Mozilla/5.0"})
html = urllib.request.urlopen(req, timeout=25).read().decode("utf-8", "ignore")

parts = html.split("Для модуля Wi-Fi")
for p in parts[1:]:
    block = p[:1800]
    title = re.sub(r"<[^>]+>", " ", block[:120]).strip()
    urls = re.findall(r'href="(https?://[^"]+)"', block)
    print("CHIP:", title[:40], "-> URLs:", urls)
