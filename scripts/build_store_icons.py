import os
from PIL import Image, ImageDraw, ImageFilter, ImageFont

RES_DIR = r"C:\Users\lucca\.gemini\antigravity\scratch\dark-wolf-os\app\res\drawable-xhdpi"
os.makedirs(RES_DIR, exist_ok=True)

def load_font(size: int, bold: bool = True):
    candidates = [
        r"C:\Windows\Fonts\segoeuib.ttf" if bold else r"C:\Windows\Fonts\seguisb.ttf",
        r"C:\Windows\Fonts\arialbd.ttf" if bold else r"C:\Windows\Fonts\segoeui.ttf",
    ]
    for p in candidates:
        if os.path.exists(p):
            return ImageFont.truetype(p, size)
    return ImageFont.load_default()

def grad_tile(c1, c2, size=160, radius=36):
    S = size * 2
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    bg = Image.new("RGBA", (S, S), (0, 0, 0, 255))
    px = bg.load()
    for y in range(S):
        t = y / (S - 1)
        r = int(c1[0] * (1 - t) + c2[0] * t)
        g = int(c1[1] * (1 - t) + c2[1] * t)
        b = int(c1[2] * (1 - t) + c2[2] * t)
        for x in range(S):
            px[x, y] = (r, g, b, 255)
    mask = Image.new("L", (S, S), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, S - 1, S - 1), radius=radius * 2, fill=255)
    img.paste(bg, (0, 0), mask)
    return img, ImageDraw.Draw(img), S

def center_txt(d, S, text, y_off, font, fill=(255, 255, 255, 255)):
    bb = d.textbbox((0, 0), text, font=font)
    tw, th = bb[2] - bb[0], bb[3] - bb[1]
    d.text(((S - tw) / 2 - bb[0], (S - th) / 2 - bb[1] + y_off), text, font=font, fill=fill)

def save_tile(img, name):
    img.resize((160, 160), Image.Resampling.LANCZOS).save(os.path.join(RES_DIR, f"{name}.png"), optimize=True)

def main():
    # 1. Netflix
    im, d, S = grad_tile((24, 24, 28), (10, 10, 12))
    d.rectangle((106, 64, 140, 256), fill=(190, 8, 18, 255))
    d.rectangle((180, 64, 214, 256), fill=(190, 8, 18, 255))
    d.polygon([(106, 64), (140, 64), (214, 256), (180, 256)], fill=(235, 14, 24, 255))
    save_tile(im, "st_netflix")

    # 2. SmartTube
    im, d, S = grad_tile((215, 26, 36), (130, 10, 18))
    d.rounded_rectangle((64, 92, 256, 228), radius=42, fill=(255, 255, 255, 250))
    d.polygon([(138, 126), (138, 194), (198, 160)], fill=(195, 20, 28, 255))
    save_tile(im, "st_smarttube")

    # 3. Stremio ( iconic purple diamond + play )
    im, d, S = grad_tile((123, 44, 191), (58, 18, 112))
    d.polygon([(160, 56), (264, 160), (160, 264), (56, 160)], fill=(255, 255, 255, 245))
    d.polygon([(142, 124), (142, 196), (202, 160)], fill=(104, 34, 175, 255))
    save_tile(im, "st_stremio")

    # 4. CloudStream ( deep sky/indigo cloud + play )
    im, d, S = grad_tile((37, 99, 235), (20, 42, 118))
    d.ellipse((78, 110, 168, 200), fill=(255, 255, 255, 245))
    d.ellipse((118, 86, 222, 190), fill=(255, 255, 255, 245))
    d.ellipse((166, 118, 246, 198), fill=(255, 255, 255, 245))
    d.rounded_rectangle((96, 146, 226, 202), radius=24, fill=(255, 255, 255, 245))
    d.polygon([(148, 134), (148, 182), (188, 158)], fill=(29, 78, 216, 255))
    save_tile(im, "st_cloudstream")

    # 5. Kodi ( teal/azure diamond K )
    im, d, S = grad_tile((20, 178, 228), (12, 92, 156))
    d.polygon([(160, 54), (266, 160), (160, 266), (54, 160)], outline=(255, 255, 255, 245), width=16)
    center_txt(d, S, "KODI", 0, load_font(56, True))
    save_tile(im, "st_kodi")

    # 6. Downloader ( AFTV vibrant orange + down arrow )
    im, d, S = grad_tile((249, 115, 22), (185, 58, 8))
    d.rectangle((140, 74, 180, 172), fill=(255, 255, 255, 250))
    d.polygon([(98, 158), (222, 158), (160, 226)], fill=(255, 255, 255, 250))
    d.rounded_rectangle((92, 238, 228, 254), radius=8, fill=(255, 255, 255, 250))
    save_tile(im, "st_downloader")

    # 7. Max (HBO)
    im, d, S = grad_tile((0, 43, 230), (4, 12, 82))
    center_txt(d, S, "max", -4, load_font(96, True))
    save_tile(im, "st_max")

    # 8. Prime Video
    im, d, S = grad_tile((0, 168, 225), (0, 72, 128))
    center_txt(d, S, "prime", -14, load_font(68, True))
    d.arc((84, 174, 236, 232), start=18, end=162, fill=(255, 255, 255, 245), width=10)
    save_tile(im, "st_prime")

    # 9. Apple TV+
    im, d, S = grad_tile((44, 48, 56), (16, 18, 22))
    center_txt(d, S, "tv+", -2, load_font(94, True))
    save_tile(im, "st_appletv")

    # 10. Disney+
    im, d, S = grad_tile((17, 60, 207), (6, 20, 78))
    center_txt(d, S, "Disney+", 0, load_font(54, True))
    save_tile(im, "st_disney")

    # 11. Send Files to TV (SFTTV)
    im, d, S = grad_tile((16, 185, 129), (6, 95, 70))
    center_txt(d, S, "SFTTV", 0, load_font(56, True))
    save_tile(im, "st_sfttv")

    # 12. VLC
    im, d, S = grad_tile((245, 130, 32), (176, 74, 6))
    d.polygon([(160, 68), (222, 232), (98, 232)], fill=(255, 255, 255, 248))
    d.rectangle((120, 146, 200, 168), fill=(245, 130, 32, 255))
    d.rounded_rectangle((80, 226, 240, 248), radius=10, fill=(255, 255, 255, 250))
    save_tile(im, "st_vlc")

    # 13. Aurora Store
    im, d, S = grad_tile((99, 102, 241), (168, 85, 247))
    center_txt(d, S, "A", -4, load_font(124, True))
    save_tile(im, "st_aurora")

    # 14. UniTV / Custom URL Installer
    im, d, S = grad_tile((30, 64, 175), (15, 23, 42))
    center_txt(d, S, "APK", -8, load_font(68, True))
    save_tile(im, "st_apkurl")

    print("STORE_ICONS_OK: 14 tiles generated")

if __name__ == "__main__":
    main()
