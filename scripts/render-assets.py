#!/usr/bin/env python3
"""
Deterministic SVG + PNG asset & benchmark chart generator for Box It Up (BIU).
Usage:
  python3 scripts/render-assets.py          # generate SVGs, block/item textures, icon, and banner
  python3 scripts/render-assets.py --chart  # also render performance_comparison.{svg,png} from docs/release/benchmark_data.json
"""
import argparse
import json
import math
import os
import shutil
from pathlib import Path

import cairo
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
TEX_BLOCK = ROOT / "src/main/resources/assets/freezefactory/textures/block"
TEX_ITEM = ROOT / "src/main/resources/assets/freezefactory/textures/item"
SVG_DIR = ROOT / "docs/design/svg"
REL_ASSETS = ROOT / "docs/release/assets"
RES_ICON = ROOT / "src/main/resources/icon.png"
BENCH_JSON = ROOT / "docs/release/benchmark_data.json"


# ---------------------------------------------------------------------------
# Color helpers & pixel canvas (writes exact crisp PNG + clean SVG source)
# ---------------------------------------------------------------------------

def hex_to_rgba(h: str, a: int = 255):
    h = h.lstrip("#")
    if len(h) == 6:
        return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)
    if len(h) == 8:
        return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), int(h[6:8], 16))
    raise ValueError(f"Bad hex: {h}")


class PixelArtCanvas:
    def __init__(self, w: int, h: int, bg=(0, 0, 0, 0)):
        self.w = w
        self.h = h
        self.grid = [[bg for _ in range(w)] for _ in range(h)]

    def px(self, x: int, y: int, color):
        if 0 <= x < self.w and 0 <= y < self.h:
            if isinstance(color, str):
                color = hex_to_rgba(color)
            self.grid[y][x] = color

    def blend(self, x: int, y: int, color):
        if not (0 <= x < self.w and 0 <= y < self.h):
            return
        if isinstance(color, str):
            color = hex_to_rgba(color)
        sr, sg, sb, sa = color
        if sa == 0:
            return
        if sa == 255:
            self.grid[y][x] = color
            return
        dr, dg, db, da = self.grid[y][x]
        a = sa / 255.0
        inv = 1.0 - a
        r = int(round(sr * a + dr * inv))
        g = int(round(sg * a + dg * inv))
        b = int(round(sb * a + db * inv))
        na = min(255, int(round(sa + da * inv)))
        self.grid[y][x] = (r, g, b, na)

    def rect(self, x0: int, y0: int, rw: int, rh: int, color):
        for yy in range(y0, y0 + rh):
            for xx in range(x0, x0 + rw):
                self.px(xx, yy, color)

    def frame(self, x0: int, y0: int, rw: int, rh: int, color):
        for xx in range(x0, x0 + rw):
            self.px(xx, y0, color)
            self.px(xx, y0 + rh - 1, color)
        for yy in range(y0, y0 + rh):
            self.px(x0, yy, color)
            self.px(x0 + rw - 1, yy, color)

    def save(self, png_path: Path, svg_path: Path):
        png_path.parent.mkdir(parents=True, exist_ok=True)
        svg_path.parent.mkdir(parents=True, exist_ok=True)

        img = Image.new("RGBA", (self.w, self.h))
        flat = [px for row in self.grid for px in row]
        img.putdata(flat)
        img.save(png_path)

        # Run-length merge horizontal spans per row for clean compact crisp-edge SVG
        lines = [
            f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {self.w} {self.h}" '
            f'width="{self.w * 16}" height="{self.h * 16}" shape-rendering="crispEdges">'
        ]
        for y in range(self.h):
            x = 0
            while x < self.w:
                c = self.grid[y][x]
                span = 1
                while x + span < self.w and self.grid[y][x + span] == c:
                    span += 1
                if c[3] > 0:
                    fill = f"#{c[0]:02X}{c[1]:02X}{c[2]:02X}"
                    op = "" if c[3] == 255 else f' fill-opacity="{c[3]/255:.3f}"'
                    lines.append(f'  <rect x="{x}" y="{y}" width="{span}" height="1" fill="{fill}"{op}/>')
                x += span
        lines.append("</svg>\n")
        svg_path.write_text("\n".join(lines), encoding="utf-8")


# Palette: 1.21 Deepslate + Cold Iron + Copper Trim + Glacial Cyan / Amber Accents
SLATE_DARK = "#171C24"
SLATE_MID = "#232B36"
SLATE_LIGHT = "#313C4B"
IRON_DARK = "#5E6E82"
IRON_MID = "#8B9CB0"
IRON_LIGHT = "#B8C7D9"
IRON_HIGH = "#DCE7F3"
COPPER_DARK = "#8F4E2B"
COPPER_MID = "#C47444"
COPPER_LIGHT = "#E69B66"
ICE_GLOW = "#59E6FF"
ICE_SOFT = "#259DC9"
ICE_WHITE = "#D8FAFF"
AMBER_GLOW = "#FFB33B"
AMBER_DEEP = "#C96E18"
AMBER_WHITE = "#FFF0C2"


# ---------------------------------------------------------------------------
# 1. Block & Item Pixel Textures (SVG + PNG)
# ---------------------------------------------------------------------------

def draw_controller_side() -> PixelArtCanvas:
    c = PixelArtCanvas(16, 16, hex_to_rgba(SLATE_MID))
    # Outer cold-iron chassis border (x/y visible on pillars & rails)
    c.rect(0, 0, 16, 16, SLATE_DARK)
    c.rect(1, 1, 14, 14, SLATE_MID)
    # Left & right vertical armor pillars (0..2 and 13..15)
    for px in (0, 13):
        c.rect(px, 0, 3, 16, IRON_DARK)
        c.rect(px + 1, 1, 1, 14, IRON_MID)
    # Highlight outer lip & bevel
    c.rect(0, 0, 16, 2, IRON_MID)
    c.rect(1, 0, 14, 1, IRON_LIGHT)
    c.rect(0, 14, 16, 2, IRON_DARK)
    c.rect(1, 14, 14, 1, IRON_MID)
    # Copper corner brackets (3x3 outer corner studs)
    for cx, cy in ((0, 0), (13, 0), (0, 13), (13, 13)):
        c.rect(cx, cy, 3, 3, COPPER_DARK)
        c.rect(cx, cy, 2, 2, COPPER_MID)
        c.px(cx + 1, cy + 1, COPPER_LIGHT)
        c.px(cx + 2, cy + 2, IRON_LIGHT)
    # Recessed viewport cavity (3..12 x 3..12)
    c.rect(3, 3, 10, 10, "#10151C")
    c.frame(3, 3, 10, 10, "#1B232E")
    # Micro cooling louvers & dark geometric core socket in center (5..10)
    for y in (4, 11):
        for x in (4, 6, 9, 11):
            c.px(x, y, SLATE_LIGHT)
    c.rect(5, 5, 6, 6, "#14202B")
    c.frame(5, 5, 6, 6, IRON_DARK)
    c.rect(6, 6, 4, 4, "#0C141C")
    return c


def draw_controller_top() -> PixelArtCanvas:
    c = PixelArtCanvas(16, 16, hex_to_rgba(SLATE_MID))
    c.rect(0, 0, 16, 16, IRON_DARK)
    c.rect(1, 1, 14, 14, IRON_MID)
    c.frame(1, 1, 14, 14, IRON_LIGHT)
    # Copper corner caps matching side corners
    for cx, cy in ((0, 0), (13, 0), (0, 13), (13, 13)):
        c.rect(cx, cy, 3, 3, COPPER_DARK)
        c.rect(cx + 1, cy + 1, 1, 1, COPPER_LIGHT)
    # Recessed central emitter dish (2..13 x 2..13)
    c.rect(2, 2, 12, 12, SLATE_DARK)
    c.rect(3, 3, 10, 10, SLATE_MID)
    # Radial heat vents
    for pos in ((7, 3), (8, 3), (7, 12), (8, 12), (3, 7), (3, 8), (12, 7), (12, 8)):
        c.px(pos[0], pos[1], IRON_DARK)
    # Octagonal lens bezel around central core socket (5..10)
    c.rect(5, 4, 6, 8, IRON_DARK)
    c.rect(4, 5, 8, 6, IRON_DARK)
    c.rect(5, 5, 6, 6, "#0E1620")
    c.px(5, 5, IRON_LIGHT)
    c.px(10, 5, IRON_LIGHT)
    c.px(5, 10, IRON_LIGHT)
    c.px(10, 10, IRON_LIGHT)
    return c


