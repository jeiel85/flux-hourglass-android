"""Rasterize the launcher icon into the legacy mipmaps and the Play Store icon.

Single generator for the app icon. It reads the vector drawables that define
the design, so the raster output can never drift from the XML:

  app/src/main/res/drawable/ic_launcher_background.xml
  app/src/main/res/drawable/ic_launcher_foreground.xml

Outputs (paths are relative to the repository root, derived from __file__):

  app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.webp
      square, full-bleed black background with the glyph
  app/src/main/res/mipmap-{...}/ic_launcher_round.webp
      black circle with transparent corners, glyph inside
  play_store/graphics/icon-512.png
      512x512 opaque full-bleed black square (Play applies the mask)
  docs/assets/icon-{32,192,512}.png, apple-touch-icon.png (180)
      web/PWA icons, opaque full-bleed black, glyph cropped tighter
  docs/assets/icon-maskable-512.png
      PWA maskable icon: the full 108 viewport (glyph stays in the safe zone)
  docs/assets/favicon.svg
      the foreground paths copied into an SVG on a rounded black tile

Supported path syntax: absolute M, L, H, V, C, Z (the subset used by the
drawables). Anything else raises, so an unsupported edit fails loudly instead
of rendering wrong.

Rendering is supersampled (SS x the target size) and downscaled with LANCZOS
for anti-aliased edges. Strokes use round joins and caps, matching the
android:strokeLineJoin / strokeLineCap attributes.

Usage: python scripts/gen_store_icon.py
"""

import math
import re
import xml.etree.ElementTree as ET
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw

REPO_ROOT = Path(__file__).resolve().parent.parent
RES_DIR = REPO_ROOT / "app" / "src" / "main" / "res"
BACKGROUND_XML = RES_DIR / "drawable" / "ic_launcher_background.xml"
FOREGROUND_XML = RES_DIR / "drawable" / "ic_launcher_foreground.xml"
PLAY_ICON_PNG = REPO_ROOT / "play_store" / "graphics" / "icon-512.png"
WEB_DIR = REPO_ROOT / "docs" / "assets"

# Web icons crop the 108 viewport to a square window (x0, y0, size) so the
# glyph fills more of a small browser/home-screen icon than the adaptive
# icon's 66dp safe zone allows. The maskable icon keeps the full viewport.
WEB_ANY_VIEW = (14.0, 14.0, 80.0)
WEB_SMALL_VIEW = (22.0, 22.0, 64.0)
FULL_VIEW = (0.0, 0.0, 108.0)  # = VIEWPORT
WEB_PNGS = {
    "icon-32.png": (32, WEB_SMALL_VIEW),
    "icon-192.png": (192, WEB_ANY_VIEW),
    "icon-512.png": (512, WEB_ANY_VIEW),
    "apple-touch-icon.png": (180, WEB_ANY_VIEW),
    "icon-maskable-512.png": (512, FULL_VIEW),
}

VIEWPORT = 108.0
SS = 4  # supersampling factor
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"

# density bucket -> legacy launcher size in px (48dp base)
LEGACY_SIZES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}

TOKEN_RE = re.compile(r"[MLHVCZ]|-?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?")


def parse_color(value: str):
    """'#RRGGBB' or '#AARRGGBB' -> (r, g, b, a)."""
    hexpart = value.lstrip("#")
    if len(hexpart) == 6:
        hexpart = "FF" + hexpart
    if len(hexpart) != 8:
        raise ValueError(f"unsupported color: {value}")
    a = int(hexpart[0:2], 16)
    r = int(hexpart[2:4], 16)
    g = int(hexpart[4:6], 16)
    b = int(hexpart[6:8], 16)
    return r, g, b, a


