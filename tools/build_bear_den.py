"""Rebuild the compact woodland dens and their weighted jigsaw pool with Python 3."""
from pathlib import Path
import gzip
import struct
import sys
import json

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources/data/realistic_worldgen"
# Each map begins at the exposed lip. Uppercase cells have one extra block of
# headroom. The final niche is a natural three-sided shelter for DenGoal.
# 38 of the 40 pool entries have one chamber. No jigsaw connectors are needed.
PLANS = {
    "bear_den": (14, (
        ".gg......",
        ".dd......",
        "..gd.....",
        "..dd.....",
        "...dGDb..",
        "...wDDd..",
        "....gdd..",
        "......d..",
        ".........",
    )),
    "bear_den_hook": (12, (
        "....dg..",
        "....gd..",
        "....dd..",
        "...dg...",
        "..dDD...",
        ".bgDGd..",
        "..dww...",
        "..g.....",
        "........",
    )),
    "bear_den_bank": (12, (
        ".gd.......",
        ".dd.......",
        "..dd......",
        "...gd.....",
        "....gDwb..",
        "....dDDg..",
        ".....d.d..",
        "..........",
    )),
    "bear_den_fork": (2, (
        "..gd.......",
        "..dd.......",
        "..gd.......",
        ".dDDg......",
        ".gDDdd.....",
        "..wd.dgGd..",
        "......dDDb.",
        "......wgD..",
        ".......d...",
        "...........",
    )),
}
MATERIAL = {"g":"gravel", "d":"dirt", "w":"brown_wool", "b":"bone_block"}
SIDES = ((1,0),(-1,0),(0,1),(0,-1))


def shape(plan, seed):
    width = len(plan[0])
    assert all(len(row) == width for row in plan)
    floor = {(x,z): c for z,row in enumerate(plan) for x,c in enumerate(row) if c != "."}
    blocks = {}
    for z in range(len(plan)):
        for x in range(width):
            c = floor.get((x,z))
            # Distance from the carved path controls the bank. Scattered low
            # shoulders blend into the terrain without filling every corner.
            radius = min((x-i)**2 + (z-j)**2 for i,j in floor)
            drift = (x*17 + z*7 + x*z*13 + seed*11) % 23
            if c:
                height = 1 if z == 0 else (5 if c.isupper() else 4)
            elif radius == 1:
                tall = any(floor.get((x+i,z+j),"").isupper() for i,j in SIDES)
                height = 4 if tall or drift < 9 else 3
            elif radius == 2:
                height = 2 + int(drift < 12)
            elif radius <= 5 and drift < 18:
                height = 1 + int(drift < 6)
            else:
                continue
            for y in range(height+1):
                v = (7*x + 11*z + 3*x*z + 5*y + seed*7) % 19
                if y == 0:
                    block = "stone"
                elif y == height:
                    block = "moss_block" if v < 6 or (z < 3 and v < 10) else "grass_block"
                elif y == height-1:
                    block = "dirt" if v < 15 else "andesite"
                else:
                    block = "andesite" if v < 7 else "stone"
                blocks[x,y,z] = block
            if c:
                blocks[x,1,z] = MATERIAL[c.lower()]
                blocks[x,2,z] = blocks[x,3,z] = "air"
                if c.isupper():
                    blocks[x,4,z] = "air"

    # Stone backs the recessed resting spots. Keep all entrance air explicit,
    # including the lip, so grass and brush do not obstruct the walkable path.
    for x,z in floor:
        neighbors = [(x+i,z+j) for i,j in SIDES]
        if z and sum(p in floor for p in neighbors) == 1:
            for i,j in neighbors:
                if (i,j) not in floor:
                    assert (i,2,j) in blocks
                    blocks[i,2,j] = "stone"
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
    root = (xyz("size", tuple(max(p[i] for p in blocks)+1 for i in range(3))) + sequence("entities", 0, [])
            + sequence("blocks", 10, records) + sequence("palette", 10, palette)
            + integer("DataVersion", 5141) + b"\0")
    return field(10, "", root)


def build(check):
    entries = []
    for seed, (name, (weight, plan)) in enumerate(PLANS.items()):
        blocks = shape(plan, seed)
        data = template(blocks)
        file = ROOT / "structure" / (name + ".nbt")
        if check:
            assert gzip.decompress(file.read_bytes()) == data, name
        else:
            file.parent.mkdir(parents=True, exist_ok=True)
            with file.open("wb") as stream, gzip.GzipFile(filename="", fileobj=stream, mode="wb", mtime=0) as f:
                f.write(data)
        entries.append({"weight":weight, "element":{
            "element_type":"minecraft:single_pool_element",
            "location":"realistic_worldgen:"+name,
            "processors":"minecraft:empty",
            "projection":"rigid",
        }})
        print(name, len(plan[0]), len(plan), sum(b=="moss_block" for b in blocks.values()), "moss")
    path = ROOT / "worldgen/template_pool/bear_den.json"
    pool = {"fallback":"minecraft:empty","elements":entries}
    if check:
        assert json.loads(path.read_text()) == pool
    else:
        path.write_text(json.dumps(pool,indent=2)+"\n",encoding="utf-8")


if __name__ == "__main__":
    build("--check" in sys.argv)
