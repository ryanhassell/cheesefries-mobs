"""Generate the live Fauna Minecraftia criteria and preserve r121 players' old ledgers."""

import argparse
import hashlib
import json
import re
import zipfile
from pathlib import Path

DATA = Path(__file__).resolve().parents[1] / "src/main/resources/data/realistic_worldgen"

# Hash the sorted names, not the JSON formatting. Vanilla removes a missing old
# criterion on load, before the server can migrate the player's progress.
HISTORY = {
    "field_guide": "cf9cc46a62f1d38b3142008723acdccd12f3f93e225770e00c26eafd5efdae63",
    "rare_sightings": "f81f95d1690b3c4962a878cee9595dc15146a4680729c3215a4134b15c16bdd2",
}
R121_MOBS_SHA256 = "0a4a350752d806fa6735fd21b88207067550e025aaf7e26653cc5825caa52a6d"


def advancement(body, keys):
    if not keys or len(keys) != len(set(keys)):
        raise ValueError("Empty or duplicate advancement criteria")
    criteria = ",\n".join(f'    "{key}": {{"trigger": "minecraft:impossible"}}' for key in keys)
    prefix = json.dumps(body, indent=2, ensure_ascii=False)[:-2] + ",\n" if body else "{\n"
    return prefix + '  "criteria": {\n' + criteria + "\n  }\n}\n"


def live_keys(register):
    ordinary, rare, seen = [], [], set()
    for row in register.read_text(encoding="utf-8").splitlines():
        if not row or row.startswith("#"):
            continue
        species, forms, shiny = row.split("\t")[:3]
        if not re.fullmatch("[a-z0-9_]+", species) or species in seen:
            raise ValueError(row)
        seen.add(species)
        for form in forms.split(","):
            if not re.fullmatch("[a-z0-9_]+", form) or form == "shiny":
                raise ValueError(row)
            ordinary.append(f"{species}.{form}")
        if shiny == "shiny":
            rare.append(species)
        elif shiny != "-":
            raise ValueError(row)
    if len(ordinary) + len(rare) > 2048 or any(len(k) > 96 for k in ordinary + [r+".shiny" for r in rare]):
        raise ValueError("Register exceeds WildlifePages limits")
    return {"field_guide": ordinary, "rare_sightings": rare}


def historical(folder, jar):
    if jar:
        if hashlib.sha256(jar.read_bytes()).hexdigest() != R121_MOBS_SHA256:
            raise ValueError("Expected the published r121 Mobs 0.62.105 jar")
        with zipfile.ZipFile(jar) as z:
            old = {k: json.loads(z.read(f"data/realistic_worldgen/advancement/wildlife/{k}.json")) for k in HISTORY}
    else:
        old = {k: json.loads((folder / (k+".json")).read_text(encoding="utf-8")) for k in HISTORY}
    for key, expected in HISTORY.items():
        names = "\n".join(sorted(old[key]["criteria"])).encode()
        if hashlib.sha256(names).hexdigest() != expected:
            raise ValueError(f"Unexpected {key} archive. Restore it from --legacy-mobs-jar before generating.")
    return old


def build(check, legacy_mobs_jar=None):
    folder = DATA / "advancement/wildlife"
    old = historical(folder, legacy_mobs_jar)
    active = live_keys(DATA / "wildlife_morphs.tsv")
    outputs = {}
    for name, keys in active.items():
        live = folder / (name+"_v2.json")
        # First run inherits the existing display and parent. Subsequent runs keep
        # active descriptions editable. Do not carry over obsolete requirements.
        source = json.loads(live.read_text(encoding="utf-8")) if live.exists() else old[name]
        body = {k: source[k] for k in ("parent", "display")}
        outputs[live] = advancement(body, keys)
        outputs[folder / (name+".json")] = advancement({}, list(old[name]["criteria"]))
    outputs[folder / "imported_v2.json"] = advancement({}, ["imported"])
    # one_in_a_thousand and its original 'first' criterion are intentionally unchanged.
    for file, result in outputs.items():
        if not file.exists() or file.read_text(encoding="utf-8") != result:
            if check:
                raise SystemExit(f"Stale criteria in {file}")
            file.write_text(result, encoding="utf-8", newline="\n")
        print(f"{file.stem} has {len(json.loads(result)['criteria'])} criteria")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    parser.add_argument("--legacy-mobs-jar", type=Path,
                        help="Restore the frozen criterion names from the verified r121 Mobs jar")
    args = parser.parse_args()
    build(args.check, args.legacy_mobs_jar)
