import math
import os
import zipfile
from PIL import Image, ImageDraw, ImageEnhance, ImageFilter, ImageFont

SRC_EMBLEM = r"C:\Users\lucca\.gemini\antigravity\brain\327ad31c-61d5-4e65-8f55-5e91c3e77931\dark_wolf_emblem_minimal_1798595862794.jpg"
ROOT = r"C:\Users\lucca\.gemini\antigravity\scratch\dark-wolf-os"
ASSETS_DIR = os.path.join(ROOT, "assets")
RES_DRAWABLE = os.path.join(ROOT, "app", "res", "drawable-xhdpi")
BOOT_OUT = os.path.join(ROOT, "dist", "bootanimation.zip")
PREVIEW_OUT = os.path.join(ASSETS_DIR, "bootanim_preview.png")

os.makedirs(ASSETS_DIR, exist_ok=True)
os.makedirs(RES_DRAWABLE, exist_ok=True)
os.makedirs(os.path.dirname(BOOT_OUT), exist_ok=True)

def load_font(size: int, bold: bool = False):
    candidates = [
        r"C:\Windows\Fonts\segoeuib.ttf" if bold else r"C:\Windows\Fonts\segoeuil.ttf",
        r"C:\Windows\Fonts\segoeui.ttf",
        r"C:\Windows\Fonts\arialbd.ttf" if bold else r"C:\Windows\Fonts\arial.ttf",
    ]
    for path in candidates:
        if os.path.exists(path):
            return ImageFont.truetype(path, size)
    return ImageFont.load_default()

def remove_black_bg(img: Image.Image) -> Image.Image:
    """Convert near-black background to smooth transparency while preserving dark internal shading."""
    rgba = img.convert("RGBA")
    w, h = rgba.size
    pixels = rgba.load()
    # Flood-fill mask from outer corners so inner black eyes/nose stay solid dark!
    visited = [[False] * w for _ in range(h)]
    stack = [(0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)]
    bg_mask = Image.new("L", (w, h), 0)
    mask_px = bg_mask.load()
    while stack:
        x, y = stack.pop()
        if x < 0 or y < 0 or x >= w or y >= h or visited[y][x]:
            continue
        r, g, b, _ = pixels[x, y]
        lum = (r + g + b) // 3
        if lum <= 18:
            visited[y][x] = True
            mask_px[x, y] = 255
            stack.append((x + 1, y))
            stack.append((x - 1, y))
            stack.append((x, y + 1))
            stack.append((x, y - 1))
    # Feather mask slightly for anti-aliased silhouette edges
    feathered = bg_mask.filter(ImageFilter.GaussianBlur(radius=1.2))
    f_px = feathered.load()
    for y in range(h):
        for x in range(w):
            r, g, b, _ = pixels[x, y]
            alpha = 255 - f_px[x, y]
            pixels[x, y] = (r, g, b, alpha)
    # Trim excess transparent border around bright wolf pixels so centering is razor-sharp
    lum_mask = Image.new("L", (w, h), 0)
    lm_px = lum_mask.load()
    for y in range(h):
        for x in range(w):
            r, g, b, a = pixels[x, y]
            if a > 30 and max(r, g, b) > 42:
                lm_px[x, y] = 255
    bbox = lum_mask.getbbox() or rgba.getbbox()
    if bbox:
        pad = 12
        x0 = max(0, bbox[0] - pad)
        y0 = max(0, bbox[1] - pad)
        x1 = min(w, bbox[2] + pad)
        y1 = min(h, bbox[3] + pad)
        rgba = rgba.crop((x0, y0, x1, y1))
    return rgba

def draw_tracked_text(draw: ImageDraw.ImageDraw, text: str, center_x: int, y: int, font, fill, tracking: int):
    widths = [draw.textbbox((0, 0), ch, font=font)[2] for ch in text]
    total_w = sum(widths) + tracking * max(0, len(text) - 1)
    x = center_x - total_w / 2
    for ch, cw in zip(text, widths):
        draw.text((x, y), ch, font=font, fill=fill)
        x += cw + tracking

def ease_out_cubic(t: float) -> float:
    return 1.0 - (1.0 - max(0.0, min(1.0, t))) ** 3