def parse_path(data: str):
    """Return a list of (points, closed) subpaths in viewport units."""
    tokens = TOKEN_RE.findall(data)
    subpaths = []
    points = []
    closed = False
    cur = (0.0, 0.0)
    start = (0.0, 0.0)
    i = 0
    cmd = None

    def take(n):
        nonlocal i
        vals = []
        for _ in range(n):
            vals.append(float(tokens[i]))
            i += 1
        return vals

    def flush():
        nonlocal points, closed
        if points:
            subpaths.append((points, closed))
        points = []
        closed = False

    while i < len(tokens):
        tok = tokens[i]
        if tok in "MLHVCZ":
            cmd = tok
            i += 1
            if cmd == "Z":
                closed = True
                flush()
                cur = start
                continue
        elif cmd is None:
            raise ValueError("path data must start with a command")
        elif cmd == "Z":
            raise ValueError("numbers after Z without a command")

        if cmd == "M":
            flush()
            x, y = take(2)
            cur = (x, y)
            start = cur
            points = [cur]
            cmd = "L"  # implicit lineto after moveto
        elif cmd == "L":
            x, y = take(2)
            cur = (x, y)
            points.append(cur)
        elif cmd == "H":
            (x,) = take(1)
            cur = (x, cur[1])
            points.append(cur)
        elif cmd == "V":
            (y,) = take(1)
            cur = (cur[0], y)
            points.append(cur)
        elif cmd == "C":
            x1, y1, x2, y2, x3, y3 = take(6)
            p0 = cur
            for k in range(1, 25):
                t = k / 24.0
                mt = 1 - t
                x = (mt**3 * p0[0] + 3 * mt * mt * t * x1
                     + 3 * mt * t * t * x2 + t**3 * x3)
                y = (mt**3 * p0[1] + 3 * mt * mt * t * y1
                     + 3 * mt * t * t * y2 + t**3 * y3)
                points.append((x, y))
            cur = (x3, y3)
        else:  # pragma: no cover - guarded by TOKEN_RE
            raise ValueError(f"unsupported command {cmd}")

    flush()
    return subpaths


def load_layers(xml_path: Path):
    """Return a list of layers: dict(kind, color, width, join, cap, subpaths)."""
    root = ET.parse(xml_path).getroot()
    layers = []
    for node in root.iter("path"):
        data = node.get(ANDROID_NS + "pathData")
        if data is None:
            raise ValueError(f"{xml_path.name}: <path> without pathData")
        fill = node.get(ANDROID_NS + "fillColor")
        stroke = node.get(ANDROID_NS + "strokeColor")
        subpaths = parse_path(data)
        if fill is not None and fill.lstrip("#") not in ("00000000",):
            layers.append({
                "kind": "fill",
                "color": parse_color(fill),
                "subpaths": subpaths,
            })
        if stroke is not None:
            width = float(node.get(ANDROID_NS + "strokeWidth", "1"))
            join = node.get(ANDROID_NS + "strokeLineJoin", "miter")
            cap = node.get(ANDROID_NS + "strokeLineCap", "butt")
            if join != "round" or cap != "round":
                raise ValueError(
                    f"{xml_path.name}: only round strokes are supported")
            layers.append({
                "kind": "stroke",
                "color": parse_color(stroke),
                "width": width,
                "subpaths": subpaths,
            })
    return layers


def draw_stroke_mask(mask: Image.Image, polylines, width_px: float):
    """Union of round-joined thick segments along each polyline."""
    draw = ImageDraw.Draw(mask)
    r = width_px / 2.0
    for points, closed in polylines:
        pts = list(points)
        if closed and pts[0] != pts[-1]:
            pts.append(pts[0])
        for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
            dx, dy = x1 - x0, y1 - y0
            length = math.hypot(dx, dy)
            if length == 0:
                continue
            nx, ny = -dy / length * r, dx / length * r
            draw.polygon([
                (x0 + nx, y0 + ny), (x1 + nx, y1 + ny),
                (x1 - nx, y1 - ny), (x0 - nx, y0 - ny),
            ], fill=255)
        for x, y in pts:
            draw.ellipse([x - r, y - r, x + r, y + r], fill=255)


def draw_fill_mask(size: int, subpaths, scale: float) -> Image.Image:
    """Fill with even-odd semantics across subpaths (none of our shapes overlap by design)."""
    acc = Image.new("L", (size, size), 0)
    for points, _closed in subpaths:
        m = Image.new("L", (size, size), 0)
        ImageDraw.Draw(m).polygon(
            [(x * scale, y * scale) for x, y in points], fill=255)
        # |a - b| on 0/255 masks is XOR.
        acc = ImageChops.difference(acc, m)
    return acc