def draw_controller_bottom() -> PixelArtCanvas:
    c = PixelArtCanvas(16, 16, hex_to_rgba(SLATE_DARK))
    c.frame(0, 0, 16, 16, IRON_DARK)
    c.rect(2, 2, 12, 12, SLATE_MID)
    c.frame(3, 3, 10, 10, SLATE_LIGHT)
    for rx, ry in ((2, 2), (12, 2), (2, 12), (12, 12)):
        c.rect(rx, ry, 2, 2, COPPER_MID)
        c.px(rx, ry, COPPER_LIGHT)
    # Structural cross ribbing
    c.rect(7, 4, 2, 8, IRON_DARK)
    c.rect(4, 7, 8, 2, IRON_DARK)
    return c


def draw_controller_core() -> PixelArtCanvas:
    """16x16 white-cyan faceted crystal texture so state RGB tint shines cleanly."""
    c = PixelArtCanvas(16, 16, (0, 0, 0, 0))
    # Outer soft halo inside 4..11
    c.rect(2, 2, 12, 12, (255, 255, 255, 45))
    c.rect(3, 3, 10, 10, (255, 255, 255, 120))
    c.rect(4, 4, 8, 8, (255, 255, 255, 215))
    c.rect(5, 5, 6, 6, (255, 255, 255, 255))
    # Crisp faceted diamond gleam
    for x, y in ((5, 5), (10, 5), (5, 10), (10, 10)):
        c.px(x, y, (210, 235, 255, 190))
    for y in range(6, 10):
        for x in range(6, 10):
            c.px(x, y, (255, 255, 255, 255))
    return c


def draw_port_casing(has_vents: bool) -> PixelArtCanvas:
    c = PixelArtCanvas(16, 16, hex_to_rgba(SLATE_MID))
    c.frame(0, 0, 16, 16, IRON_DARK)
    c.frame(1, 1, 14, 14, IRON_MID)
    c.px(1, 1, IRON_HIGH)
    c.px(14, 1, IRON_LIGHT)
    for cx, cy in ((0, 0), (14, 0), (0, 14), (14, 14)):
        c.rect(cx, cy, 2, 2, COPPER_MID)
    c.rect(3, 3, 10, 10, SLATE_MID)
    c.frame(3, 3, 10, 10, SLATE_LIGHT)
    if has_vents:
        for y in (5, 8, 11):
            c.rect(5, y, 6, 1, SLATE_DARK)
            c.rect(5, y + 1, 6, 1, "#18202A")
    else:
        c.frame(5, 5, 6, 6, IRON_DARK)
        c.rect(6, 6, 4, 4, SLATE_DARK)
        c.px(7, 7, COPPER_MID)
        c.px(8, 8, COPPER_MID)
    return c


def draw_port_front(is_input: bool) -> PixelArtCanvas:
    c = PixelArtCanvas(16, 16, hex_to_rgba(SLATE_DARK))
    c.frame(0, 0, 16, 16, IRON_MID)
    c.frame(1, 1, 14, 14, IRON_DARK)
    for cx, cy in ((0, 0), (14, 0), (0, 14), (14, 14)):
        c.rect(cx, cy, 2, 2, COPPER_LIGHT if is_input else COPPER_MID)
    ring_outer = ICE_SOFT if is_input else AMBER_DEEP
    ring_inner = ICE_GLOW if is_input else AMBER_GLOW
    ring_core = ICE_WHITE if is_input else AMBER_WHITE
    c.rect(2, 2, 12, 12, SLATE_MID)
    c.frame(3, 3, 10, 10, ring_outer)
    c.frame(4, 4, 8, 8, ring_inner)
    c.rect(5, 5, 6, 6, "#0B1016")
    # Directional chevron inside port bore
    if is_input:
        # Inward pulling arrows toward center
        for px, py in ((6, 6), (9, 6), (7, 7), (8, 7), (7, 8), (8, 8), (6, 9), (9, 9)):
            c.px(px, py, ring_inner)
        c.rect(7, 7, 2, 2, ring_core)
    else:
        # Outward discharge ring + chevron tips
        c.frame(6, 6, 4, 4, ring_core)
        c.rect(7, 7, 2, 2, ring_inner)
        for px, py in ((7, 3), (8, 3), (7, 12), (8, 12), (3, 7), (3, 8), (12, 7), (12, 8)):
            c.px(px, py, ring_core)
    return c


def draw_seal_wrench() -> PixelArtCanvas:
    c = PixelArtCanvas(16, 16, (0, 0, 0, 0))
    # Copper insulated lower handle + shaft (diagonal bottom-left -> top-right)
    handle = [(2, 13), (3, 12), (4, 11), (5, 10)]
    for x, y in handle:
        c.px(x, y, COPPER_MID)
        c.px(x + 1, y, COPPER_DARK)
        c.px(x, y - 1, COPPER_LIGHT)
    c.px(1, 14, IRON_DARK)
    c.px(2, 14, SLATE_DARK)
    # Steel neck
    for x, y in [(6, 9), (7, 8), (8, 7)]:
        c.px(x, y, IRON_MID)
        c.px(x - 1, y, IRON_LIGHT)
        c.px(x, y + 1, IRON_DARK)
    # Wrench head halo & jaw (9..14, 1..6)
    jaw = [
        (9, 4), (9, 5), (10, 3), (10, 6), (11, 2), (11, 7),
        (12, 1), (12, 6), (13, 1), (13, 5), (14, 2), (14, 4),
    ]
    for x, y in jaw:
        c.px(x, y, IRON_LIGHT)
    for x, y in [(10, 4), (10, 5), (12, 2), (12, 5), (13, 2)]:
        c.px(x, y, IRON_MID)
    # Glowing icy-blue crystal lens embedded in head
    for x, y in [(11, 3), (11, 4), (12, 3), (12, 4)]:
        c.px(x, y, ICE_GLOW)
    c.px(11, 3, ICE_WHITE)
    return c


def draw_blueprint(imprinted: bool) -> PixelArtCanvas:
    c = PixelArtCanvas(16, 16, (0, 0, 0, 0))
    if not imprinted:
        # Crisp blank engineering drafting sheet with folded corner & copper clip
        c.rect(2, 2, 12, 13, "#1C3552")
        c.frame(2, 2, 12, 13, IRON_MID)
        c.rect(3, 3, 10, 11, "#24476E")
        # Faint drafting grid lines
        for x in (5, 8, 11):
            for y in range(4, 14):
                c.px(x, y, "#2E5A8A")
        for y in (5, 8, 11):
            for x in range(3, 13):
                c.px(x, y, "#2E5A8A")
        # Corner ticks
        for px, py in ((3, 3), (12, 3), (3, 13), (12, 13)):
            c.px(px, py, IRON_HIGH)
        # Folded bottom-right corner
        c.px(12, 13, "#14273D")
        c.px(13, 13, (0, 0, 0, 0))
        c.px(13, 14, (0, 0, 0, 0))
        c.px(12, 14, IRON_DARK)
        c.px(11, 13, IRON_LIGHT)
        # Top copper clip
        c.rect(6, 1, 4, 2, COPPER_MID)
        c.rect(7, 1, 2, 1, COPPER_LIGHT)
    else:
        # Imprinted deep glacial-blue blueprint with glowing isometric cube & amber seal
        c.rect(2, 2, 12, 13, "#123A5C")
        c.frame(2, 2, 12, 13, ICE_SOFT)
        c.rect(3, 3, 10, 11, "#1D5685")
        # Isometric cube schematic in center
        for px, py in ((7, 4), (8, 4), (6, 5), (9, 5), (5, 6), (10, 6), (7, 7), (8, 7)):
            c.px(px, py, ICE_WHITE)
        for py in range(7, 11):
            c.px(5, py, ICE_GLOW)
            c.px(10, py, ICE_GLOW)
            c.px(7, py, ICE_WHITE)
            c.px(8, py, ICE_WHITE)
        for px, py in ((6, 10), (9, 10), (7, 11), (8, 11)):
            c.px(px, py, ICE_GLOW)
        # Circuit trace accents & top copper clip
        c.px(4, 4, ICE_GLOW)
        c.px(11, 4, ICE_GLOW)
        c.rect(6, 1, 4, 2, COPPER_LIGHT)
        c.rect(7, 1, 2, 1, AMBER_WHITE)
        # Amber stamp seal in bottom-right
        c.rect(10, 11, 3, 3, AMBER_DEEP)
        c.px(11, 12, AMBER_GLOW)
    return c


