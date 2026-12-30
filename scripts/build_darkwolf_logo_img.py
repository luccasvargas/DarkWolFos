import gzip
import os
import struct
import zlib
from io import BytesIO
from PIL import Image

ROM_IMG = r"C:\Users\lucca\Desktop\DarkWolf_Kit\Gravar_MicroSD\s905x_wifi_rtl_all_atv_9_22.img"
BOOT_PREVIEW = r"C:\Users\lucca\.gemini\antigravity\scratch\dark-wolf-os\assets\bootanim_v2_preview.png"
OUT_LOGO = r"C:\Users\lucca\.gemini\antigravity\scratch\dark-wolf-os\dist\darkwolf_logo.img"

LOGO_OFF = 12148036
LOGO_SIZE = 948528

def image_to_rgb565_bmp(img: Image.Image, template_header: bytes) -> bytes:
    """Encode 1920x1080 RGB image into exact 16-bit RGB565 BI_BITFIELDS BMP matching Amlogic U-Boot."""
    w, h = img.size
    raw_rgb = img.convert("RGB").tobytes()
    # BMP stores rows bottom-to-top when height > 0
    row_stride = w * 3
    out_pixels = bytearray(w * h * 2)
    dst = 0
    for y in range(h - 1, -1, -1):
        row_start = y * row_stride
        row = raw_rgb[row_start : row_start + row_stride]
        for x in range(0, row_stride, 3):
            r = row[x]
            g = row[x + 1]
            b = row[x + 2]
            rgb565 = ((r & 0xF8) << 8) | ((g & 0xFC) << 3) | (b >> 3)
            out_pixels[dst] = rgb565 & 0xFF
            out_pixels[dst + 1] = (rgb565 >> 8) & 0xFF
            dst += 2
    hdr = bytearray(template_header)
    pix_off = struct.unpack("<I", hdr[10:14])[0]
    total_size = pix_off + len(out_pixels)
    struct.pack_into("<I", hdr, 2, total_size)
    struct.pack_into("<I", hdr, 34, len(out_pixels))
    return bytes(hdr[:pix_off]) + bytes(out_pixels)

def main():
    with open(ROM_IMG, "rb") as f:
        f.seek(LOGO_OFF)
        orig = f.read(LOGO_SIZE)

    crc_orig, ver, magic, img_sz, img_num, align_sz = struct.unpack("<II8sIII", orig[:28])
    assert magic == b"AML_RES!"

    items = []
    for i in range(img_num):
        hdr = bytearray(orig[64 + i * 64 : 64 + (i + 1) * 64])
        imagic, icrc, isize, istart, itype, inext = struct.unpack("<6I", hdr[:24])
        name = hdr[24:56].split(b"\x00")[0].decode("ascii", "ignore")
        payload = orig[istart : istart + isize]
        items.append((hdr, name, payload, itype))

    orig_bmp = gzip.decompress(items[0][2])
    bw, bh = struct.unpack("<ii", orig_bmp[18:26])
    pix_off = struct.unpack("<I", orig_bmp[10:14])[0]
    bpp = struct.unpack("<H", orig_bmp[28:30])[0]
    print(f"Orig BMP: {bw}x{bh} {bpp}bpp pix_off={pix_off}")

    art = Image.open(BOOT_PREVIEW).convert("RGB").resize((abs(bw), abs(bh)), Image.Resampling.LANCZOS)
    new_bmp = image_to_rgb565_bmp(art, orig_bmp[:pix_off])

    gz_buf = BytesIO()
    with gzip.GzipFile(filename="bootup", mode="wb", fileobj=gz_buf, compresslevel=9, mtime=0) as gz:
        gz.write(new_bmp)
    new_boot_gz = gz_buf.getvalue()
    print(f"New 16-bit RGB565 bootup.gz: {len(new_boot_gz)} bytes")

    items[0] = (items[0][0], items[0][1], new_boot_gz, items[0][3])

    def align_up(v, a):
        return (v + a - 1) // a * a

    header_total = align_up(64 + img_num * 64, align_sz)
    out = bytearray(header_total)
    cur_off = header_total
    for idx, (hdr, name, payload, itype) in enumerate(items):
        start_off = cur_off
        end_off = align_up(start_off + len(payload), align_sz)
        out.extend(payload)
        out.extend(b"\x00" * (end_off - (start_off + len(payload))))
        cur_off = end_off
        next_hdr = (64 + (idx + 1) * 64) if idx + 1 < img_num else 0
        struct.pack_into("<6I", hdr, 0, 0x27051956, 0, len(payload), start_off, itype, next_hdr)
        out[64 + idx * 64 : 64 + (idx + 1) * 64] = hdr

    main_hdr = bytearray(orig[:64])
    struct.pack_into("<I", main_hdr, 16, len(out))
    out[0:64] = main_hdr
    new_crc = (~zlib.crc32(out[4:])) & 0xFFFFFFFF
    struct.pack_into("<I", out, 0, new_crc)

    with open(OUT_LOGO, "wb") as f:
        f.write(out)
    print(f"LOGO_16BIT_OK: {len(out)} bytes, CRC={hex(new_crc)}")

if __name__ == "__main__":
    main()
