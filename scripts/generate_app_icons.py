#!/usr/bin/env python3
"""Generate Android color launcher resources from assets/app_icon.svg."""

import io
from pathlib import Path
import xml.etree.ElementTree as ET

from PIL import Image, ImageDraw
import resvg_py

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "android/app/src/main/res"
SVG = "{http://www.w3.org/2000/svg}"
ICON_SCALE = 1.19
# Android displays the central 72dp of each 108dp adaptive layer.
ADAPTIVE_SCALE = ICON_SCALE * 72 / 108
DENSITIES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}


def render(size: int, scale: float, *, tile: bool, clock: bool) -> Image.Image:
    source = ET.parse(ROOT / "assets/app_icon.svg").getroot()
    tile_group = source.find(f"{SVG}g[@id='slate-tile']")
    clock_group = source.find(f"{SVG}g[@id='clock']")
    if not tile:
        source.remove(tile_group)
    else:
        # Android supplies the mask. Extend the slate gradient under its edges.
        background, trim = tile_group
        background.attrib.pop("rx")
        tile_group.remove(trim)
    if not clock:
        source.remove(clock_group)
    if scale != 1:
        extent = 512 / scale
        margin = (512 - extent) / 2
        source.set("viewBox", f"{margin} {margin} {extent} {extent}")
    svg = ET.tostring(source, encoding="unicode", default_namespace=None)
    return Image.open(io.BytesIO(resvg_py.svg_to_bytes(
        svg_string=svg, width=size, height=size,
    ))).convert("RGBA")


def main() -> None:
    layers = RES / "drawable-nodpi"
    layers.mkdir(exist_ok=True)
    render(512, 1, tile=True, clock=False).save(layers / "ic_launcher_observatory_background.png")
    render(512, ADAPTIVE_SCALE, tile=False, clock=True).save(
        layers / "ic_launcher_observatory_foreground.png"
    )

    size = 1024
    artwork = render(size, ICON_SCALE, tile=True, clock=True)
    for round_icon in (False, True):
        mask = Image.new("L", (size, size))
        draw = ImageDraw.Draw(mask)
        bounds = (0, 0, size - 1, size - 1)
        if round_icon:
            draw.ellipse(bounds, fill=255)
        else:
            draw.rounded_rectangle(bounds, radius=224, fill=255)
        artwork.putalpha(mask)
        name = "ic_launcher_round" if round_icon else "ic_launcher"
        for density, pixels in DENSITIES.items():
            artwork.resize((pixels, pixels), Image.Resampling.LANCZOS).save(
                RES / f"mipmap-{density}" / f"{name}.png"
            )
        if not round_icon:
            assets = ROOT / "assets"
            artwork.resize((256, 256), Image.Resampling.LANCZOS).save(assets / "app_icon.png")
            ico_sizes = [(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)]
            artwork.save(assets / "app_icon.ico", format="ICO", sizes=ico_sizes)

    print("Generated Android adaptive layers, density-specific launcher icons, and desktop PNG/ICO assets.")


if __name__ == "__main__":
    main()