def draw_packaged_factory_side(filled: bool) -> PixelArtCanvas:
    c = PixelArtCanvas(16, 16, hex_to_rgba(SLATE_DARK))
    c.frame(0, 0, 16, 16, IRON_DARK)
    c.frame(1, 1, 14, 14, IRON_MID)
    c.rect(2, 2, 12, 12, SLATE_MID)
    # Recessed horizontal crate slats
    for y in (4, 7, 10, 13):
        c.rect(2, y, 12, 1, SLATE_DARK)
    # Copper corner brackets & rivets
    for cx, cy in ((0, 0), (14, 0), (0, 14), (14, 14)):
        c.rect(cx, cy, 2, 2, COPPER_MID)
        c.px(cx, cy, COPPER_LIGHT)
    if filled:
        # Copper cross strapping & glowing cyan containment diamond
        c.rect(2, 7, 12, 2, COPPER_DARK)
        c.rect(7, 2, 2, 12, COPPER_DARK)
        c.rect(5, 5, 6, 6, IRON_DARK)
        c.rect(6, 6, 4, 4, ICE_SOFT)
        c.rect(7, 7, 2, 2, ICE_WHITE)
        for px, py in ((7, 5), (8, 5), (5, 7), (5, 8), (10, 7), (10, 8), (7, 10), (8, 10)):
            c.px(px, py, ICE_GLOW)
    return c


def draw_packaged_factory_top(filled: bool) -> PixelArtCanvas:
    c = PixelArtCanvas(16, 16, hex_to_rgba(SLATE_DARK))
    c.frame(0, 0, 16, 16, IRON_MID)
    c.frame(1, 1, 14, 14, IRON_DARK)
    for cx, cy in ((0, 0), (14, 0), (0, 14), (14, 14)):
        c.rect(cx, cy, 2, 2, COPPER_MID)
    if not filled:
        # Open dark recessed crate interior
        c.rect(3, 3, 10, 10, "#0E1319")
        c.frame(3, 3, 10, 10, SLATE_LIGHT)
    else:
        # Sealed crate lid with copper strapping & glowing core latch
        c.rect(2, 2, 12, 12, SLATE_MID)
        c.rect(2, 7, 12, 2, COPPER_MID)
        c.rect(7, 2, 2, 12, COPPER_MID)
        c.rect(6, 6, 4, 4, IRON_HIGH)
        c.rect(7, 7, 2, 2, ICE_GLOW)
    return c


def draw_packaged_factory_bottom() -> PixelArtCanvas:
    c = PixelArtCanvas(16, 16, hex_to_rgba(SLATE_DARK))
    c.frame(0, 0, 16, 16, IRON_DARK)
    c.rect(2, 2, 12, 12, SLATE_MID)
    for y in (3, 7, 11):
        c.rect(2, y, 12, 2, IRON_DARK)
    for cx, cy in ((1, 1), (13, 1), (1, 13), (13, 13)):
        c.rect(cx, cy, 2, 2, COPPER_MID)
    return c


def draw_assembler_front() -> PixelArtCanvas:
    c = PixelArtCanvas(16, 16, hex_to_rgba(SLATE_DARK))
    c.rect(1, 1, 14, 14, SLATE_MID)
    for px in (0, 13):
        c.rect(px, 0, 3, 16, IRON_DARK)
        c.rect(px + 1, 1, 1, 14, IRON_MID)
    c.rect(0, 0, 16, 2, IRON_MID)
    c.rect(1, 0, 14, 1, IRON_LIGHT)
    c.rect(0, 14, 16, 2, IRON_DARK)
    for cx, cy in ((0, 0), (13, 0), (0, 13), (13, 13)):
        c.rect(cx, cy, 3, 3, COPPER_DARK)
        c.rect(cx, cy, 2, 2, COPPER_MID)
        c.px(cx + 1, cy + 1, COPPER_LIGHT)
    # Recessed robotic gantry bay
    c.rect(3, 3, 10, 10, "#0C1219")
    c.frame(3, 3, 10, 10, IRON_DARK)
    # Horizontal gantry rail + amber fabrication nozzle
    c.rect(4, 5, 8, 1, IRON_MID)
    c.rect(7, 6, 2, 2, COPPER_LIGHT)
    c.px(7, 8, AMBER_GLOW)
    c.px(8, 8, AMBER_WHITE)
    # Holographic cyan blueprint projector bar at bay base
    c.rect(5, 10, 6, 2, ICE_SOFT)
    c.rect(6, 10, 4, 1, ICE_GLOW)
    c.px(7, 10, ICE_WHITE)
    return c


def draw_assembler_side() -> PixelArtCanvas:
    c = PixelArtCanvas(16, 16, hex_to_rgba(SLATE_DARK))
    c.rect(1, 1, 14, 14, SLATE_MID)
    for px in (0, 13):
        c.rect(px, 0, 3, 16, IRON_DARK)
        c.rect(px + 1, 1, 1, 14, IRON_MID)
    c.rect(0, 0, 16, 2, IRON_MID)
    c.rect(1, 0, 14, 1, IRON_LIGHT)
    c.rect(0, 14, 16, 2, IRON_DARK)
    for cx, cy in ((0, 0), (13, 0), (0, 13), (13, 13)):
        c.rect(cx, cy, 3, 3, COPPER_DARK)
        c.rect(cx, cy, 2, 2, COPPER_MID)
        c.px(cx + 1, cy + 1, COPPER_LIGHT)
    # Recessed inspection slit with cyan/amber status conduits
    c.rect(4, 4, 8, 8, "#10161E")
    c.frame(4, 4, 8, 8, SLATE_LIGHT)
    c.rect(5, 6, 6, 1, ICE_SOFT)
    c.px(6, 6, ICE_GLOW)
    c.rect(5, 9, 6, 1, AMBER_DEEP)
    c.px(9, 9, AMBER_GLOW)
    return c


def draw_assembler_top() -> PixelArtCanvas:
    c = PixelArtCanvas(16, 16, hex_to_rgba(SLATE_MID))
    c.rect(0, 0, 16, 16, IRON_DARK)
    c.rect(1, 1, 14, 14, IRON_MID)
    c.frame(1, 1, 14, 14, IRON_LIGHT)
    for cx, cy in ((0, 0), (13, 0), (0, 13), (13, 13)):
        c.rect(cx, cy, 3, 3, COPPER_DARK)
        c.px(cx + 1, cy + 1, COPPER_LIGHT)
    # Recessed projector lens grid & alignment crosshairs
    c.rect(3, 3, 10, 10, SLATE_DARK)
    c.rect(4, 4, 8, 8, "#101924")
    c.rect(7, 4, 2, 8, IRON_DARK)
    c.rect(4, 7, 8, 2, IRON_DARK)
    c.rect(6, 6, 4, 4, ICE_SOFT)
    c.rect(7, 7, 2, 2, ICE_WHITE)
    return c


def draw_assembler_bottom() -> PixelArtCanvas:
    return draw_controller_bottom()


# ---------------------------------------------------------------------------
# 2. 64x64 Connected Tile Sheets & Effect Textures (4x4 grid of 16x16 tiles)
# ---------------------------------------------------------------------------

