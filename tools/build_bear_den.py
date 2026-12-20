"""Build the vanilla block template for the Mobs bear den. Python 3, no packages."""
from pathlib import Path
import gzip
import struct
import sys

OUTPUT = Path(__file__).resolve().parents[1] / "src/main/resources/data/realistic_worldgen/structure/bear_den.nbt"

# Height above the buried stone base. Omitted columns leave the terrain intact.
BANK = (
    "...11......",
    "..2111.....",
    ".134431....",
    ".23444321..",
    "1234444321.",
    ".2344554321",
    ".1345555431",
    "12345555432",
    ".2344555442",
    ".1234455442",
    "..123444432",
    "...12334431",
    ".....11221.",
)
# Floor plan, north to south. The back pocket has three stone sides.
FLOOR = (
    "...gg......",
    "...gd......",
    "...dd......",
    "...dg......",
    "...dd......",
    "...gdd.....",
    "....ddd....",
    "....dggd...",
    "....wdddb..",
    ".....wdd...",
    ".......d...",
    "...........",
    "...........",
)
BED = (7, 2, 10)
MATERIAL = {"g": "gravel", "d": "dirt", "w": "brown_wool", "b": "bone_block"}


def shape():
    blocks = {}
    for z, (ridge, floor) in enumerate(zip(BANK, FLOOR, strict=True)):
        assert len(ridge) == len(floor) == 11
        for x, h in enumerate(ridge):
            if h == ".":
                assert floor[x] == "."
                continue
            height = int(h)
            for y in range(height + 1):
                # Irregular stone on the exposed faces, patches of moss on the crown.
                v = (7*x + 13*z + 11*x*z + 5*y) % 19
                if y == 0:
                    block = "stone"
                elif y == height:
                    block = "moss_block" if v < 6 else "grass_block"
                elif y == height-1 or v < 5:
                    block = "dirt"
                else:
                    block = "andesite" if v < 10 else "stone"
                blocks[x, y, z] = block
            if floor[x] != ".":
                assert height >= 4 or z < 2
                blocks[x, 1, z] = MATERIAL[floor[x]]
                blocks[x, 2, z] = blocks[x, 3, z] = "air"

    # A recessed ceiling and a few irregular rocks frame the mouth.
    for x, z in ((4, 6), (5, 6), (5, 7), (6, 7), (6, 8)):
        assert blocks[x, 3, z] == "air" and (x, 5, z) in blocks
        blocks[x, 4, z] = "air"
    for x, y, z in ((2, 2, 2), (2, 3, 2), (5, 2, 2), (3, 4, 2), (4, 4, 2)):
        blocks[x, y, z] = "mossy_cobblestone" if x == 2 else "andesite"
    for x, z in ((6, 10), (8, 10), (7, 11)):
        blocks[x, 2, z] = "stone"
    assert blocks[BED] == "air" and blocks[7, 1, 10] == "dirt"
    assert list(blocks.values()).count("bone_block") == 1
    assert list(blocks.values()).count("brown_wool") == 2
    return blocks


# Java NBT uses big-endian lengths. Every string here is ASCII.
def word(s):
    return struct.pack(">H", len(s)) + s.encode("ascii")


def field(kind, name, body):
    return bytes([kind]) + word(name) + body


def integer(name, n):
    return field(3, name, struct.pack(">i", n))


def sequence(name, kind, entries):
    return field(9, name, struct.pack(">Bi", kind, len(entries)) + b"".join(entries))


def xyz(name, pos):
    return sequence(name, 3, [struct.pack(">i", n) for n in pos])


def template(blocks):
    names = sorted(set(blocks.values()))
    palette = []
    for name in names:
        state = field(8, "id", word("minecraft:" + name))
        if name == "grass_block":
            state += field(10, "properties", field(8, "snowy", word("false")) + b"\0")
        if name == "bone_block":
            state += field(10, "properties", field(8, "axis", word("x")) + b"\0")
        palette.append(state + b"\0")
    positions = sorted(blocks, key=lambda p: (p[1], p[2], p[0]))
    records = [xyz("pos", p) + integer("state", names.index(blocks[p])) + b"\0" for p in positions]
    root = (xyz("size", (11, 6, 13)) + sequence("entities", 0, [])
            + sequence("blocks", 10, records) + sequence("palette", 10, palette)
            + integer("DataVersion", 5141) + b"\0")
    return field(10, "", root)


if __name__ == "__main__":
    data = template(shape())
    if "--check" in sys.argv:
        assert gzip.decompress(OUTPUT.read_bytes()) == data, "bear_den.nbt needs regeneration"
    else:
        OUTPUT.parent.mkdir(parents=True, exist_ok=True)
        with OUTPUT.open("wb") as out, gzip.GzipFile(filename="", fileobj=out, mode="wb", mtime=0) as f:
            f.write(data)