def main():
    raw = Image.open(SRC_EMBLEM).convert("RGB")
    wolf_rgba = remove_black_bg(raw)
    wolf_rgba.save(os.path.join(ASSETS_DIR, "dark_wolf_emblem.png"))

    # 1. App Icon (192x192)
    icon = Image.new("RGBA", (192, 192), (7, 10, 15, 255))
    # Subtle top steel glow
    glow = Image.new("RGBA", (192, 192), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse((16, -24, 176, 136), fill=(160, 195, 235, 28))
    glow = glow.filter(ImageFilter.GaussianBlur(28))
    icon = Image.alpha_composite(icon, glow)
    w_icon = wolf_rgba.copy()
    w_icon.thumbnail((134, 134), Image.Resampling.LANCZOS)
    icon.alpha_composite(w_icon, ((192 - w_icon.width) // 2, (192 - w_icon.height) // 2))
    icon.save(os.path.join(RES_DRAWABLE, "ic_launcher.png"))

    # 2. Header mark (144x144 transparent)
    mark = wolf_rgba.copy()
    mark.thumbnail((144, 144), Image.Resampling.LANCZOS)
    mark.save(os.path.join(RES_DRAWABLE, "wolf_mark.png"))

    # 3. Android TV Banner (320x180)
    banner = Image.new("RGBA", (320, 180), (5, 7, 10, 255))
    bglow = Image.new("RGBA", (320, 180), (0, 0, 0, 0))
    bd = ImageDraw.Draw(bglow)
    bd.ellipse((60, -20, 260, 160), fill=(150, 190, 235, 32))
    bglow = bglow.filter(ImageFilter.GaussianBlur(36))
    banner = Image.alpha_composite(banner, bglow)
    w_ban = wolf_rgba.copy()
    w_ban.thumbnail((86, 86), Image.Resampling.LANCZOS)
    banner.alpha_composite(w_ban, ((320 - w_ban.width) // 2, 22))
    bdraw = ImageDraw.Draw(banner)
    draw_tracked_text(bdraw, "DARK WOLF", 160, 122, load_font(20, bold=False), (240, 244, 249, 255), tracking=6)
    draw_tracked_text(bdraw, "TV SYSTEM", 160, 148, load_font(10, bold=False), (138, 150, 168, 220), tracking=4)
    banner.convert("RGB").save(os.path.join(RES_DRAWABLE, "tv_banner.png"))

    # 4. Bootanimation 1080p (1920x1080 @ 30fps, ZIP_STORED uncompressed)
    # Using clean 1280x720 scaled natively by Android SurfaceFlinger -> 1920x1080 keeps zip ~5-7MB and ultra-fast on S905D Mali-450!
    W, H = 1280, 720
    # Wait: desc.txt specifies `1920 1080 30` or `1280 720 30` - SurfaceFlinger scales `1280 720` cleanly to 1080p or we render native 1920x1080 as crisp JPGs (Android bootanimation natively supports JPEG frames too, super fast & crisp!).
    # Using PNG or JPG: PNG is universal on Android 7-14; 1280x720 PNG frames with mostly black compress/decode super fast on S905D!
    # Even better: 1920x1080? Let's check: 1280x720 with `1920 1080 30` in desc.txt stretches cleanly 1.5x (exact 16:9 ratio) and uses 2.25x less RAM during early boot!
    base_wolf = wolf_rgba.copy()
    base_wolf.thumbnail((270, 270), Image.Resampling.LANCZOS)
    title_font = load_font(44, bold=False)
    sub_font = load_font(16, bold=False)

    # Pre-render cool ambient halo
    halo_base = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    hd = ImageDraw.Draw(halo_base)
    hd.ellipse((W // 2 - 220, H // 2 - 280, W // 2 + 220, H // 2 + 120), fill=(130, 175, 225, 42))
    halo_base = halo_base.filter(ImageFilter.GaussianBlur(70))

    def render_frame(alpha_wolf: float, scale_wolf: float, alpha_text: float, line_prog: float, pulse: float) -> Image.Image:
        canvas = Image.new("RGBA", (W, H), (0, 0, 0, 255))
        if alpha_wolf > 0.01:
            halo_opacity = alpha_wolf * (0.55 + 0.45 * pulse)
            h_img = halo_base.copy()
            h_alpha = h_img.getchannel("A").point(lambda v: int(v * halo_opacity))
            h_img.putalpha(h_alpha)
            canvas = Image.alpha_composite(canvas, h_img)

            nw = max(1, int(base_wolf.width * scale_wolf))
            nh = max(1, int(base_wolf.height * scale_wolf))
            w_scaled = base_wolf.resize((nw, nh), Image.Resampling.LANCZOS)
            if pulse > 0.0:
                w_scaled = ImageEnhance.Brightness(w_scaled).enhance(1.0 + 0.12 * pulse)
            if alpha_wolf < 0.999:
                wa = w_scaled.getchannel("A").point(lambda v: int(v * alpha_wolf))
                w_scaled.putalpha(wa)
            canvas.alpha_composite(w_scaled, ((W - nw) // 2, H // 2 - nh // 2 - 58))

        overlay = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        od = ImageDraw.Draw(overlay)
        if alpha_text > 0.01:
            t_col = (240, 245, 252, int(255 * alpha_text))
            draw_tracked_text(od, "DARK WOLF", W // 2, H // 2 + 110, title_font, t_col, tracking=18)
            s_col = (138, 152, 172, int(210 * alpha_text))
            draw_tracked_text(od, "CINEMA OS", W // 2, H // 2 + 174, sub_font, s_col, tracking=10)

        if line_prog > 0.01:
            half_len = int(140 * line_prog)
            ly = H // 2 + 216
            # Track line
            od.line((W // 2 - half_len, ly, W // 2 + half_len, ly), fill=(90, 110, 135, int(130 * alpha_text)), width=2)
            # Sliding specular dot during loop
            if pulse >= 0:
                glow_w = 52
                gx = int((W // 2 - half_len) + (2 * half_len) * (0.5 + 0.5 * math.sin(pulse * math.pi * 2 - math.pi / 2)))
                x0 = max(W // 2 - half_len, gx - glow_w // 2)
                x1 = min(W // 2 + half_len, gx + glow_w // 2)
                od.line((x0, ly, x1, ly), fill=(215, 232, 250, int(235 * alpha_text)), width=2)

        canvas = Image.alpha_composite(canvas, overlay)
        return canvas.convert("RGB")

    with zipfile.ZipFile(BOOT_OUT, "w", compression=zipfile.ZIP_STORED) as zf:
        # desc.txt MUST use Unix LF line endings and end with newline
        desc = "1920 1080 30\np 1 0 part0\np 0 0 part1\n"
        zf.writestr("desc.txt", desc.encode("ascii"))

        # part0: 36 frames (1.2s) cinematic reveal
        for i in range(36):
            t = i / 35.0
            ew = ease_out_cubic(min(1.0, t / 0.72))
            et = ease_out_cubic(max(0.0, (t - 0.30) / 0.65))
            el = ease_out_cubic(max(0.0, (t - 0.50) / 0.50))
            scale = 0.88 + 0.12 * ew
            frame = render_frame(ew, scale, et, el, 0.0)
            from io import BytesIO
            buf = BytesIO()
            frame.save(buf, format="JPEG", quality=92, optimize=True)
            zf.writestr(f"part0/{i:04d}.jpg", buf.getvalue())

        # part1: 36 frames (1.2s) smooth breathing loop
        for i in range(36):
            phase = i / 36.0
            pulse = 0.5 - 0.5 * math.cos(phase * 2.0 * math.pi)
            frame = render_frame(1.0, 1.0, 1.0, 1.0, phase)
            if i == 18:
                frame.save(PREVIEW_OUT)
            from io import BytesIO
            buf = BytesIO()
            frame.save(buf, format="JPEG", quality=92, optimize=True)
            zf.writestr(f"part1/{i:04d}.jpg", buf.getvalue())

    print("BOOTANIM_OK:", BOOT_OUT, os.path.getsize(BOOT_OUT), "bytes")
    print("PREVIEW_OK:", PREVIEW_OUT)

if __name__ == "__main__":
    main()
