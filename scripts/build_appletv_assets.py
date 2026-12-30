import math
import os
import zipfile
from io import BytesIO
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = r"C:\Users\lucca\.gemini\antigravity\scratch\dark-wolf-os"
ASSETS_DIR = os.path.join(ROOT, "assets")
RES_DRAWABLE = os.path.join(ROOT, "app", "res", "drawable-xhdpi")
BOOT_OUT = os.path.join(ROOT, "dist", "bootanimation.zip")
PREVIEW_LOGO = os.path.join(ASSETS_DIR, "flat_wolf_logo_preview.png")
PREVIEW_BOOT = os.path.join(ASSETS_DIR, "bootanim_v2_preview.png")
PREVIEW_CARDS = os.path.join(ASSETS_DIR, "cards_v2_preview.png")

os.makedirs(ASSETS_DIR, exist_ok=True)
os.makedirs(RES_DRAWABLE, exist_ok=True)
os.makedirs(os.path.dirname(BOOT_OUT), exist_ok=True)


def load_font(size: int, weight: str = "regular"):
    paths = {
        "light": [r"C:\Windows\Fonts\segoeuil.ttf", r"C:\Windows\Fonts\arial.ttf"],
        "regular": [r"C:\Windows\Fonts\segoeui.ttf", r"C:\Windows\Fonts\arial.ttf"],
        "semibold": [r"C:\Windows\Fonts\seguisb.ttf", r"C:\Windows\Fonts\segoeuib.ttf", r"C:\Windows\Fonts\arialbd.ttf"],
        "bold": [r"C:\Windows\Fonts\segoeuib.ttf", r"C:\Windows\Fonts\arialbd.ttf"],
    }
    for p in paths.get(weight, paths["regular"]):
        if os.path.exists(p):
            return ImageFont.truetype(p, size)
    return ImageFont.load_default()


