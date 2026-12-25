"""Names, inhabitants and area of the districts and of the eight towns with their own region on the map."""
import json

# towns that have a code of their own but belong to a district: official key -> (name, inhabitants, km2),
# from the layer vg250_gem of the same data set
TOWNS = {
    "083355002015": ("Büsingen am Hochrhein", 1439, 7.62),
    "130750039039": ("Greifswald", 56154, 50.81),
    "064350014014": ("Hanau", 98582, 76.28),
    "130710107107": ("Neubrandenburg", 59494, 86.12),
    "100450117117": ("St. Ingbert", 35209, 49.95),
    "130730088088": ("Stralsund", 55481, 54.59),
    "100410519519": ("Völklingen", 40565, 67.1),
    "130740087087": ("Wismar", 43103, 41.84),
}


def read_districts(path):
    """official key -> (name, inhabitants, km2)"""
    with open(path, encoding="utf-8") as f:
        rows = [x["properties"] for x in json.load(f)["features"]]
    result = dict(TOWNS)
    for r in rows:
        if r["gf"] != 4:  # only land, no water areas
            continue
        name = r["gen"]
        if "kreis" in r["bez"].lower() and r["bez"] in ("Landkreis", "Kreis"):
            if not any(word in name.lower() for word in ("kreis", "region")):
                name = f"{r['bez']} {name}"
        elif r["ars"] not in ("11000", "02000"):
            name = f"Stadt {name}"
        result[r["ars"]] = (name, r["ewz"], r["kfl"])
    return result


def region_name(ars, districts):
    return districts[ars][0]
