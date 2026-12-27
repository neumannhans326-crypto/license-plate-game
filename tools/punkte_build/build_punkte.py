#!/usr/bin/env python3
"""Fills the column "Punkte" of license-plate-app/app/src/main/assets/kennzeichen.csv (points per plate code).

Points = rarity (number of registered vehicles carrying the code) plus fixed
values for codes with a special meaning. BÜS is the maximum with 100 points.

Inputs (not part of this repository, download them yourself):
  1. KBA, "Bestand nach Zulassungsbezirken (FZ 1)", 1 January 2026, xlsx
     https://www.kba.de/DE/Statistik/Produktkatalog/produkte/Fahrzeuge/fz1_b_uebersicht.html
  2. Hochschule Heilbronn, "Heimatkennzeichen" study, August 2026, converted with
     `pdftotext -layout` (vehicles per re-introduced code on 1 January 2026, KBA data)

Usage: python3 build_punkte.py fz1_2026.xlsx study.txt [--list]
"""
import collections
import csv
import json
import os
import re
import sys
import xml.etree.ElementTree as ET
import zipfile

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..",
                      "license-plate-app", "app", "src", "main", "assets")

WIKI_ROWS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..",
                         "kennzeichen_build", "wiki_rows.json")

# vehicles below limit -> points; anything above the last limit gives 1 point
TIERS = [(1_000, 25), (2_500, 15), (5_000, 10), (7_500, 9), (10_000, 8), (20_000, 7),
         (40_000, 6), (75_000, 5), (130_000, 4), (200_000, 3), (400_000, 2)]

# codes with a special meaning get fixed points
SPECIAL = {
    "BÜS": 100,                                             # German exclave in Switzerland
    "X": 50,                                                # NATO headquarters
    "BD": 30,                                               # federal government, Bundestag
    "BYL": 30, "HEL": 30, "LSN": 30, "NL": 30,              # state government + parliament
    "BW": 25,                                               # federal waterways
    "Y": 20, "THW": 20, "BP": 20,                           # army, THW, federal police
    "NRW": 15, "BWL": 15, "BBL": 15, "LSA": 15, "MVL": 15,  # state government incl. police
    "RPL": 15, "SAL": 15, "SH": 15, "THL": 15,
}

# No vehicle count published for these recently added codes: points set by hand.
MANUAL = {"MU": 5, "MUC": 5, "WBG": 5}

# Estimated vehicles: district total times the town's share of its inhabitants.
ESTIMATE = {"IGB": 36_000, "VK": 31_000}

# Codes whose district cannot be found by name (or where city and district share a
# name but not the code): official district keys of FZ 1.
DISTRICTS = {
    "AA": ["08136"], "ABG": ["16077"], "AIC": ["09771"], "AP": ["16071"], "BIT": ["07232"],
    "BL": ["08417"], "BM": ["05362"], "BRA": ["03461"], "BRB": ["12051"],
    "CO": ["09463", "09473"], "DA": ["06411", "06432"], "DLG": ["09773"], "DON": ["09779"],
    "F": ["06412"], "FB": ["06440"], "FF": ["12053"], "FR": ["08311", "08315"],
    "GL": ["05378"], "HB": ["04011", "04012"], "HOM": ["10045"], "HRO": ["13003"],
    "KS": ["06611", "06633"], "LD": ["07313"], "LDK": ["06532"], "LRO": ["13072"],
    "LU": ["07314"], "M": ["09162", "09184"], "MH": ["05117"], "MSE": ["13071"],
    "MZ": ["07315", "07339"], "MÜ": ["09183"], "N": ["09564"], "NE": ["05162"],
    "NEA": ["09575"], "NEW": ["09374"], "NK": ["10043"], "NM": ["09373"], "NW": ["07316"],
    "OF": ["06413", "06438"], "PIR": ["14628"], "SB": ["10041"], "SHK": ["16074"], "TR": ["07211"],
    "UL": ["08421", "08425"], "WEN": ["09363"], "WND": ["10046"], "WUN": ["09479"],
    "WW": ["07143"],
}


# Town codes and codes of Börde: current code of the surrounding district.
OWNER = {"IGB": "HOM", "VK": "SB", "BÖ": "BK", "HDL": "BK", "OC": "BK", "OK": "BK",
         "WMS": "BK", "WZL": "BK", "HU": "MKK", "N": "LAU", "ZW": "PS",
         "HGW": "VG", "HST": "VR", "HWI": "NWM", "NB": "MSE"}

# Codes that are both a re-introduced code (counted in the study) and the current
# code of another district: add that district.
ALSO_CURRENT = {"BK": ["15083"], "HU": ["06415"], "N": ["09564"], "ZW": ["07320"]}


def norm(name):
    name = name.upper()
    for a, b in (("Ä", "AE"), ("Ö", "OE"), ("Ü", "UE"), ("ß", "SS")):
        name = name.replace(a, b)
    name = re.sub(r"\(.*?\)", "", name)
    name = re.sub(r"\b(LANDKREIS|KREIS|STADT|REGION|STAEDTEREGION|FREIE UND HANSESTADT|"
                  r"FREIE HANSESTADT|HANSESTADT)\b", "", name)
    return re.sub(r"[^A-Z]", "", name)