def composite_layers(canvas: Image.Image, layers, scale: float) -> Image.Image:
    size = canvas.size[0]
    for layer in layers:
        r, g, b, a = layer["color"]
        if layer["kind"] == "fill":
            mask = draw_fill_mask(size, layer["subpaths"], scale)
        else:
            mask = Image.new("L", (size, size), 0)
            draw_stroke_mask(
                mask,
                [([(x * scale, y * scale) for x, y in pts], closed)
                 for pts, closed in layer["subpaths"]],
                layer["width"] * scale,
            )
        if a != 255:
            mask = mask.point(lambda v, a=a: v * a // 255)
        solid = Image.new("RGBA", (size, size), (r, g, b, 0))
        solid.putalpha(mask)
        canvas = Image.alpha_composite(canvas, solid)
    return canvas


def render(out_px: int, round_mask: bool, view=None) -> Image.Image:
    """Render the icon at out_px square (supersampled, LANCZOS-downscaled).

    view is the (x0, y0, size) window of the 108 viewport to show; default
    is the whole viewport.
    """
    x0, y0, size = view or FULL_VIEW
    big = out_px * SS
    scale = big / size
    full = int(round(VIEWPORT * scale))
    canvas = Image.new("RGBA", (full, full), (0, 0, 0, 0))
    canvas = composite_layers(canvas, load_layers(BACKGROUND_XML), scale)
    canvas = composite_layers(canvas, load_layers(FOREGROUND_XML), scale)
    left, top = int(round(x0 * scale)), int(round(y0 * scale))
    canvas = canvas.crop((left, top, left + big, top + big))
    if round_mask:
        circle = Image.new("L", (big, big), 0)
        ImageDraw.Draw(circle).ellipse([0, 0, big - 1, big - 1], fill=255)
        canvas.putalpha(ImageChops.multiply(canvas.getchannel("A"), circle))
    out = canvas.resize((out_px, out_px), Image.LANCZOS)
    return out


def write_legacy_icons() -> None:
    for density, px in LEGACY_SIZES.items():
        out_dir = RES_DIR / f"mipmap-{density}"
        out_dir.mkdir(parents=True, exist_ok=True)
        square = render(px, round_mask=False)
        square.save(out_dir / "ic_launcher.webp", "WEBP", lossless=True)
        round_icon = render(px, round_mask=True)
        round_icon.save(out_dir / "ic_launcher_round.webp", "WEBP", lossless=True)
        print(f"wrote {out_dir / 'ic_launcher.webp'} ({px}x{px})")
        print(f"wrote {out_dir / 'ic_launcher_round.webp'} ({px}x{px})")


def write_play_icon() -> None:
    PLAY_ICON_PNG.parent.mkdir(parents=True, exist_ok=True)
    img = render(512, round_mask=False).convert("RGBA")
    img.putalpha(255)
    img.save(PLAY_ICON_PNG, "PNG")
    print(f"wrote {PLAY_ICON_PNG} (512x512)")


def write_web_icons() -> None:
    WEB_DIR.mkdir(parents=True, exist_ok=True)
    for name, (px, view) in WEB_PNGS.items():
        img = render(px, round_mask=False, view=view).convert("RGB")
        img.save(WEB_DIR / name, "PNG", optimize=True)
        print(f"wrote {WEB_DIR / name} ({px}x{px})")


def write_favicon_svg() -> None:
    """Copy the foreground paths into an SVG favicon on a rounded black tile.

    Android pathData uses the same syntax as SVG path data, so the strings
    are copied verbatim; the viewBox is WEB_SMALL_VIEW.
    """
    x0, y0, size = WEB_SMALL_VIEW
    pad = size / 32.0
    lines = [
        '<svg xmlns="http://www.w3.org/2000/svg" '
        f'viewBox="{x0:g} {y0:g} {size:g} {size:g}">',
        "  <!-- Generated by scripts/gen_store_icon.py from "
        "ic_launcher_foreground.xml. -->",
        f'  <rect x="{x0 + pad:g}" y="{y0 + pad:g}" width="{size - 2 * pad:g}" '
        f'height="{size - 2 * pad:g}" rx="{size * 14 / 64:g}" fill="#000"/>',
    ]
    root = ET.parse(FOREGROUND_XML).getroot()
    for node in root.iter("path"):
        data = node.get(ANDROID_NS + "pathData")
        fill = node.get(ANDROID_NS + "fillColor", "#00000000")
        stroke = node.get(ANDROID_NS + "strokeColor")
        attrs = [f'd="{data}"']
        attrs.append('fill="none"' if fill.lstrip("#") == "00000000"
                     else f'fill="{fill}"')
        if stroke is not None:
            attrs += [
                f'stroke="{stroke}"',
                f'stroke-width="{node.get(ANDROID_NS + "strokeWidth", "1")}"',
                f'stroke-linejoin="{node.get(ANDROID_NS + "strokeLineJoin", "miter")}"',
                f'stroke-linecap="{node.get(ANDROID_NS + "strokeLineCap", "butt")}"',
            ]
        lines.append("  <path " + " ".join(attrs) + "/>")
    lines.append("</svg>")
    out = WEB_DIR / "favicon.svg"
    out.write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")
    print(f"wrote {out}")


def main() -> None:
    write_legacy_icons()
    write_play_icon()
    write_web_icons()
    write_favicon_svg()


if __name__ == "__main__":
    main()