def draw_armored_ctm() -> PixelArtCanvas:
    """
    64x64 (4 cols x 4 rows of 16x16 CTM armor tiles):
      Row 0: (0) TL corner  (1) Top edge    (2) TR corner  (3) 1x1 standalone tile
      Row 1: (0) Left edge  (1) Center plate(2) Right edge (3) Vertical column
      Row 2: (0) BL corner  (1) Bottom edge (2) BR corner  (3) Horizontal beam
      Row 3: (0) Vented roof(1) Roof edge   (2) Base plate (3) Cutout collar
    """
    c = PixelArtCanvas(64, 64, hex_to_rgba("#1C232D"))

    def draw_tile(tx: int, ty: int, top_b: bool, bot_b: bool, left_b: bool, right_b: bool,
                  variant: str = "plate"):
        ox, oy = tx * 16, ty * 16
        # Deep brushed slate plate background
        base = "#252E3B" if variant != "roof" else "#1E2631"
        c.rect(ox, oy, 16, 16, base)
        # Clean hairline panel seam inside center plates
        if variant == "plate":
            for i in range(16):
                if not left_b and not right_b and i in (0, 15):
                    c.px(ox + i, oy + 7, "#202834")
                if not top_b and not bot_b and i in (0, 15):
                    c.px(ox + 7, oy + i, "#202834")
            # Subtle brushed metallic diagonal sheen
            c.rect(ox + 3, oy + 3, 10, 10, "#293342")
            c.px(ox + 4, oy + 4, "#313D4E")
            c.px(ox + 11, oy + 11, "#202834")
        elif variant == "roof":
            for yy in range(3, 13, 3):
                c.rect(ox + 2, oy + yy, 12, 1, "#141A22")
                c.rect(ox + 2, oy + yy + 1, 12, 1, "#2E3A4A")
        elif variant == "base":
            c.rect(ox + 2, oy + 2, 12, 12, "#192029")
            c.frame(ox + 3, oy + 3, 10, 10, "#2C3747")
        elif variant == "cutout":
            c.frame(ox, oy, 16, 16, COPPER_DARK)
            c.frame(ox + 1, oy + 1, 14, 14, COPPER_MID)
            c.rect(ox + 3, oy + 3, 10, 10, "#232B36")

        # Continuous outer perimeter frame segments (3px thick edge beams!)
        if top_b:
            c.rect(ox, oy, 16, 3, IRON_DARK)
            c.rect(ox, oy, 16, 1, IRON_LIGHT)
            c.rect(ox, oy + 1, 16, 1, IRON_MID)
            for rx in (3, 8, 12):
                c.px(ox + rx, oy + 1, SLATE_DARK)
        if bot_b:
            c.rect(ox, oy + 13, 16, 3, IRON_DARK)
            c.rect(ox, oy + 14, 16, 1, "#414E5F")
            c.rect(ox, oy + 15, 16, 1, SLATE_DARK)
            for rx in (3, 8, 12):
                c.px(ox + rx, oy + 14, IRON_MID)
        if left_b:
            c.rect(ox, oy, 3, 16, IRON_DARK)
            c.rect(ox, oy, 1, 16, IRON_LIGHT)
            c.rect(ox + 1, oy, 1, 16, IRON_MID)
            for ry in (3, 8, 12):
                c.px(ox + 1, oy + ry, SLATE_DARK)
        if right_b:
            c.rect(ox + 13, oy, 3, 16, IRON_DARK)
            c.rect(ox + 14, oy, 1, 16, "#4C5B6E")
            c.rect(ox + 15, oy, 1, 16, SLATE_DARK)
            for ry in (3, 8, 12):
                c.px(ox + 14, oy + ry, IRON_MID)

        # Heavy copper corner gussets where two perpendicular edges meet
        corners = [
            (top_b and left_b, 0, 0),
            (top_b and right_b, 13, 0),
            (bot_b and left_b, 0, 13),
            (bot_b and right_b, 13, 13),
        ]
        for cond, cx, cy in corners:
            if cond:
                c.rect(ox + cx, oy + cy, 3, 3, COPPER_DARK)
                c.rect(ox + cx + (0 if cx == 0 else 1), oy + cy + (0 if cy == 0 else 1), 2, 2, COPPER_MID)
                c.px(ox + cx + 1, oy + cy + 1, COPPER_LIGHT)
                # Diagonal frost-cyan status accent inside inner corner
                icx = ox + (3 if cx == 0 else 12)
                icy = oy + (3 if cy == 0 else 12)
                c.px(icx, icy, ICE_SOFT)

    # Row 0: Top-left, Top, Top-right, Standalone
    draw_tile(0, 0, True, False, True, False)
    draw_tile(1, 0, True, False, False, False)
    draw_tile(2, 0, True, False, False, True)
    draw_tile(3, 0, True, True, True, True)
    # Row 1: Left, Center, Right, Vertical pillar
    draw_tile(0, 1, False, False, True, False)
    draw_tile(1, 1, False, False, False, False)
    draw_tile(2, 1, False, False, False, True)
    draw_tile(3, 1, False, False, True, True)
    # Row 2: Bottom-left, Bottom, Bottom-right, Horizontal beam
    draw_tile(0, 2, False, True, True, False)
    draw_tile(1, 2, False, True, False, False)
    draw_tile(2, 2, False, True, False, True)
    draw_tile(3, 2, True, True, False, False)
    # Row 3: Vented roof, Roof edge, Heavy bottom plate, Cutout accent
    draw_tile(0, 3, False, False, False, False, variant="roof")
    draw_tile(1, 3, True, False, False, False, variant="roof")
    draw_tile(2, 3, False, False, False, False, variant="base")
    draw_tile(3, 3, False, False, False, False, variant="cutout")
    return c


def draw_frost_ctm() -> PixelArtCanvas:
    """64x64 (4x4 tiles) translucent frosted crystal casing for FROST_SHELL display mode."""
    c = PixelArtCanvas(64, 64, (190, 232, 255, 36))

    def draw_tile(tx: int, ty: int, top_b: bool, bot_b: bool, left_b: bool, right_b: bool):
        ox, oy = tx * 16, ty * 16
        c.rect(ox, oy, 16, 16, (185, 232, 255, 42))
        # Subtle diagonal crystalline sheen lines inside clear pane
        for k in range(3, 13, 4):
            c.px(ox + k, oy + k, (235, 250, 255, 115))
            c.px(ox + k + 1, oy + k, (220, 246, 255, 78))
        c.px(ox + 11, oy + 4, (255, 255, 255, 125))
        c.px(ox + 4, oy + 11, (255, 255, 255, 110))

        # Thick frosted borders on outer edges
        if top_b:
            c.rect(ox, oy, 16, 1, (235, 252, 255, 240))
            c.rect(ox, oy + 1, 16, 1, (140, 222, 255, 175))
            c.rect(ox, oy + 2, 16, 1, (195, 242, 255, 95))
        if bot_b:
            c.rect(ox, oy + 15, 16, 1, (220, 248, 255, 235))
            c.rect(ox, oy + 14, 16, 1, (120, 210, 250, 165))
            c.rect(ox, oy + 13, 16, 1, (195, 242, 255, 90))
        if left_b:
            c.rect(ox, oy, 1, 16, (235, 252, 255, 240))
            c.rect(ox + 1, oy, 1, 16, (140, 222, 255, 175))
            c.rect(ox + 2, oy, 1, 16, (195, 242, 255, 95))
        if right_b:
            c.rect(ox + 15, oy, 1, 16, (220, 248, 255, 235))
            c.rect(ox + 14, oy, 1, 16, (120, 210, 250, 165))
            c.rect(ox + 13, oy, 1, 16, (195, 242, 255, 90))

        # Crystalline white corners
        for cond, cx, cy in [
            (top_b and left_b, 0, 0),
            (top_b and right_b, 13, 0),
            (bot_b and left_b, 0, 13),
            (bot_b and right_b, 13, 13),
        ]:
            if cond:
                c.rect(ox + cx, oy + cy, 3, 3, (235, 252, 255, 245))
                c.px(ox + cx + 1, oy + cy + 1, (130, 226, 255, 255))

    draw_tile(0, 0, True, False, True, False)
    draw_tile(1, 0, True, False, False, False)
    draw_tile(2, 0, True, False, False, True)
    draw_tile(3, 0, True, True, True, True)
    draw_tile(0, 1, False, False, True, False)
    draw_tile(1, 1, False, False, False, False)
    draw_tile(2, 1, False, False, False, True)
    draw_tile(3, 1, False, False, True, True)
    draw_tile(0, 2, False, True, True, False)
    draw_tile(1, 2, False, True, False, False)
    draw_tile(2, 2, False, True, False, True)
    draw_tile(3, 2, True, True, False, False)
    for tx in range(4):
        draw_tile(tx, 3, tx == 1, False, False, False)
    return c