def read_districts(path):
    """district key -> (name, motor vehicles + trailers) from sheet FZ1.1"""
    ns = "{http://schemas.openxmlformats.org/spreadsheetml/2006/main}"
    with zipfile.ZipFile(path) as z:
        strings = ["".join(t.text or "" for t in s.iter(ns + "t"))
                   for s in ET.fromstring(z.read("xl/sharedStrings.xml"))]
        sheet = ET.fromstring(z.read("xl/worksheets/sheet4.xml"))
    result = {}
    for row in sheet.iter(ns + "row"):
        cells = {}
        for c in row.iter(ns + "c"):
            v = c.find(ns + "v")
            if v is not None:
                col = re.sub(r"\d", "", c.get("r"))
                cells[col] = strings[int(v.text)] if c.get("t") == "s" else v.text
        m = re.match(r"(\d{5}) (.+)", cells.get("D", ""))
        if m:
            result[m[1]] = (m[2], int(float(cells["AL"])) + int(float(cells["AN"])))
    return result


def read_old_codes(path):
    """re-introduced code -> vehicles, from annex 1 of the study"""
    text = open(path, encoding="utf-8").read()
    start = text.index("Anlage 1 Anzahl der Altkennzeichen (Stand")
    annex1 = text[start:text.index("Anlage 2 Die beliebtesten", start)]
    old = {}
    for line in annex1.split("\n"):
        m = re.match(r"\s*([A-ZÄÖÜ]{1,3})\s?\**\s+\S.*?\s(\d[\d.]*)\s+(\d[\d.]*)\s+0,\d+", line)
        if m:
            old[m[1]] = int(m[2].replace(".", ""))
    total = int(re.search(r"Summe\s+(\d+)", annex1)[1])
    assert sum(old.values()) == total, "annex 1 was not read completely"
    for code in ("OVP", "UER"):  # listed in annex 4
        old[code] = int(re.search(rf"^{code}\s+([\d.]+)", text, re.M)[1].replace(".", ""))
    return old


def read_towns():
    with open(os.path.join(ASSETS, "kennzeichen.csv"), encoding="utf-8-sig") as f:
        return {r["Kürzel"]: r["Stadt"] for r in csv.DictReader(f, delimiter=";")}


def write_points(points):
    """sets the column "Punkte", all other columns stay as they are"""
    path = os.path.join(ASSETS, "kennzeichen.csv")
    with open(path, encoding="utf-8-sig") as f:
        header, *rows = [line.split(";") for line in f.read().splitlines()]
    code, column = header.index("Kürzel"), header.index("Punkte")
    for row in rows:
        row[column] = str(points[row[code]])
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.writelines(";".join(row) + "\n" for row in [header, *rows])


def count_vehicles(districts, old, town):
    """code -> vehicles; also returns the districts that no current code belongs to"""
    by_name = collections.defaultdict(list)
    for key, (name, _) in districts.items():
        by_name[norm(name)].append(key)

    def keys_for(code):
        if code in DISTRICTS:
            return DISTRICTS[code]
        name = town[code]
        parts = [name] if norm(name) in by_name else re.split(r"[,/]", name)
        return sorted({k for p in parts for k in by_name.get(norm(p), [])})

    # districts of the current codes, and the current code of each district
    current = {c: keys_for(c) for c in town
               if c not in old and c not in SPECIAL and c not in MANUAL and c not in ESTIMATE}
    missing = [c for c, k in current.items() if not k]
    assert not missing, f"no district for {missing}"
    main_code = collections.defaultdict(list)
    for code, keys in current.items():
        for k in keys:
            main_code[k].append(code)
    shared = {k: v for k, v in main_code.items() if len(v) > 1}
    assert not shared, f"district claimed twice: {shared}"
    unused = set(districts) - set(main_code)

    vehicles = {c: sum(districts[k][1] for k in keys) for c, keys in current.items()}
    # vehicles with a re-introduced code are part of their district's total
    with open(WIKI_ROWS, encoding="utf-8") as f:
        wiki = {r[0]: r[1] for r in json.load(f)}
    named = {norm(districts[k][0]): c for c, keys in current.items() for k in keys}
    for code, keys in current.items():
        text = re.sub(r"\(→.*", "", wiki[code].split(" ohne ")[0])
        for part in re.split(r",| und (?:Landkreis|Stadt|Kreis)\b", text):
            named.setdefault(norm(part), code)
    also = {c: sum(districts[k][1] for k in keys) for c, keys in ALSO_CURRENT.items()}
    without_owner = []
    for code, n in {**old, **ESTIMATE}.items():
        text = OWNER.get(code) or wiki.get(code, town[code]).split(" ohne ")[0]
        owners = {named[norm(p)] for p in re.split(r",| und |/", text) if norm(p) in named}
        if code in OWNER:
            owners = {OWNER[code]}
        if not owners:
            without_owner.append((code, text))
        for c in owners:
            if c in also:
                also[c] -= n // len(owners)
            else:
                vehicles[c] -= n // len(owners)
    print("re-introduced codes not subtracted:", without_owner)
    vehicles.update(old)
    vehicles.update(ESTIMATE)
    for code, n in also.items():
        vehicles[code] += n
    return vehicles, unused


def main():
    districts = read_districts(sys.argv[1])
    town = read_towns()
    vehicles, unused = count_vehicles(districts, read_old_codes(sys.argv[2]), town)

    points = {}
    for code in town:
        if code in SPECIAL:
            points[code] = SPECIAL[code]
        elif code in MANUAL:
            points[code] = MANUAL[code]
        else:
            assert vehicles[code] > 0, (code, vehicles[code])
            points[code] = next((p for limit, p in TIERS if vehicles[code] < limit), 1)

    write_points(points)

    print(len(points), "codes,", dict(sorted(collections.Counter(points.values()).items())))
    print("districts without current code:", [(k, districts[k][0]) for k in sorted(unused)])
    if "--list" in sys.argv:
        for c in town:
            print(c, town[c], vehicles.get(c, "-"), points[c], sep=" | ")


if __name__ == "__main__":
    main()
