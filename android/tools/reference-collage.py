#!/usr/bin/env python3
"""Glue PWA reference screens and APK still frames side by side: reference-collage.py <pwa> <apk> <out>."""
from pathlib import Path
import sys
from PIL import Image, ImageDraw, ImageFont

pwa, apk, out = (Path(a) for a in sys.argv[1:4])
out.mkdir(parents=True, exist_ok=True)
font = None
for f in ("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",):
    if Path(f).exists():
        font = ImageFont.truetype(f, 34)
for shot in sorted(apk.glob("*.png")):
    ref = next(iter(sorted(pwa.glob(shot.stem + ".*"))), None)
    right = Image.open(shot).convert("RGB")
    left = Image.open(ref).convert("RGB") if ref else Image.new("RGB", right.size, (40, 40, 40))
    h = 1830
    left = left.resize((round(left.width * h / left.height), h))
    right = right.resize((round(right.width * h / right.height), h))
    gap, top = 24, 56
    sheet = Image.new("RGB", (left.width + right.width + gap, h + top), (18, 14, 10))
    sheet.paste(left, (0, top))
    sheet.paste(right, (left.width + gap, top))
    d = ImageDraw.Draw(sheet)
    d.text((12, 8), "PWA", fill=(255, 227, 163), font=font)
    d.text((left.width + gap + 12, 8), "APK", fill=(255, 227, 163), font=font)
    sheet.resize((sheet.width // 2, sheet.height // 2)).save(out / (shot.stem + ".jpg"), quality=88)
    print("glued", shot.stem, "(no PWA reference)" if ref is None else "")