def draw_barrier_field() -> PixelArtCanvas:
    """64x64 seamless scrolling energy barrier grid (for RenderTypes.energySwirl)."""
    c = PixelArtCanvas(64, 64, (20, 180, 230, 22))
    #Crisp repeating 16x16 diagonal + subgrid pattern that loops seamlessly at period 64
    for y in range(64):
        for x in range(64):
            d1 = (x + y) % 16
            d2 = (x - y) % 16
            gx = x % 16
            gy = y % 16
            if d1 == 0 or d1 == 1:
                c.px(x, y, (145, 245, 255, 195 if d1 == 0 else 110))
            elif d2 == 0:
                c.px(x, y, (70, 220, 255, 130))
            elif gx == 0 or gy == 0:
                c.blend(x, y, (200, 250, 255, 70))
    return c


# ---------------------------------------------------------------------------
# 3. High-Resolution Vector Graphics via Cairo (SVGSurface + ImageSurface)
# ---------------------------------------------------------------------------

def draw_iso_box(ctx: cairo.Context, cx: float, cy: float, s: float,
                 core_rgb=(0.35, 0.90, 1.0), glow_alpha=0.85, show_label=False):
    """Draw a high-detail isometric 3D copper/iron/deepslate BIU box centered at (cx, cy)."""
    dx = s * 0.8660254
    dy = s * 0.5

    # Glow aura behind box
    rad = cairo.RadialGradient(cx, cy, s * 0.15, cx, cy, s * 1.65)
    rad.add_color_stop_rgba(0.0, core_rgb[0], core_rgb[1], core_rgb[2], 0.34 * glow_alpha)
    rad.add_color_stop_rgba(0.55, 0.12, 0.55, 0.82, 0.12 * glow_alpha)
    rad.add_color_stop_rgba(1.0, 0.05, 0.15, 0.28, 0.0)
    ctx.set_source(rad)
    ctx.arc(cx, cy, s * 1.65, 0, 2 * math.pi)
    ctx.fill()

    top = (cx, cy - s)
    left_top = (cx - dx, cy - dy)
    right_top = (cx + dx, cy - dy)
    center = (cx, cy)
    left_bot = (cx - dx, cy + dy)
    right_bot = (cx + dx, cy + dy)
    bottom = (cx, cy + s)

    def poly(pts):
        ctx.move_to(*pts[0])
        for p in pts[1:]:
            ctx.line_to(*p)
        ctx.close_path()

    # Left face (dark deepslate steel)
    poly([left_top, center, bottom, left_bot])
    g_left = cairo.LinearGradient(left_top[0], left_top[1], bottom[0], bottom[1])
    g_left.add_color_stop_rgb(0, 0.17, 0.22, 0.29)
    g_left.add_color_stop_rgb(1, 0.09, 0.12, 0.17)
    ctx.set_source(g_left)
    ctx.fill()

    # Right face (shadowed slate steel)
    poly([center, right_top, right_bot, bottom])
    g_right = cairo.LinearGradient(center[0], center[1], right_bot[0], right_bot[1])
    g_right.add_color_stop_rgb(0, 0.13, 0.17, 0.23)
    g_right.add_color_stop_rgb(1, 0.07, 0.09, 0.13)
    ctx.set_source(g_right)
    ctx.fill()

    # Top face (cool metallic top slab)
    poly([top, right_top, center, left_top])
    g_top = cairo.LinearGradient(top[0], top[1], center[0], center[1])
    g_top.add_color_stop_rgb(0, 0.34, 0.42, 0.52)
    g_top.add_color_stop_rgb(1, 0.22, 0.28, 0.36)
    ctx.set_source(g_top)
    ctx.fill()

    # Inner recessed core diamond on top face
    def lerp(p1, p2, t):
        return (p1[0] + (p2[0] - p1[0]) * t, p1[1] + (p2[1] - p1[1]) * t)

    top_mid = (cx, cy - dy)
    poly([
        lerp(top_mid, top, 0.56),
        lerp(top_mid, right_top, 0.56),
        lerp(top_mid, center, 0.56),
        lerp(top_mid, left_top, 0.56),
    ])
    ctx.set_source_rgb(0.05, 0.08, 0.12)
    ctx.fill()

    # Glowing icy-blue crystal lens inside top emitter
    poly([
        lerp(top_mid, top, 0.34),
        lerp(top_mid, right_top, 0.34),
        lerp(top_mid, center, 0.34),
        lerp(top_mid, left_top, 0.34),
    ])
    g_lens = cairo.RadialGradient(top_mid[0], top_mid[1], 1, top_mid[0], top_mid[1], s * 0.35)
    g_lens.add_color_stop_rgb(0, 0.90, 0.99, 1.0)
    g_lens.add_color_stop_rgb(0.55, core_rgb[0], core_rgb[1], core_rgb[2])
    g_lens.add_color_stop_rgb(1, 0.12, 0.52, 0.78)
    ctx.set_source(g_lens)
    ctx.fill()

    # Left & Right recessed core viewports
    lmid = ((left_top[0] + bottom[0]) * 0.5, (left_top[1] + bottom[1]) * 0.5)
    poly([
        lerp(lmid, left_top, 0.48),
        lerp(lmid, center, 0.48),
        lerp(lmid, bottom, 0.48),
        lerp(lmid, left_bot, 0.48),
    ])
    ctx.set_source_rgb(0.05, 0.08, 0.12)
    ctx.fill()
    poly([
        lerp(lmid, left_top, 0.25),
        lerp(lmid, center, 0.25),
        lerp(lmid, bottom, 0.25),
        lerp(lmid, left_bot, 0.25),
    ])
    ctx.set_source_rgba(core_rgb[0], core_rgb[1], core_rgb[2], 0.92)
    ctx.fill()

    rmid = ((right_top[0] + bottom[0]) * 0.5, (right_top[1] + bottom[1]) * 0.5)
    poly([
        lerp(rmid, center, 0.48),
        lerp(rmid, right_top, 0.48),
        lerp(rmid, right_bot, 0.48),
        lerp(rmid, bottom, 0.48),
    ])
    ctx.set_source_rgb(0.04, 0.06, 0.10)
    ctx.fill()
    poly([
        lerp(rmid, center, 0.25),
        lerp(rmid, right_top, 0.25),
        lerp(rmid, right_bot, 0.25),
        lerp(rmid, bottom, 0.25),
    ])
    ctx.set_source_rgba(0.18, 0.72, 0.92, 0.88)
    ctx.fill()

    # Cold-iron wireframe bevels + copper corner accents
    ctx.set_line_width(max(2.0, s * 0.032))
    ctx.set_line_join(cairo.LINE_JOIN_ROUND)
    ctx.set_source_rgb(0.70, 0.78, 0.86)
    poly([top, right_top, right_bot, bottom, left_bot, left_top])
    ctx.stroke()
    for p1, p2 in [(center, left_top), (center, right_top), (center, bottom)]:
        ctx.move_to(*p1)
        ctx.line_to(*p2)
        ctx.stroke()

    # Copper corner brackets (top, center, left_top, right_top, left_bot, right_bot, bottom)
    ctx.set_line_width(max(3.0, s * 0.045))
    ctx.set_source_rgb(0.84, 0.50, 0.27)
    for corner in (top, left_top, right_top, center, left_bot, right_bot, bottom):
        ctx.arc(corner[0], corner[1], s * 0.048, 0, 2 * math.pi)
        ctx.fill()

    if show_label:
        # Subtle crisp highlight rim inside top face
        ctx.select_font_face("Liberation Sans", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_BOLD)
        ctx.set_font_size(s * 0.28)
        txt = "BIU"
        ext = ctx.text_extents(txt)
        tx = cx - ext.width / 2 - ext.x_bearing
        ty = cy + s * 1.38
        bx = tx - 22
        by = ty - ext.height - 10
        bw = ext.width + 44
        bh = ext.height + 20
        ctx.set_source_rgba(0.08, 0.13, 0.20, 0.96)
        ctx.rectangle(bx, by, bw, bh)
        ctx.fill()
        ctx.set_line_width(3.0)
        ctx.set_source_rgba(0.35, 0.90, 1.0, 0.78)
        ctx.rectangle(bx, by, bw, bh)
        ctx.stroke()
        ctx.set_source_rgb(0.92, 0.98, 1.0)
        ctx.move_to(tx, ty)
        ctx.show_text(txt)


