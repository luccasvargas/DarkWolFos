import math
import os
from PIL import Image, ImageDraw

OUT_DIR = r"C:\Users\lucca\.gemini\antigravity\scratch\dark-wolf-os\app\res\drawable-xhdpi"
PREVIEW_PATH = r"C:\Users\lucca\.gemini\antigravity\brain\327ad31c-61d5-4e65-8f55-5e91c3e77931\scratch\icons_v32_sheet2.png"
os.makedirs(OUT_DIR, exist_ok=True)

SS = 512
FINAL = 64


def make_canvas():
    return Image.new("RGBA", (SS, SS), (0, 0, 0, 0))


def draw_round_line(draw, p1, p2, width, color=(255, 255, 255, 255)):
    draw.line([p1, p2], fill=color, width=width)
    r = width / 2.0
    for x, y in (p1, p2):
        draw.ellipse([x - r, y - r, x + r, y + r], fill=color)


def draw_round_arc(draw, bbox, start_deg, end_deg, width, color=(255, 255, 255, 255)):
    x0, y0, x1, y1 = bbox
    cx, cy = (x0 + x1) / 2.0, (y0 + y1) / 2.0
    rx = (x1 - x0) / 2.0
    steps = max(100, int(abs(end_deg - start_deg) * 1.8))
    pts = []
    for i in range(steps + 1):
        deg = start_deg + (end_deg - start_deg) * (i / steps)
        rad = math.radians(deg)
        pts.append((cx + math.cos(rad) * rx, cy + math.sin(rad) * rx))
    r = width / 2.0
    for x, y in pts:
        draw.ellipse([x - r, y - r, x + r, y + r], fill=color)
    return pts[0], pts[-1]


def gen_gear():
    """
    Modern Apple / Android TV Settings Cog:
    6 wide, low-profile rounded teeth fused into a thick ring + clean center circle.
    Zero skinny spokes -> impossible to look like a ship steering wheel!
    """
    img = make_canvas()
    d = ImageDraw.Draw(img)
    cx, cy = SS / 2.0, SS / 2.0

    # Smooth cosine-modulated radial gear contour: 6 broad, blunt teeth with rounded shoulders!
    r_mid = 176.0
    amp = 26.0
    n_teeth = 6
    pts = []
    for k in range(360):
        ang = math.radians(k)
        # Shaped cosine wave (clamped/flattened top & valley so teeth look like real machined cogs)
        raw = math.cos(n_teeth * ang)
        shaped = max(-0.78, min(0.78, raw * 1.28)) / 0.78
        rad = r_mid + amp * shaped
        pts.append((cx + math.cos(ang) * rad, cy + math.sin(ang) * rad))

    d.polygon(pts, fill=(255, 255, 255, 255))
    # Clean inner hole (thick mechanical wall)
    r_hole = 74.0
    d.ellipse([cx - r_hole, cy - r_hole, cx + r_hole, cy + r_hole], fill=(0, 0, 0, 0))
    return img


def draw_arrowhead_at(draw, cx, cy, r, deg, clockwise=True, size=82):
    rad = math.radians(deg)
    px = cx + math.cos(rad) * r
    py = cy + math.sin(rad) * r
    tx = -math.sin(rad) if clockwise else math.sin(rad)
    ty = math.cos(rad) if clockwise else -math.cos(rad)
    nx, ny = -ty, tx

    tip = (px + tx * size * 0.68, py + ty * size * 0.68)
    b1 = (px - tx * size * 0.45 + nx * size * 0.76, py - ty * size * 0.45 + ny * size * 0.76)
    b2 = (px - tx * size * 0.45 - nx * size * 0.76, py - ty * size * 0.45 - ny * size * 0.76)
    draw.polygon([tip, b1, b2], fill=(255, 255, 255, 255))