def draw_flat_wolf_mark(size: int = 512, fg=(245, 247, 250, 255)) -> Image.Image:
    """
    Ultra-minimalist, serious, Apple-grade flat geometric wolf emblem (pure silhouette + 3 surgical cuts).
    Inspired by luxury industrial minimalism (Apple / Polestar / Wolves geometric restraint).
    Rendered at 4x supersampling for razor-sharp vector edges.
    """
    S = size * 4
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    def pt(nx: float, ny: float):
        cx, cy = S * 0.5, S * 0.52
        scale = S * 0.43
        return (cx + nx * scale, cy + ny * scale)

    def poly(coords, color):
        d.polygon([pt(x, y) for x, y in coords], fill=color)

    def sym_poly(right_coords, color):
        poly(right_coords, color)
        poly([(-x, y) for x, y in right_coords], color)

    # Pure iconic geometric wolf silhouette: noble tall ears, sleek cheek sweep, tapered muzzle
    outer = [
        (0.00, -0.44),   # forehead crown
        (0.24, -0.48),   # inner ear base
        (0.56, -0.94),   # sharp ear apex
        (0.74, -0.28),   # outer ear edge
        (0.88,  0.02),   # sleek cheek point
        (0.62,  0.34),   # lower cheek sweep
        (0.28,  0.76),   # tapered muzzle side
        (0.00,  0.94),   # clean chin vertex
        (-0.28, 0.76),
        (-0.62, 0.34),
        (-0.88, 0.02),
        (-0.74, -0.28),
        (-0.56, -0.94),
        (-0.24, -0.48),
    ]
    poly(outer, fg)

    cut = (0, 0, 0, 0)

    # 1. Subtle architectural inner-ear negative-space wedge
    sym_poly([
        (0.41, -0.46),
        (0.54, -0.74),
        (0.61, -0.34),
    ], cut)

    # 2. Razor-sharp slanted wolf eyes (only 2 clean geometric slits — instant wolf identity!)
    sym_poly([
        (0.15,  0.02),
        (0.52, -0.14),
        (0.44,  0.05),
        (0.18,  0.09),
    ], cut)

    # 3. Single continuous minimal Y-brow / snout bridge highlight (ultra-clean negative space)
    poly([
        (0.00, -0.24),
        (0.045, -0.24),
        (0.032,  0.46),
        (0.14,   0.56),
        (0.00,   0.72),
        (-0.14,  0.56),
        (-0.032, 0.46),
        (-0.045, -0.24),
    ], cut)

    # 4. Subtle tonal plane (12% darker silver) on right half for Apple anodized flat depth
    shadow_layer = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow_layer)
    sd.rectangle((S // 2, 0, S, S), fill=(0, 0, 0, 28))
    # Mask shadow strictly to the wolf alpha
    wolf_alpha = img.getchannel("A")
    sh_alpha = shadow_layer.getchannel("A")
    from PIL import ImageChops
    masked_alpha = ImageChops.multiply(wolf_alpha, sh_alpha)
    shadow_layer.putalpha(masked_alpha)
    img = Image.alpha_composite(img, shadow_layer)

    return img.resize((size, size), Image.Resampling.LANCZOS)


def make_gradient_rect(w: int, h: int, c_top, c_bot, radial_glow=None) -> Image.Image:
    base = Image.new("RGBA", (w, h), (0, 0, 0, 255))
    px = base.load()
    for y in range(h):
        t = y / max(1, h - 1)
        r = int(c_top[0] * (1 - t) + c_bot[0] * t)
        g = int(c_top[1] * (1 - t) + c_bot[1] * t)
        b = int(c_top[2] * (1 - t) + c_bot[2] * t)
        for x in range(w):
            px[x, y] = (r, g, b, 255)
    if radial_glow:
        glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        gd = ImageDraw.Draw(glow)
        cx, cy, rad, col = radial_glow
        gd.ellipse((cx - rad, cy - rad, cx + rad, cy + rad), fill=col)
        glow = glow.filter(ImageFilter.GaussianBlur(radius=int(rad * 0.42)))
        base = Image.alpha_composite(base, glow)
    return base


def draw_centered_text(draw, text, cx, cy, font, fill, tracking=0):
    if tracking == 0:
        bbox = draw.textbbox((0, 0), text, font=font)
        tw, th = bbox[2] - bbox[0], bbox[3] - bbox[1]
        draw.text((cx - tw / 2 - bbox[0], cy - th / 2 - bbox[1]), text, font=font, fill=fill)
    else:
        widths = [draw.textbbox((0, 0), ch, font=font)[2] for ch in text]
        total_w = sum(widths) + tracking * max(0, len(text) - 1)
        bbox = draw.textbbox((0, 0), "Ag", font=font)
        th = bbox[3] - bbox[1]
        x = cx - total_w / 2
        y = cy - th / 2 - bbox[1]
        for ch, cw in zip(text, widths):
            draw.text((x, y), ch, font=font, fill=fill)
            x += cw + tracking


def generate_fullbleed_cards(wolf_mark: Image.Image):
    """Generate Apple TV full-bleed 480x300 artwork cards for Top Shelf Dock."""
    W, H = 480, 300
    cards = {}

    # 1. SmartTube — Deep cinema crimson with razor-clean white rounded play emblem
    c = make_gradient_rect(W, H, (195, 24, 34), (112, 10, 18), (W * 0.5, H * 0.25, 190, (255, 75, 75, 75)))
    d = ImageDraw.Draw(c)
    # Clean Apple-style pill play screen
    d.rounded_rectangle((158, 84, 322, 196), radius=34, fill=(255, 255, 255, 248))
    d.polygon([(224, 114), (224, 166), (272, 140)], fill=(180, 20, 28, 255))
    draw_centered_text(d, "SmartTube", W // 2, 236, load_font(34, "semibold"), (255, 255, 255, 245))
    cards["card_smarttube"] = c

    # 2. UniTV — Deep sapphire/midnight glass with crisp U-play geometric mark
    c = make_gradient_rect(W, H, (18, 62, 138), (9, 24, 62), (W * 0.5, H * 0.28, 200, (78, 165, 255, 85)))
    d = ImageDraw.Draw(c)
    d.rounded_rectangle((186, 62, 294, 170), radius=28, outline=(255, 255, 255, 235), width=8)
    d.polygon([(226, 94), (226, 138), (266, 116)], fill=(255, 255, 255, 245))
    draw_centered_text(d, "UniTV", W // 2, 224, load_font(42, "bold"), (255, 255, 255, 250), tracking=2)
    cards["card_unitv"] = c

    # 3. Netflix — Pure matte obsidian with bold iconic crimson N monogram
    c = make_gradient_rect(W, H, (18, 18, 20), (8, 8, 10), (W * 0.5, H * 0.5, 190, (229, 9, 20, 58)))
    d = ImageDraw.Draw(c)
    # Clean flat architectural N
    nw, nh = 112, 158
    x0, y0 = (W - nw) // 2, (H - nh) // 2
    bar = 30
    d.rectangle((x0, y0, x0 + bar, y0 + nh), fill=(195, 8, 18, 255))
    d.rectangle((x0 + nw - bar, y0, x0 + nw, y0 + nh), fill=(195, 8, 18, 255))
    d.polygon([(x0, y0), (x0 + bar, y0), (x0 + nw, y0 + nh), (x0 + nw - bar, y0 + nh)], fill=(235, 14, 24, 255))
    cards["card_netflix"] = c

    # 4. Prime Video — Signature deep Amazon ocean blue with crisp prime typography + arc
    c = make_gradient_rect(W, H, (0, 128, 188), (0, 52, 98), (W * 0.5, H * 0.3, 210, (55, 198, 255, 78)))
    d = ImageDraw.Draw(c)
    draw_centered_text(d, "prime video", W // 2, 128, load_font(54, "bold"), (255, 255, 255, 252))
    # Minimal smile arc underneath
    d.arc((154, 148, 326, 206), start=18, end=162, fill=(255, 255, 255, 240), width=7)
    d.polygon([(316, 178), (332, 174), (324, 192)], fill=(255, 255, 255, 240))
    cards["card_prime"] = c

    # 5. Apple TV — Sleek anodized carbon-titanium with razor-clean tv+ typography
    c = make_gradient_rect(W, H, (38, 41, 48), (15, 17, 21), (W * 0.5, H * 0.2, 220, (255, 255, 255, 34)))
    d = ImageDraw.Draw(c)
    draw_centered_text(d, "tv+", W // 2, 142, load_font(96, "semibold"), (248, 250, 252, 252), tracking=-2)
    cards["card_appletv"] = c

    # 6. DarkWolF Cinema — Obsidian velvet + flat wolf emblem + Cinema label
    c = make_gradient_rect(W, H, (28, 32, 42), (10, 12, 16), (W * 0.5, H * 0.25, 200, (190, 215, 255, 42)))
    wm = wolf_mark.copy()
    wm.thumbnail((116, 116), Image.Resampling.LANCZOS)
    c.alpha_composite(wm, ((W - wm.width) // 2, 54))
    d = ImageDraw.Draw(c)
    draw_centered_text(d, "Cinema", W // 2, 222, load_font(34, "semibold"), (245, 247, 250, 245), tracking=3)
    cards["card_cinema"] = c

    for name, img in cards.items():
        img.convert("RGB").save(os.path.join(RES_DRAWABLE, f"{name}.png"), optimize=True)

    # Save a contact sheet preview of all 6 cards for visual QA
    sheet = Image.new("RGB", (W * 3 + 48, H * 2 + 36), (6, 7, 10))
    keys = ["card_smarttube", "card_unitv", "card_netflix", "card_prime", "card_appletv", "card_cinema"]
    for idx, k in enumerate(keys):
        gx, gy = idx % 3, idx // 3
        sheet.paste(cards[k].convert("RGB"), (12 + gx * (W + 12), 12 + gy * (H + 12)))
    sheet.save(PREVIEW_CARDS)


def generate_bootanimation(wolf_mark: Image.Image):
    W, H = 1280, 720
    wm = wolf_mark.copy()
    wm.thumbnail((224, 224), Image.Resampling.LANCZOS)

    title_font = load_font(48, "light")
    title_bold = load_font(48, "semibold")

    halo_base = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    hd = ImageDraw.Draw(halo_base)
    hd.ellipse((W // 2 - 200, H // 2 - 250, W // 2 + 200, H // 2 + 120), fill=(210, 224, 242, 26))
    halo_base = halo_base.filter(ImageFilter.GaussianBlur(72))

    def draw_brand_wordmark(od, cx, y, alpha):
        # Exact user spelling: DarkWolFos (D, W, F uppercase; rest lowercase) — uniform sleek Apple weight
        main_w = od.textbbox((0, 0), "DarkWolF", font=title_bold)[2]
        os_w = od.textbbox((0, 0), "os", font=title_font)[2]
        total_w = main_w + os_w + 2
        x = cx - total_w / 2
        od.text((x, y), "DarkWolF", font=title_bold, fill=(248, 250, 252, int(255 * alpha)))
        od.text((x + main_w + 2, y), "os", font=title_font, fill=(148, 158, 174, int(230 * alpha)))

    def ease_out(t: float) -> float:
        t = max(0.0, min(1.0, t))
        return 1.0 - (1.0 - t) ** 3

    def render(a_logo, scale, a_text, line_p, phase):
        canvas = Image.new("RGBA", (W, H), (0, 0, 0, 255))
        if a_logo > 0.01:
            pulse = 0.5 - 0.5 * math.cos(phase * 2 * math.pi)
            h = halo_base.copy()
            h.putalpha(h.getchannel("A").point(lambda v: int(v * a_logo * (0.6 + 0.4 * pulse))))
            canvas = Image.alpha_composite(canvas, h)

            nw, nh = max(1, int(wm.width * scale)), max(1, int(wm.height * scale))
            w_s = wm.resize((nw, nh), Image.Resampling.LANCZOS)
            if a_logo < 0.999:
                w_s.putalpha(w_s.getchannel("A").point(lambda v: int(v * a_logo)))
            canvas.alpha_composite(w_s, ((W - nw) // 2, H // 2 - nh // 2 - 58))

        ov = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        od = ImageDraw.Draw(ov)
        if a_text > 0.01:
            draw_brand_wordmark(od, W // 2, H // 2 + 96, a_text)
        if line_p > 0.01:
            half = int(116 * line_p)
            ly = H // 2 + 174
            od.line((W // 2 - half, ly, W // 2 + half, ly), fill=(72, 80, 94, int(150 * a_text)), width=2)
            gx = int((W // 2 - half) + (2 * half) * (0.5 + 0.5 * math.sin(phase * 2 * math.pi - math.pi / 2)))
            od.line((max(W // 2 - half, gx - 38), ly, min(W // 2 + half, gx + 38), ly),
                    fill=(242, 246, 252, int(245 * a_text)), width=2)
        canvas = Image.alpha_composite(canvas, ov)
        return canvas.convert("RGB")

    with zipfile.ZipFile(BOOT_OUT, "w", compression=zipfile.ZIP_STORED) as zf:
        zf.writestr("desc.txt", b"1920 1080 30\np 1 0 part0\np 0 0 part1\n")
        for i in range(36):
            t = i / 35.0
            el = ease_out(min(1.0, t / 0.7))
            et = ease_out(max(0.0, (t - 0.28) / 0.65))
            ep = ease_out(max(0.0, (t - 0.48) / 0.52))
            frame = render(el, 0.90 + 0.10 * el, et, ep, 0.0)
            buf = BytesIO()
            frame.save(buf, format="JPEG", quality=92, optimize=True)
            zf.writestr(f"part0/{i:04d}.jpg", buf.getvalue())
        for i in range(36):
            phase = i / 36.0
            frame = render(1.0, 1.0, 1.0, 1.0, phase)
            if i == 18:
                frame.save(PREVIEW_BOOT)
            buf = BytesIO()
            frame.save(buf, format="JPEG", quality=92, optimize=True)
            zf.writestr(f"part1/{i:04d}.jpg", buf.getvalue())


def main():
    wolf = draw_flat_wolf_mark(512)
    wolf.save(os.path.join(ASSETS_DIR, "flat_wolf_mark.png"))

    # Preview card of the flat logo on pure obsidian
    prev = Image.new("RGBA", (600, 340), (6, 7, 10, 255))
    w_prev = wolf.copy()
    w_prev.thumbnail((170, 170), Image.Resampling.LANCZOS)
    prev.alpha_composite(w_prev, ((600 - w_prev.width) // 2, 48))
    pd = ImageDraw.Draw(prev)
    draw_centered_text(pd, "DarkWolFos", 300, 265, load_font(44, "semibold"), (245, 247, 250, 255), tracking=2)
    prev.convert("RGB").save(PREVIEW_LOGO)

    # App header mark (144x144)
    hm = wolf.copy()
    hm.thumbnail((144, 144), Image.Resampling.LANCZOS)
    hm.save(os.path.join(RES_DRAWABLE, "wolf_mark.png"))

    # App icon (192x192)
    ic = make_gradient_rect(192, 192, (26, 29, 36), (7, 8, 11))
    wi = wolf.copy()
    wi.thumbnail((124, 124), Image.Resampling.LANCZOS)
    ic.alpha_composite(wi, ((192 - wi.width) // 2, (192 - wi.height) // 2))
    ic.convert("RGB").save(os.path.join(RES_DRAWABLE, "ic_launcher.png"))

    # Android TV Banner (320x180)
    ban = make_gradient_rect(320, 180, (20, 22, 28), (6, 7, 10))
    wb = wolf.copy()
    wb.thumbnail((78, 78), Image.Resampling.LANCZOS)
    ban.alpha_composite(wb, ((320 - wb.width) // 2, 24))
    bd = ImageDraw.Draw(ban)
    draw_centered_text(bd, "DarkWolFos", 160, 134, load_font(26, "semibold"), (245, 247, 250, 255), tracking=1)
    ban.convert("RGB").save(os.path.join(RES_DRAWABLE, "tv_banner.png"))

    generate_fullbleed_cards(wolf)
    generate_bootanimation(wolf)
    print("ASSETS_V2_OK:", os.path.getsize(BOOT_OUT), "bytes")


if __name__ == "__main__":
    main()
