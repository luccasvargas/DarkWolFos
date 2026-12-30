import re
import urllib.request

def fetch(url):
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64)"})
    return urllib.request.urlopen(req, timeout=25).read().decode("utf-8", "ignore")

for page in [
    "https://slimboxtv.ru/amlogic-s905x/",
    "https://slimboxtv.ru/category/glavnaya/proshivki/s905x/",
]:
    try:
        html = fetch(page)
        print("=== PAGE:", page, "len=", len(html))
        for m in sorted(set(re.findall(r'href="([^"]+)"', html))):
            if any(k in m.lower() for k in ["universal", "disk.yandex", "mega.nz", "cloud.mail", "mediafire", "drive.google", "pixeldrain", "s905x"]):
                print("  ->", m)
    except Exception as e:
        print("ERR:", page, e)