def render_icon(svg_path: Path, png_path: Path, res_icon_path: Path):
    W = H = 512

    def draw(ctx: cairo.Context):
        # Deep midnight-slate gradient backdrop
        bg = cairo.RadialGradient(W * 0.5, H * 0.40, 30, W * 0.5, H * 0.5, W * 0.72)
        bg.add_color_stop_rgb(0, 0.11, 0.16, 0.24)
        bg.add_color_stop_rgb(1, 0.05, 0.07, 0.11)
        ctx.set_source(bg)
        ctx.rectangle(0, 0, W, H)
        ctx.fill()

        # Subtle architectural grid
        ctx.set_line_width(1.5)
        ctx.set_source_rgba(0.35, 0.82, 0.98, 0.08)
        for g in range(32, W, 48):
            ctx.move_to(g, 0); ctx.line_to(g, H)
            ctx.move_to(0, g); ctx.line_to(W, g)
        ctx.stroke()

        # Rounded copper-ice outer badge frame
        pad = 20
        ctx.set_line_width(6.0)
        ctx.set_source_rgba(0.77, 0.46, 0.27, 0.55)
        ctx.rectangle(pad, pad, W - 2 * pad, H - 2 * pad)
        ctx.stroke()

        draw_iso_box(ctx, W * 0.5, H * 0.39, 134.0, show_label=True)

    render_cairo_pair(W, H, draw, svg_path, png_path)
    res_icon_path.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(png_path, res_icon_path)


def render_banner(svg_path: Path, png_path: Path):
    W, H = 1920, 600

    def draw(ctx: cairo.Context):
        bg = cairo.LinearGradient(0, 0, W, H)
        bg.add_color_stop_rgb(0, 0.05, 0.07, 0.11)
        bg.add_color_stop_rgb(0.5, 0.09, 0.13, 0.19)
        bg.add_color_stop_rgb(1, 0.05, 0.08, 0.13)
        ctx.set_source(bg)
        ctx.rectangle(0, 0, W, H)
        ctx.fill()

        # Atmospheric grid lines & diagonal energy beam accents
        ctx.set_line_width(1.2)
        ctx.set_source_rgba(0.35, 0.85, 1.0, 0.06)
        for gx in range(0, W + 1, 60):
            ctx.move_to(gx, 0); ctx.line_to(gx, H)
        for gy in range(0, H + 1, 60):
            ctx.move_to(0, gy); ctx.line_to(W, gy)
        ctx.stroke()

        # Hero isometric BIU sealed box on the left
        draw_iso_box(ctx, 320, 300, 175.0, show_label=False)

        # Top-right subtle MSPT drop motif curve
        ctx.save()
        ctx.set_source_rgba(0.95, 0.36, 0.32, 0.22)
        ctx.set_line_width(4.0)
        ctx.move_to(1500, 470)
        ctx.line_to(1840, 140)
        ctx.stroke()
        ctx.set_source_rgba(0.30, 0.90, 0.62, 0.35)
        ctx.move_to(1500, 470)
        ctx.curve_to(1640, 468, 1750, 465, 1840, 460)
        ctx.stroke()
        ctx.restore()

        # Main Title
        x0 = 590
        ctx.select_font_face("Liberation Sans", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_BOLD)
        ctx.set_font_size(104)
        ctx.set_source_rgb(0.96, 0.98, 1.0)
        ctx.move_to(x0, 232)
        ctx.show_text("BOX IT UP")

        # "(BIU)" glowing badge next to title
        ctx.set_source_rgba(0.18, 0.75, 0.95, 0.20)
        ctx.rectangle(x0 + 555, 152, 165, 86)
        ctx.fill()
        ctx.set_line_width(3.0)
        ctx.set_source_rgb(0.35, 0.90, 1.0)
        ctx.rectangle(x0 + 555, 152, 165, 86)
        ctx.stroke()
        ctx.set_font_size(58)
        ctx.move_to(x0 + 585, 215)
        ctx.show_text("BIU")

        # Subtitle
        ctx.select_font_face("Liberation Sans", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_NORMAL)
        ctx.set_font_size(34)
        ctx.set_source_rgb(0.75, 0.84, 0.93)
        ctx.move_to(x0, 305)
        ctx.show_text("Zero-Config Silent Optimization & Transactional Factory Freezing")

        # Tech meta line
        ctx.set_font_size(25)
        ctx.set_source_rgb(0.84, 0.56, 0.36)
        ctx.move_to(x0, 355)
        ctx.show_text("Minecraft 26.3  ·  NeoForge  ·  MIT Open Source  ·  Exact Resource Conservation")

        # 4 Feature Pills
        pills = [
            "Auto Silent L1/L2 Engine",
            "6 Visual Freeze Modes",
            "Instant Wake on Touch",
            "28+ Tech Mods Verified",
        ]
        px = x0
        py = 415
        ctx.select_font_face("Liberation Sans", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_BOLD)
        ctx.set_font_size(22)
        for label in pills:
            ext = ctx.text_extents(label)
            pw = ext.width + 36
            ph = 50
            ctx.set_source_rgba(0.13, 0.20, 0.29, 0.92)
            ctx.rectangle(px, py, pw, ph)
            ctx.fill()
            ctx.set_line_width(2.0)
            ctx.set_source_rgba(0.35, 0.88, 1.0, 0.55)
            ctx.rectangle(px, py, pw, ph)
            ctx.stroke()
            ctx.set_source_rgb(0.90, 0.96, 1.0)
            ctx.move_to(px + 18, py + 32)
            ctx.show_text(label)
            px += pw + 18

    render_cairo_pair(W, H, draw, svg_path, png_path)


