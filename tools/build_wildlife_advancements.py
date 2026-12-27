"""Rebuild Fauna Minecraftia's advancement criteria from the shipped morph register."""

import argparse
import json
from pathlib import Path


DATA = Path(__file__).resolve().parents[1] / "src/main/resources/data/realistic_worldgen"


def update(name, keys, check):
    file = DATA / "advancement/wildlife" / (name + ".json")
    original = file.read_text(encoding="utf-8")
    body = json.loads(original)
    body.pop("criteria")
    if len(keys) != len(set(keys)):
        raise ValueError(f"Duplicate {name} criterion")
    criteria = ",\n".join(f'    "{key}": {{"trigger": "minecraft:impossible"}}' for key in keys)
    result = json.dumps(body, indent=2, ensure_ascii=False)[:-2] + ',\n  "criteria": {\n' + criteria + "\n  }\n}\n"
    if original != result:
        if check:
            raise SystemExit(f"Stale criteria in {file}")
        file.write_text(result, encoding="utf-8", newline="\n")
    print(f"{name}: {len(keys)} criteria")


def build(check):
    ordinary, rare = [], []
    for row in (DATA / "wildlife_morphs.tsv").read_text(encoding="utf-8").splitlines():
        if not row or row.startswith("#"):
            continue
        species, forms, shiny = row.split("\t")[:3]
        ordinary.extend(f"{species}.{form}" for form in forms.split(","))
        if shiny == "shiny":
            rare.append(species)
        elif shiny != "-":
            raise ValueError(row)
    update("field_guide", ordinary, check)
    update("rare_sightings", rare, check)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    build(parser.parse_args().check)
