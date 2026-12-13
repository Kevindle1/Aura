#!/usr/bin/env python3
"""Télécharge et prépare les images de DÉMO d'AURA TV (films ouverts Blender, CC-BY).

Usage : python3 build.py <dossier_cache> <dossier_sortie>
Sorties WebP : poster 2:3 (400x600), backdrop 16:9 (1920x1080), still 16:9 (640x360).
Les images ne servent qu'au flavor « demo » ; elles ne sont jamais embarquées en production.
"""
import subprocess, sys, urllib.parse
from pathlib import Path
from PIL import Image

Image.MAX_IMAGE_PIXELS = None
DATASET = "https://huggingface.co/datasets/LittleNyima/blender-open-movies-media/resolve/main/"
BBB = "https://huggingface.co/ligeng-dev/Big-Buck-Bunny/resolve/main/Big%20Buck%20Bunny/Big%20Buck%20Bunny.mp4"
SIZES = {"poster": (400, 600), "backdrop": (1920, 1080), "still": (640, 360)}

def fetch(cache: Path, film: str, src: str) -> Path:
    if src.startswith("video:"):
        head = cache / "bbb_head.mp4"
        if not head.exists():
            subprocess.run(["curl", "-sfL", "-r", "0-30000000", "-o", str(head), BBB], check=True)
        out = cache / f"bbb_{src[6:]}.png"
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-ss", src[6:], "-i", str(head), "-frames:v", "1", str(out)], check=True)
        return out
    out = cache / urllib.parse.quote(f"{film}/{src}", safe="")
    if not out.exists():
        url = DATASET + urllib.parse.quote(f"{film}/files/{src}")
        subprocess.run(["curl", "-sfL", "-o", str(out), url], check=True)
    return out

def cover(im: Image.Image, size):
    """Recadre au centre pour remplir exactement `size`."""
    tw, th = size
    r = max(tw / im.width, th / im.height)
    im = im.resize((round(im.width * r), round(im.height * r)), Image.LANCZOS)
    l, t = (im.width - tw) // 2, (im.height - th) // 2
    return im.crop((l, t, l + tw, t + th))

def main(cache: Path, out: Path):
    cache.mkdir(parents=True, exist_ok=True); out.mkdir(parents=True, exist_ok=True)
    for line in (Path(__file__).parent / "manifest.tsv").read_text().splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        key, kind, film, src, *crop = line.split("\t")
        im = Image.open(fetch(cache, film, src)).convert("RGB")
        if crop:
            x, y, w, h = map(float, crop[0].split(","))
            im = im.crop((round(x * im.width), round(y * im.height), round((x + w) * im.width), round((y + h) * im.height)))
        im = cover(im, SIZES[kind])
        dest = out / f"demo_{key}.webp"
        im.save(dest, "WEBP", quality=82 if kind == "backdrop" else 86, method=6)
        print(f"{dest.name:40} {dest.stat().st_size // 1024:5d} KB")

if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]))
