"""Generate Android launcher icons from app_icon.png using Pillow.

Outputs:
  - Legacy density icons: mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/
    ic_launcher.png (48/72/96/144/192) + rounded variants (circular alpha mask).
  - Adaptive foreground: drawable/ic_launcher_foreground.png (432x432),
    art scaled into the central 66% safe zone, transparent elsewhere.
Background is a plain #DCE3F5 color resource (values/ic_launcher_background.xml),
referenced from the adaptive-icon XMLs; no raster background is generated.
"""
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "app_icon.png"
RES = ROOT / "app" / "src" / "main" / "res"

DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}
FOREGROUND_CANVAS = 432  # 108dp at xxxhdpi
SAFE_FRACTION = 0.66


def load_square(path: Path) -> Image.Image:
    im = Image.open(path).convert("RGBA")
    w, h = im.size
    side = min(w, h)
    left, top = (w - side) // 2, (h - side) // 2
    return im.crop((left, top, left + side, top + side))


def circle_masked(im: Image.Image) -> Image.Image:
    out = im.copy()
    mask = Image.new("L", out.size, 0)
    ImageDraw.Draw(mask).ellipse([0, 0, out.width, out.height], fill=255)
    out.putalpha(mask)
    return out


def main() -> None:
    art = load_square(SRC)
    written: list[str] = []

    for density, size in DENSITIES.items():
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        icon = art.resize((size, size), Image.LANCZOS)
        icon.save(folder / "ic_launcher.png")
        circle_masked(icon).save(folder / "ic_launcher_round.png")
        written += [f"{density}/ic_launcher.png", f"{density}/ic_launcher_round.png"]

    # Adaptive foreground: art inside the central 66% safe zone of 432x432.
    fg_size = round(FOREGROUND_CANVAS * SAFE_FRACTION)
    foreground = Image.new("RGBA", (FOREGROUND_CANVAS, FOREGROUND_CANVAS), (0, 0, 0, 0))
    inner = art.resize((fg_size, fg_size), Image.LANCZOS)
    offset = (FOREGROUND_CANVAS - fg_size) // 2
    foreground.paste(inner, (offset, offset), inner)
    fg_path = RES / "drawable" / "ic_launcher_foreground.png"
    fg_path.parent.mkdir(parents=True, exist_ok=True)
    foreground.save(fg_path)
    written.append(f"drawable/ic_launcher_foreground.png ({fg_size}px art in {FOREGROUND_CANVAS}px canvas)")

    print(f"source: {SRC.name} {art.size[0]}x{art.size[1]}")
    for name in written:
        print("wrote", name)
    print(f"done: {len(written)} files")


if __name__ == "__main__":
    main()