def gen_refresh():
    """Bold, unmistakably clear Apple sync/update dual circular arrows"""
    img = make_canvas()
    d = ImageDraw.Draw(img)
    cx, cy = SS / 2.0, SS / 2.0
    r = 154.0
    w = 44.0
    bbox = [cx - r, cy - r, cx + r, cy + r]

    draw_round_arc(d, bbox, 202, 326, w)
    draw_arrowhead_at(d, cx, cy, r, 328, clockwise=True, size=86)

    draw_round_arc(d, bbox, 22, 146, w)
    draw_arrowhead_at(d, cx, cy, r, 148, clockwise=True, size=86)
    return img


def gen_power():
    img = make_canvas()
    d = ImageDraw.Draw(img)
    cx, cy = SS / 2.0, SS / 2.0 + 12
    r = 162.0
    w = 44.0
    draw_round_arc(d, [cx - r, cy - r, cx + r, cy + r], -54, 234, w)
    draw_round_line(d, (cx, cy - r - 28), (cx, cy - 10), int(w))
    return img


def gen_search():
    img = make_canvas()
    d = ImageDraw.Draw(img)
    ox, oy = 228.0, 228.0
    r = 128.0
    w = 42.0
    draw_round_arc(d, [ox - r, oy - r, ox + r, oy + r], 0, 360, w)
    sx = ox + r * 0.72
    sy = oy + r * 0.72
    draw_round_line(d, (sx, sy), (426, 426), int(w))
    return img


def gen_sliders():
    img = make_canvas()
    d = ImageDraw.Draw(img)
    w = 38
    kr = 42
    rows = [(146, 210), (256, 330), (366, 195)]
    for y, kx in rows:
        draw_round_line(d, (88, y), (424, y), w)
        d.ellipse([kx - kr, y - kr, kx + kr, y + kr], fill=(255, 255, 255, 255))
    return img


def gen_noanime():
    img = make_canvas()
    d = ImageDraw.Draw(img)
    cx, cy = SS / 2.0, SS / 2.0
    r = 172.0
    w = 42.0
    draw_round_arc(d, [cx - r, cy - r, cx + r, cy + r], 0, 360, w)
    off = r * 0.68
    draw_round_line(d, (cx - off, cy - off), (cx + off, cy + off), int(w))
    return img


def gen_heart():
    img = make_canvas()
    d = ImageDraw.Draw(img)
    pts = []
    cx, cy = SS / 2.0, SS / 2.0 + 18
    scale = 11.4
    for k in range(360):
        t = math.radians(k)
        x = 16 * (math.sin(t) ** 3)
        y = -(13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t))
        pts.append((cx + x * scale, cy + y * scale))
    d.polygon(pts, fill=(255, 255, 255, 255))
    return img


icons = {
    "ic_vec_gear.png": gen_gear(),
    "ic_vec_refresh.png": gen_refresh(),
    "ic_vec_power.png": gen_power(),
    "ic_vec_search.png": gen_search(),
    "ic_vec_sliders.png": gen_sliders(),
    "ic_vec_noanime.png": gen_noanime(),
    "ic_vec_heart.png": gen_heart(),
}

sheet = Image.new("RGBA", (len(icons) * 110 + 30, 130), (20, 23, 30, 255))
sd = ImageDraw.Draw(sheet)

for idx, (fname, hi_img) in enumerate(icons.items()):
    small = hi_img.resize((FINAL, FINAL), Image.Resampling.LANCZOS)
    small.save(os.path.join(OUT_DIR, fname), "PNG")

    bx = 25 + idx * 110
    by = 25
    sd.rounded_rectangle([bx, by, bx + 80, by + 80], radius=40, fill=(32, 37, 49, 255), outline=(80, 90, 110, 255), width=2)
    icon_36 = hi_img.resize((40, 40), Image.Resampling.LANCZOS)
    sheet.paste(icon_36, (bx + 20, by + 20), icon_36)

sheet.save(PREVIEW_PATH, "PNG")
print("Updated 7 icons:", PREVIEW_PATH)
