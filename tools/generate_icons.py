#!/usr/bin/env python3
"""Generates the launcher icons (mipmap PNGs + adaptive icon foregrounds)
for the License Plate Game app. Run from the repo root:
    python3 tools/generate_icons.py
"""
from PIL import Image, ImageDraw, ImageFont
import os

EU_BLUE = (0, 51, 153, 255)
PLATE_WHITE = (235, 235, 235, 255)
PLATE_BORDER = (40, 40, 40, 255)
FONT_CANDIDATES = [
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
    "/usr/share/fonts/dejavu/DejaVuSans-Bold.ttf",
    "/usr/share/fonts/TTF/DejaVuSans-Bold.ttf",
]

SIZES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
RES = os.path.join(os.path.dirname(__file__), "..", "license-plate-app", "app", "src", "main", "res")


def find_font(size):
    for path in FONT_CANDIDATES:
        if os.path.exists(path):
            try:
                return ImageFont.truetype(path, size)
            except Exception:
                pass
    return None


def draw_plate(img, scale=1.0):
    """Draws the license-plate motif onto img (RGBA) at the given scale."""
    w, h = img.size
    draw = ImageDraw.Draw(img)

    # plate geometry (centered)
    plate_w = int(w * 0.78 * scale)
    plate_h = int(h * 0.46 * scale)
    x0 = (w - plate_w) // 2
    y0 = (h - plate_h) // 2
    x1, y1 = x0 + plate_w, y0 + plate_h
    radius = max(int(plate_h * 0.16), 2)

    draw.rounded_rectangle([x0, y0, x1, y1], radius=radius, fill=PLATE_WHITE,
                           outline=PLATE_BORDER, width=max(1, int(h * 0.012)))

    # blue EU strip on the left side of the plate
    strip_w = max(int(plate_w * 0.22), int(h * 0.05))
    strip = Image.new("RGBA", (strip_w, plate_h), EU_BLUE)
    # round only the left corners: draw rounded rect mask
    mask = Image.new("L", (strip_w, plate_h), 0)
    mdraw = ImageDraw.Draw(mask)
    mdraw.rounded_rectangle([0, 0, strip_w * 2, plate_h], radius=radius, fill=255)
    strip.putalpha(mask)
    img.paste(strip, (x0, y0), strip)

    # "D" letter on the strip
    font = find_font(max(int(plate_h * 0.42), 6))
    if font:
        letter = Image.new("RGBA", img.size, (0, 0, 0, 0))
        ldraw = ImageDraw.Draw(letter)
        bbox = ldraw.textbbox((0, 0), "D", font=font)
        tw, th = bbox[2] - bbox[0], bbox[3] - bbox[1]
        ldraw.text((x0 + (strip_w - tw) / 2 - bbox[0], y0 + (plate_h - th) / 2 - bbox[1]),
                   "D", font=font, fill=(255, 204, 0, 255))
        img.alpha_composite(letter)


def main():
    for density, px in SIZES.items():
        # legacy square icon (full bleed, blue background)
        icon = Image.new("RGBA", (px, px), EU_BLUE)
        draw_plate(icon)
        d = os.path.join(RES, f"mipmap-{density}")
        os.makedirs(d, exist_ok=True)
        icon.save(os.path.join(d, "ic_launcher.png"))

        # legacy round icon
        round_icon = Image.new("RGBA", (px, px), (0, 0, 0, 0))
        mask = Image.new("L", (px, px), 0)
        ImageDraw.Draw(mask).ellipse([0, 0, px - 1, px - 1], fill=255)
        round_icon.paste(icon, (0, 0), mask)
        round_icon.save(os.path.join(d, "ic_launcher_round.png"))

        # adaptive icon foreground (transparent bg, plate at ~66% safe zone)
        fg = Image.new("RGBA", (px, px), (0, 0, 0, 0))
        draw_plate(fg, scale=0.82)
        dfg = os.path.join(RES, f"drawable-{density}")
        os.makedirs(dfg, exist_ok=True)
        fg.save(os.path.join(dfg, "ic_launcher_foreground.png"))
        print(f"{density}: {px}x{px} -> mipmap-{density}, drawable-{density}")

    # adaptive icon XMLs (API 26+)
    anydpi = os.path.join(RES, "mipmap-anydpi-v26")
    os.makedirs(anydpi, exist_ok=True)
    adaptive = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
</adaptive-icon>
"""
    with open(os.path.join(anydpi, "ic_launcher.xml"), "w") as f:
        f.write(adaptive)
    with open(os.path.join(anydpi, "ic_launcher_round.xml"), "w") as f:
        f.write(adaptive)
    print("adaptive icon XMLs written")


if __name__ == "__main__":
    main()