def render_performance_chart(json_path: Path, svg_path: Path, png_path: Path):
    data = json.loads(json_path.read_text(encoding="utf-8"))
    pts = data["points"]
    if not pts:
        raise RuntimeError("No benchmark points found in benchmark_data.json")

    W, H = 1600, 900
    ml, mr, mt, mb = 140, 120, 155, 145
    pw = W - ml - mr
    ph = H - mt - mb

    max_be = max(p["factory_block_entities"] for p in pts)
    max_avg = max(max(p["vanilla_avg_mspt"], p["sealed_avg_mspt"]) for p in pts)
    if max_avg <= 4.0:
        y_max = math.ceil((max_avg * 1.25) * 2.0) / 2.0
        step = 0.5
    elif max_avg <= 10.0:
        y_max = float(math.ceil(max_avg * 1.2))
        step = 1.0
    else:
        y_max = max(55.0, math.ceil((max_avg * 1.15) / 10.0) * 10.0)
        step = 10.0

    last = pts[-1]
    reduction_pct = (1.0 - (last["sealed_avg_mspt"] / max(0.0001, last["vanilla_avg_mspt"]))) * 100.0
    speedup = last["vanilla_avg_mspt"] / max(0.0001, last["sealed_avg_mspt"])

    def x_at(be):
        return ml + (be / max_be) * pw

    def y_at(ms):
        return mt + ph - (ms / y_max) * ph

    def draw(ctx: cairo.Context):
        # Background
        bg = cairo.LinearGradient(0, 0, 0, H)
        bg.add_color_stop_rgb(0, 0.055, 0.075, 0.115)
        bg.add_color_stop_rgb(1, 0.04, 0.055, 0.085)
        ctx.set_source(bg)
        ctx.rectangle(0, 0, W, H)
        ctx.fill()

        # Header
        ctx.select_font_face("Liberation Sans", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_BOLD)
        ctx.set_font_size(40)
        ctx.set_source_rgb(0.95, 0.97, 1.0)
        ctx.move_to(ml, 68)
        ctx.show_text("Server Tick Time Scaling: Vanilla vs. Box It Up (BIU)")

        ctx.select_font_face("Liberation Sans", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_NORMAL)
        ctx.set_font_size(22)
        ctx.set_source_rgb(0.68, 0.78, 0.88)
        ctx.move_to(ml, 106)
        ctx.show_text(
            f"Minecraft 26.3 NeoForge Headless Server  ·  {pts[0]['factories']} to {last['factories']} Standard 24-Furnace Factories "
            f"({pts[0]['factory_block_entities']:,}–{last['factory_block_entities']:,} Factory Block Entities)"
        )

        # Plot Area Panel
        ctx.set_source_rgba(0.09, 0.12, 0.17, 0.88)
        ctx.rectangle(ml, mt, pw, ph)
        ctx.fill()
        ctx.set_line_width(1.5)
        ctx.set_source_rgba(0.32, 0.42, 0.54, 0.45)
        ctx.rectangle(ml, mt, pw, ph)
        ctx.stroke()

        # Horizontal gridlines + Y labels
        yv = 0.0
        ctx.select_font_face("Liberation Sans", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_NORMAL)
        ctx.set_font_size(19)
        while yv <= y_max + 0.001:
            yy = y_at(yv)
            ctx.set_line_width(1.0)
            ctx.set_source_rgba(0.35, 0.45, 0.58, 0.25)
            ctx.move_to(ml, yy); ctx.line_to(ml + pw, yy)
            ctx.stroke()
            ctx.set_source_rgb(0.72, 0.80, 0.88)
            lbl = f"{yv:.1f} ms" if step < 1.0 else f"{yv:.0f} ms"
            ext = ctx.text_extents(lbl)
            ctx.move_to(ml - ext.width - 18, yy + 6)
            ctx.show_text(lbl)
            yv += step

        # 50 ms 20-TPS budget threshold line if within range
        if y_max >= 50.0:
            yy50 = y_at(50.0)
            ctx.save()
            ctx.set_dash([10, 8])
            ctx.set_line_width(2.2)
            ctx.set_source_rgba(1.0, 0.68, 0.25, 0.78)
            ctx.move_to(ml, yy50); ctx.line_to(ml + pw, yy50)
            ctx.stroke()
            ctx.restore()
            ctx.select_font_face("Liberation Sans", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_BOLD)
            ctx.set_font_size(18)
            ctx.set_source_rgb(1.0, 0.74, 0.35)
            ctx.move_to(ml + 18, yy50 - 10)
            ctx.show_text("20 TPS Budget Limit (50.0 ms/tick)")

        # Vertical gridlines & X labels at measured factory counts
        for p in pts:
            xx = x_at(p["factory_block_entities"])
            ctx.set_line_width(1.0)
            ctx.set_source_rgba(0.35, 0.45, 0.58, 0.22)
            ctx.move_to(xx, mt); ctx.line_to(xx, mt + ph)
            ctx.stroke()
            ctx.select_font_face("Liberation Sans", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_BOLD)
            ctx.set_font_size(18)
            ctx.set_source_rgb(0.84, 0.90, 0.96)
            top_lbl = f"{p['factory_block_entities']:,}"
            ext = ctx.text_extents(top_lbl)
            ctx.move_to(xx - ext.width / 2, mt + ph + 32)
            ctx.show_text(top_lbl)
            ctx.select_font_face("Liberation Sans", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_NORMAL)
            ctx.set_font_size(16)
            ctx.set_source_rgb(0.60, 0.70, 0.80)
            sub_lbl = f"({p['factories']} box{'es' if p['factories'] > 1 else ''})"
            ext2 = ctx.text_extents(sub_lbl)
            ctx.move_to(xx - ext2.width / 2, mt + ph + 56)
            ctx.show_text(sub_lbl)

        # Axis titles
        ctx.select_font_face("Liberation Sans", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_BOLD)
        ctx.set_font_size(22)
        ctx.set_source_rgb(0.85, 0.92, 0.98)
        xlbl = "Active Factory Block Entities (Furnaces + Hoppers)"
        ext_x = ctx.text_extents(xlbl)
        ctx.move_to(ml + (pw - ext_x.width) / 2, H - 40)
        ctx.show_text(xlbl)

        ctx.save()
        ctx.translate(46, mt + ph / 2)
        ctx.rotate(-math.pi / 2)
        ylbl = "Average Server Tick Time — MSPT (Lower is Better)"
        ext_y = ctx.text_extents(ylbl)
        ctx.move_to(-ext_y.width / 2, 0)
        ctx.show_text(ylbl)
        ctx.restore()

        # Shaded savings polygon between Vanilla curve and BIU curve
        ctx.move_to(x_at(pts[0]["factory_block_entities"]), y_at(pts[0]["vanilla_avg_mspt"]))
        for p in pts[1:]:
            ctx.line_to(x_at(p["factory_block_entities"]), y_at(p["vanilla_avg_mspt"]))
        for p in reversed(pts):
            ctx.line_to(x_at(p["factory_block_entities"]), y_at(p["sealed_avg_mspt"]))
        ctx.close_path()
        sh = cairo.LinearGradient(0, y_at(last["vanilla_avg_mspt"]), 0, y_at(last["sealed_avg_mspt"]))
        sh.add_color_stop_rgba(0, 0.96, 0.34, 0.30, 0.22)
        sh.add_color_stop_rgba(1, 0.22, 0.88, 0.65, 0.08)
        ctx.set_source(sh)
        ctx.fill()

        # Curve 1: Vanilla Active (Coral Red)
        ctx.set_line_width(5.0)
        ctx.set_line_join(cairo.LINE_JOIN_ROUND)
        ctx.set_source_rgb(0.96, 0.35, 0.34)
        for i, p in enumerate(pts):
            px, py = x_at(p["factory_block_entities"]), y_at(p["vanilla_avg_mspt"])
            if i == 0:
                ctx.move_to(px, py)
            else:
                ctx.line_to(px, py)
        ctx.stroke()

        # Curve 2: Box It Up Sealed (Glacial Cyan-Green)
        ctx.set_line_width(5.0)
        ctx.set_source_rgb(0.24, 0.90, 0.68)
        for i, p in enumerate(pts):
            px, py = x_at(p["factory_block_entities"]), y_at(p["sealed_avg_mspt"])
            if i == 0:
                ctx.move_to(px, py)
            else:
                ctx.line_to(px, py)
        ctx.stroke()

        # Points + Value Annotations
        ctx.select_font_face("Liberation Sans", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_BOLD)
        ctx.set_font_size(17)
        for i, p in enumerate(pts):
            vx, vy = x_at(p["factory_block_entities"]), y_at(p["vanilla_avg_mspt"])
            sx, sy = x_at(p["factory_block_entities"]), y_at(p["sealed_avg_mspt"])

            # Dots
            ctx.set_source_rgb(0.98, 0.48, 0.46)
            ctx.arc(vx, vy, 7.5, 0, 2 * math.pi); ctx.fill()
            ctx.set_source_rgb(0.06, 0.08, 0.12)
            ctx.arc(vx, vy, 3.2, 0, 2 * math.pi); ctx.fill()

            ctx.set_source_rgb(0.32, 0.95, 0.74)
            ctx.arc(sx, sy, 7.5, 0, 2 * math.pi); ctx.fill()
            ctx.set_source_rgb(0.06, 0.08, 0.12)
            ctx.arc(sx, sy, 3.2, 0, 2 * math.pi); ctx.fill()

            # Labels placed cleanly above Vanilla (red) and below Sealed (green) with zero collisions
            vtxt = f"{p['vanilla_avg_mspt']:.2f} ms"
            stxt = f"{p['sealed_avg_mspt']:.2f} ms"
            ev = ctx.text_extents(vtxt)
            es = ctx.text_extents(stxt)
            ctx.set_source_rgb(1.0, 0.62, 0.60)
            vx_lbl = (vx + 10) if i == 0 else (vx - ev.width / 2)
            ctx.move_to(vx_lbl, vy - 16); ctx.show_text(vtxt)
            ctx.set_source_rgb(0.42, 0.98, 0.80)
            sx_lbl = (sx + 10) if i == 0 else (sx - es.width / 2)
            ctx.move_to(sx_lbl, sy + 24); ctx.show_text(stxt)

        # Top-Left Legend + Hero Metric Card inside chart area
        cx0, cy0, cw, ch = ml + 30, mt + 26, 610, 206
        ctx.set_source_rgba(0.06, 0.09, 0.14, 0.94)
        ctx.rectangle(cx0, cy0, cw, ch)
        ctx.fill()
        ctx.set_line_width(2.0)
        ctx.set_source_rgba(0.35, 0.88, 1.0, 0.50)
        ctx.rectangle(cx0, cy0, cw, ch)
        ctx.stroke()

        # Hero Stat inside card
        ctx.select_font_face("Liberation Sans", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_BOLD)
        ctx.set_font_size(44)
        ctx.set_source_rgb(0.32, 0.95, 0.74)
        ctx.move_to(cx0 + 26, cy0 + 58)
        ctx.show_text(f"-{reduction_pct:.1f}% MSPT")

        ctx.set_font_size(20)
        ctx.set_source_rgb(0.86, 0.92, 0.98)
        ctx.move_to(cx0 + 26, cy0 + 90)
        ctx.show_text(f"{speedup:.1f}x faster @ {last['factory_block_entities']:,} factory BEs ({last['sleeping_block_entities']:,} frozen)")

        # Legend rows
        ctx.set_line_width(5.0)
        ctx.set_source_rgb(0.96, 0.35, 0.34)
        ctx.move_to(cx0 + 26, cy0 + 132); ctx.line_to(cx0 + 72, cy0 + 132); ctx.stroke()
        ctx.select_font_face("Liberation Sans", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_NORMAL)
        ctx.set_font_size(19)
        ctx.set_source_rgb(0.95, 0.96, 0.98)
        ctx.move_to(cx0 + 86, cy0 + 138)
        ctx.show_text(f"Vanilla Unsealed ({last['vanilla_avg_mspt']:.2f} ms avg / {last['vanilla_p95_mspt']:.2f} ms P95)")

        ctx.set_line_width(5.0)
        ctx.set_source_rgb(0.24, 0.90, 0.68)
        ctx.move_to(cx0 + 26, cy0 + 170); ctx.line_to(cx0 + 72, cy0 + 170); ctx.stroke()
        ctx.set_source_rgb(0.95, 0.96, 0.98)
        ctx.move_to(cx0 + 86, cy0 + 176)
        ctx.show_text(f"Box It Up — Sealed ({last['sealed_avg_mspt']:.2f} ms avg / {last['sealed_p95_mspt']:.2f} ms P95)")

        # Footer source attribution
        measured_ticks = int(data.get("measured_ticks", 150))
        ctx.set_font_size(16)
        ctx.set_source_rgb(0.55, 0.65, 0.76)
        ctx.move_to(ml, H - 14)
        ctx.show_text(
            f"Measured with ServerTickEvent nanosecond profiler ({measured_ticks} ticks/point, {data.get('warmup_ticks', 60)} warmup)  ·  "
            f"CPU: {data.get('cpu', 'x86_64')}  ·  Java {data.get('java', '25')}"
        )

    render_cairo_pair(W, H, draw, svg_path, png_path)


