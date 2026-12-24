#!/usr/bin/env python3
"""
Autonomous Melody Brand Logo Pipeline (Flat Swiss / Streaming Standard)
Generates the vector master SVG and exports Android adaptive mipmap densities.
Usage:
    python3 scripts/generate_melody_logo.py
"""
from pathlib import Path
import sys

SVG_TEMPLATE = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" width="512" height="512">
  <rect width="512" height="512" rx="112" fill="#121212"/>
  <circle cx="256" cy="256" r="184" fill="#1DB954"/>
  <rect x="150" y="216" width="26" height="80" rx="13" fill="#121212"/>
  <rect x="336" y="216" width="26" height="80" rx="13" fill="#121212"/>
  <path d="M204 316 L204 196 C204 182 222 176 230 187 L256 226 L282 187 C290 176 308 182 308 196 L308 316"
        fill="none" stroke="#121212" stroke-width="28" stroke-linecap="round" stroke-linejoin="round"/>
</svg>
"""

DENSITIES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}

def main():
    root = Path(__file__).resolve().parent.parent
    svg_path = root / "assets" / "branding" / "melody_logo.svg"
    svg_path.parent.mkdir(parents=True, exist_ok=True)
    svg_path.write_text(SVG_TEMPLATE, encoding="utf-8")
    print(f"[Melody] Vector master updated at {svg_path}")

    source_candidates = sorted((root / "app/src/main/res/drawable").glob("melody_emblem_flat*"))
    if not source_candidates:
        print("[Melody] Vector master saved; no raster foreground image found.")
        return

    try:
        from PIL import Image, ImageDraw
    except ImportError:
        print("[Melody] Install Pillow (`pip install pillow`) to rasterize mipmaps.")
        sys.exit(0)

    src_img = Image.open(source_candidates[0]).convert("RGBA")
    res_dir = root / "app/src/main/res"
    for density, px in DENSITIES.items():
        out_dir = res_dir / f"mipmap-{density}"
        out_dir.mkdir(parents=True, exist_ok=True)
        square = src_img.resize((px, px), Image.Resampling.LANCZOS)
        square.save(out_dir / "ic_launcher.png", "PNG")
        mask = Image.new("L", (px, px), 0)
        ImageDraw.Draw(mask).ellipse((0, 0, px - 1, px - 1), fill=255)
        rnd = Image.new("RGBA", (px, px), (0, 0, 0, 0))
        rnd.paste(square, (0, 0), mask)
        rnd.save(out_dir / "ic_launcher_round.png", "PNG")
    print("[Melody] Exported all Android mipmap densities successfully.")

if __name__ == "__main__":
    main()
