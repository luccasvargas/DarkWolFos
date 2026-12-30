import re
import urllib.request

def fetch(url):
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64)"})
    return urllib.request.urlopen(req, timeout=20).read().decode("utf-8", "ignore")

for k_url in ["https://dl.khadas.com/products/vim3/tools/", "https://dl.khadas.com/products/vim1/tools/"]:
    try:
        h = fetch(k_url)
        print("KHADAS:", k_url)
        for m in re.findall(r'href="([^"]+)"', h):
            if any(w in m.lower() for w in ["burn", "card", "7z", "zip", "rar"]):
                print("  ->", m)
    except Exception as e:
        print("KHADAS ERR:", k_url, e)

try:
    h2 = fetch("https://slimboxtv.ru/")
    print("SLIMBOX HOME OK, len=", len(h2))
    s905_urls = sorted(set(re.findall(r'https://slimboxtv\.ru/[^"\'\s<>]+', h2)))
    for u in s905_urls:
        if any(w in u.lower() for w in ["s905x", "universal", "instruk", "burn"]):
            print("  ->", u)
except Exception as e:
    print("SLIMBOX ERR:", e)
