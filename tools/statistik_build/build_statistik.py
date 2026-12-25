#!/usr/bin/env python3
"""Builds license-plate-app/app/src/main/assets/statistik.csv (facts per plate code for the album).

Inhabitants and area belong to all districts in which the code is issued, added up. Special codes have none.

Inputs (not part of this repository, download them yourself):
  1. kfz250.geojson  regions of the codes, see tools/karte_build/geo.py
  2. kreise.geojson  districts with inhabitants and area, see tools/karte_build/export.py
  3. study.txt       vehicles per re-introduced code, see tools/punkte_build/build_punkte.py
  4. fz1_2026.xlsx   vehicles per district, see tools/punkte_build/build_punkte.py. Without it the vehicles of
                     the current codes stay empty.

Usage: python3 build_statistik.py kfz250.geojson kreise.geojson study.txt [fz1_2026.xlsx]
"""
import collections
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.join(HERE, "..", "punkte_build")]
import build_punkte
from kreise import read_districts

# codes that KFZ250 does not have yet: another code of the same region, or its official key
SAME_REGION = {"BEL": "PM", "DS": "VS", "DT": "LIP", "LE": "LIP", "LK": "MI", "JB": "TF", "LUK": "TF",
               "ZS": "TF", "SÄK": "WT"}
BY_KEY = {"BR": "08215", "MU": "09184", "MUC": "09162", "MÜL": "08315", "NEU": "08315", "SNH": "08226"}


def main():
    with open(sys.argv[1], encoding="utf-8") as f:
        regions = [x["properties"] for x in json.load(f)["features"]]
    districts = read_districts(sys.argv[2])
    keys = collections.defaultdict(list)
    for r in regions:
        for code in dict.fromkeys(re.findall("[A-ZÄÖÜ]+", r["kfz"] or "")):
            keys[code].append(r["ars"])
    for code, other in SAME_REGION.items():
        keys.setdefault(code, keys[other])
    for code, key in BY_KEY.items():
        keys.setdefault(code, [key])

    town = build_punkte.read_towns()
    old = build_punkte.read_old_codes(sys.argv[3])
    vehicles = dict(old)
    if len(sys.argv) > 4:
        vehicles = build_punkte.count_vehicles(build_punkte.read_districts(sys.argv[4]), old, town)[0]

    lines = ["Kürzel;Gebiet;Einwohner;Fläche;Fahrzeuge;Geschätzt"]
    for code in town:
        if code not in keys:
            assert code in build_punkte.SPECIAL, code
            continue
        found = [districts[k] for k in keys[code]]
        names = [x[0] for x in found]
        area = " und ".join(names) if len(names) < 3 else f"{len(names)} Kreise zusammen"
        count = vehicles.get(code, "")
        # exact are only the re-introduced codes that no district uses as its current code
        estimated = count != "" and (code not in old or code in build_punkte.ALSO_CURRENT)
        if estimated:
            count = int(float(f"{count:.2g}"))
        lines.append(f"{code};{area};{sum(x[1] for x in found)};{round(sum(x[2] for x in found))};{count};{int(estimated)}")
    with open(os.path.join(build_punkte.ASSETS, "statistik.csv"), "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")
    print(len(lines) - 1, "codes,", sum(1 for x in lines[1:] if x.split(";")[4]), "with vehicles")


if __name__ == "__main__":
    main()
