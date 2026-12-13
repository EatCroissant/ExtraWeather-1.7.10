"""Adds the rim strips and dust film to the glass decal atlas and builds the frost masks.

Usage (from the repository root):
    python tools/glass_rim_tiles.py

The atlas (src/main/resources/assets/particlerain/textures/glass/weather.png)
is a 4x4 grid of 16 px tiles; tiles 7 and 13-15 are (re)painted, the rest kept:
   7  snow drift strip: snow banked against the frame at x = 0, thinning towards x = 15
  13  frost rim strip: the window edge is at x = 0, crystals grow towards x = 15
  14  sand rim strip: the same layout, a packed band of grains against the frame, thinning out
  15  sand dust film: a faint, even layer of grains for the whole pane
Colours come from the WeatherGlass swatches (weatherglass/textures/block):
frostrim (236, 246, 255) and dust (219, 207, 163).
"""
import math
import random
from pathlib import Path

from PIL import Image

TILE = 16
COLUMNS = 4
ATLAS = Path("src/main/resources/assets/particlerain/textures/glass/weather.png")
FROST_ATLAS = ATLAS.with_name("frost.png")
FROST = (236, 246, 255)
FROST_SHADE = (176, 214, 240)
FROST_EDGE_OPACITY = (0.78, 0.46, 0.24)
SAND = (219, 207, 163)
SAND_SHADE = (176, 150, 102)
# Width in tile pixels of the packed sand against the frame.
SAND_BAND = 3
FROST_RIM, SAND_RIM, SAND_FILM = 13, 14, 15
SNOW_DRIFT = 7
SNOW = (244, 248, 255)
SNOW_SHADE = (205, 220, 238)


def clamp(value):
    return max(0.0, min(1.0, value))