def render_cairo_pair(w: int, h: int, draw_fn, svg_path: Path, png_path: Path):
    svg_path.parent.mkdir(parents=True, exist_ok=True)
    png_path.parent.mkdir(parents=True, exist_ok=True)

    with cairo.SVGSurface(str(svg_path), w, h) as surf:
        ctx = cairo.Context(surf)
        draw_fn(ctx)

    surf = cairo.ImageSurface(cairo.FORMAT_ARGB32, w, h)
    ctx = cairo.Context(surf)
    draw_fn(ctx)
    surf.write_to_png(str(png_path))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--chart", action="store_true", help="Render performance chart from benchmark_data.json")
    args = parser.parse_args()

    # 1. 16x16 Block & Item pixel textures
    draw_controller_side().save(TEX_BLOCK / "controller_side.png", SVG_DIR / "controller_side.svg")
    draw_controller_top().save(TEX_BLOCK / "controller_top.png", SVG_DIR / "controller_top.svg")
    draw_controller_bottom().save(TEX_BLOCK / "controller_bottom.png", SVG_DIR / "controller_bottom.svg")
    draw_controller_core().save(TEX_BLOCK / "controller_core.png", SVG_DIR / "controller_core.svg")
    draw_port_casing(True).save(TEX_BLOCK / "port_side.png", SVG_DIR / "port_side.svg")
    draw_port_casing(False).save(TEX_BLOCK / "port_top.png", SVG_DIR / "port_top.svg")
    draw_port_casing(False).save(TEX_BLOCK / "port_back.png", SVG_DIR / "port_back.svg")
    draw_port_front(True).save(TEX_BLOCK / "input_port_front.png", SVG_DIR / "input_port_front.svg")
    draw_port_front(False).save(TEX_BLOCK / "output_port_front.png", SVG_DIR / "output_port_front.svg")
    draw_seal_wrench().save(TEX_ITEM / "seal_wrench.png", SVG_DIR / "seal_wrench.svg")
    draw_blueprint(False).save(TEX_ITEM / "blueprint.png", SVG_DIR / "blueprint.svg")
    draw_blueprint(True).save(TEX_ITEM / "blueprint_imprinted.png", SVG_DIR / "blueprint_imprinted.svg")
    draw_packaged_factory_side(False).save(TEX_ITEM / "packaged_factory_side.png", SVG_DIR / "packaged_factory_side.svg")
    draw_packaged_factory_top(False).save(TEX_ITEM / "packaged_factory_top.png", SVG_DIR / "packaged_factory_top.svg")
    draw_packaged_factory_bottom().save(TEX_ITEM / "packaged_factory_bottom.png", SVG_DIR / "packaged_factory_bottom.svg")
    draw_packaged_factory_side(True).save(TEX_ITEM / "packaged_factory_filled_side.png", SVG_DIR / "packaged_factory_filled_side.svg")
    draw_packaged_factory_top(True).save(TEX_ITEM / "packaged_factory_filled_top.png", SVG_DIR / "packaged_factory_filled_top.svg")
    draw_assembler_front().save(TEX_BLOCK / "assembler_front.png", SVG_DIR / "assembler_front.svg")
    draw_assembler_side().save(TEX_BLOCK / "assembler_side.png", SVG_DIR / "assembler_side.svg")
    draw_assembler_top().save(TEX_BLOCK / "assembler_top.png", SVG_DIR / "assembler_top.svg")
    draw_assembler_bottom().save(TEX_BLOCK / "assembler_bottom.png", SVG_DIR / "assembler_bottom.svg")

    # 2. 64x64 Connected shell & forcefield textures
    draw_armored_ctm().save(TEX_BLOCK / "armored_ctm.png", SVG_DIR / "armored_ctm.svg")
    draw_frost_ctm().save(TEX_BLOCK / "frost_ctm.png", SVG_DIR / "frost_ctm.svg")
    draw_barrier_field().save(TEX_BLOCK / "barrier_field.png", SVG_DIR / "barrier_field.svg")

    # 3. Mod Icon (512x512) & Hero Banner (1920x600)
    render_icon(SVG_DIR / "biu_icon.svg", REL_ASSETS / "icon_512.png", RES_ICON)
    render_banner(SVG_DIR / "biu_banner.svg", REL_ASSETS / "banner_1920x600.png")

    if args.chart:
        if not BENCH_JSON.is_file():
            raise SystemExit(f"Missing {BENCH_JSON}; run scripts/run-benchmark.sh first")
        render_performance_chart(BENCH_JSON, SVG_DIR / "performance_comparison.svg",
                                 REL_ASSETS / "performance_comparison.png")
        print("Rendered performance comparison chart cleanly.")

    print("render-assets OK")


if __name__ == "__main__":
    main()