def frost_tiles():
    # Match the grain at the ends of each tile, including when a face turns a corner.
    rng = random.Random(1310)
    grain = {(a, b): rng.random() for b in range(TILE // 2) for a in range(b + 1)}
    atlas = Image.new("RGBA", (TILE * COLUMNS, TILE * COLUMNS))
    for mask in range(1, COLUMNS * COLUMNS):
        tile = Image.new("RGBA", (TILE, TILE))
        for y in range(TILE):
            for x in range(TILE):
                distances = (x, TILE - 1 - x, TILE - 1 - y, y)
                distance = min(d for i, d in enumerate(distances) if mask & (1 << i))
                if distance > 2:
                    continue
                a, b = sorted((min(x, TILE - 1 - x), min(y, TILE - 1 - y)))
                noise = grain[a, b]
                opacity = FROST_EDGE_OPACITY[distance] * (0.70 + 0.30 * noise)
                if distance == 0 or noise > 0.30 + 0.38 * (distance - 1):
                    color = FROST if noise > 0.55 else FROST_SHADE
                    tile.putpixel((x, y), (*color, round(255 * opacity)))
        paste(atlas, mask, tile)
    return atlas


def frost_rim(rng):
    tile = Image.new("RGBA", (TILE, TILE))
    # A rough base band plus a few needles that reach far into the pane.
    depth = [3.0 + 2.2 * (0.5 + 0.5 * math.sin(y * 1.7 + 0.6)) + rng.uniform(-0.6, 0.6) for y in range(TILE)]
    for needle in rng.sample(range(TILE), 5):
        depth[needle] += rng.uniform(5.0, 10.0)
    for y in range(TILE):
        for x in range(TILE):
            reach = x / depth[y]
            if reach >= 1.0:
                continue
            body = clamp(1.0 - reach) ** 0.7
            sparkle = rng.random() < 0.18 * body
            color = FROST if sparkle or (x + y) % 3 else FROST_SHADE
            alpha = clamp(0.25 + 0.75 * body) * (0.75 + 0.25 * rng.random())
            tile.putpixel((x, y), (*color, int(255 * alpha)))
    return tile


def sand_rim(rng):
    tile = Image.new("RGBA", (TILE, TILE))
    depth = [4.0 + 2.5 * (0.5 + 0.5 * math.sin(y * 0.9 + 1.3)) + rng.uniform(-1.0, 1.0) for y in range(TILE)]
    for y in range(TILE):
        for x in range(TILE):
            reach = x / depth[y]
            if reach >= 1.4:
                continue
            density = clamp(1.0 - reach) ** 1.3 + (0.12 if rng.random() < 0.3 else 0.0)
            if density <= 0.04 or rng.random() > 0.35 + 0.65 * density:
                continue
            color = SAND if rng.random() < 0.7 else SAND_SHADE
            shift = rng.randint(-14, 10)
            tile.putpixel((x, y), (*(max(0, min(255, c + shift)) for c in color),
                                   int(255 * clamp(0.35 + 0.65 * density))))
    return tile


def packed_band(tile, rng):
    """Packs the grains against the frame into a dense band, so the rim still reads when it is drawn thin."""
    for y in range(TILE):
        band = SAND_BAND + rng.randint(0, 1)
        for x in range(band):
            color = SAND if rng.random() < 0.6 else SAND_SHADE
            shift = rng.randint(-10, 6)
            tile.putpixel((x, y), (*(max(0, min(255, c + shift)) for c in color),
                                   int(255 * (1.0 - 0.25 * x / band))))
    return tile


def sand_film(rng):
    tile = Image.new("RGBA", (TILE, TILE))
    for y in range(TILE):
        for x in range(TILE):
            if rng.random() < 0.42:
                color = SAND if rng.random() < 0.75 else SAND_SHADE
                tile.putpixel((x, y), (*color, rng.randint(40, 120)))
    return tile


def snow_drift(rng):
    tile = Image.new("RGBA", (TILE, TILE))
    # A smooth, wavy bank: thick against the frame, a rounded edge towards the middle.
    depth = [7.0 + 2.5 * math.sin(2 * math.pi * y / TILE + 0.4) + 1.2 * math.sin(2 * math.pi * y / TILE * 3 + 2.0)
             for y in range(TILE)]
    for y in range(TILE):
        for x in range(TILE):
            reach = x / depth[y]
            if reach >= 1.25:
                continue
            body = clamp(1.25 - reach) / 1.25
            color = SNOW_SHADE if 0.85 < reach < 1.1 or rng.random() < 0.12 else SNOW
            tile.putpixel((x, y), (*color, int(255 * clamp(0.2 + 0.8 * body ** 0.6))))
    return tile


def paste(atlas, index, tile):
    x, y = index % COLUMNS * TILE, index // COLUMNS * TILE
    atlas.paste(Image.new("RGBA", (TILE, TILE)), (x, y))
    atlas.paste(tile, (x, y))


def cold_atlas(weather):
    frost = frost_tiles()
    atlas = Image.new("RGBA", (frost.width, frost.height * 2))
    atlas.paste(frost, (0, 0))
    for sprite in (FROST_RIM, SNOW_DRIFT):
        x, y = sprite % COLUMNS * TILE, sprite // COLUMNS * TILE
        atlas.paste(weather.crop((x, y, x + TILE, y + TILE)), (x, y + frost.height))
    return atlas


def main():
    atlas = Image.open(ATLAS).convert("RGBA")
    rng = random.Random(1310)
    paste(atlas, FROST_RIM, frost_rim(rng))
    # The band has its own random stream so the tiles painted after it keep their grains.
    paste(atlas, SAND_RIM, packed_band(sand_rim(rng), random.Random(1414)))
    paste(atlas, SAND_FILM, sand_film(rng))
    paste(atlas, SNOW_DRIFT, snow_drift(rng))
    atlas.save(ATLAS, optimize=True)
    cold_atlas(atlas).save(FROST_ATLAS, optimize=True)


if __name__ == "__main__":
    main()
