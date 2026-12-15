"""
Fetches the inputs of build_catalog.py into data/ (run only to refresh them; the build itself needs no network):
  * data/hotels_osm.json - hotels of Armenia from the OpenStreetMap Overpass API
    (data (c) OpenStreetMap contributors, ODbL); only name, address, stars, website and position are kept.
  * data/photos.json - free-licensed Wikimedia Commons photos (author, license, source) by category: Armenian hotel
    categories (a hotel's own photos), hotel rooms, bedrooms, living rooms, houses and the towns of the catalog.
Both use the official public APIs with a descriptive User-Agent, a pause between calls and Retry-After on HTTP 429.

Usage:
    python fetch_sources.py
"""
import json
import re
import subprocess
import sys
import time
import urllib.parse
import urllib.request

API = "https://commons.wikimedia.org/w/api.php"
UA = "ArmaStayCatalogBuilder/1.0 (local dev seed; contact via project repository)"
DATA = __import__("pathlib").Path(__file__).parent / "data"
OUT = DATA / "photos.json"
OVERPASS = "https://overpass-api.de/api/interpreter"
KEEP = ("name", "name:en", "int_name", "addr:street", "addr:housenumber", "addr:city", "stars", "website")


SEP = chr(13) + chr(10) + chr(13) + chr(10)


def call(params):
    params = dict(params, format="json")
    url = API + "?" + urllib.parse.urlencode(params)
    for attempt in range(10):
        out = subprocess.run(["curl", "-s", "-m", "60", "-A", UA, "-D", "-", url], capture_output=True)
        raw = out.stdout.decode("utf-8", "replace")
        head, _, body = raw.partition(SEP)
        while body.startswith("HTTP/"):  # skip interim headers
            head, _, body = body.partition(SEP)
        status = head.split(" ")[1] if head.startswith("HTTP") else "000"
        if status == "200" and body.strip().startswith("{"):
            time.sleep(1.0)
            return json.loads(body)
        wait = 15
        for line in head.splitlines():
            if line.lower().startswith("retry-after:"):
                wait = int(line.split(":", 1)[1].strip() or 15) + 1
        print("  status", status, "-> wait", wait, file=sys.stderr)
        time.sleep(wait)
    raise RuntimeError("Commons API kept refusing: " + url)


def members(category, kind):
    out, cont = [], {}
    while True:
        data = call(dict({"action": "query", "list": "categorymembers", "cmtitle": category,
                          "cmtype": kind, "cmlimit": 500}, **cont))
        out += [m["title"] for m in data.get("query", {}).get("categorymembers", [])]
        if "continue" not in data:
            return out
        cont = data["continue"]


def strip_html(text):
    return re.sub(r"<[^>]+>", "", text or "").strip()


def info(files):
    result = []
    for i in range(0, len(files), 50):
        batch = files[i:i + 50]
        data = call({"action": "query", "titles": "|".join(batch), "prop": "imageinfo",
                     "iiprop": "url|size|mime|extmetadata", "iiurlwidth": 1200})
        for page in data.get("query", {}).get("pages", {}).values():
            ii = (page.get("imageinfo") or [None])[0]
            if not ii or ii.get("mime") != "image/jpeg":
                continue
            meta = ii.get("extmetadata", {})
            license_name = strip_html(meta.get("LicenseShortName", {}).get("value"))
            if not re.search(r"CC BY|CC0|Public domain|CC-BY", license_name, re.I):
                continue
            year = re.search(r"(19|20)\d\d", meta.get("DateTimeOriginal", {}).get("value", "") or "")
            result.append({
                "file": page["title"][5:],
                "url": ii.get("thumburl") or ii["url"],
                "width": ii["width"], "height": ii["height"],
                "year": int(year.group(0)) if year else None,
                "author": strip_html(meta.get("Artist", {}).get("value"))[:120] or "Wikimedia Commons contributor",
                "license": license_name,
                "source": ii["descriptionurl"],
            })
    return result


def walk(root, depth):
    """Hotel name categories under root (depth levels), each with its own files."""
    found = {}
    queue = [(root, 0)]
    seen = set()
    while queue:
        cat, d = queue.pop(0)
        if cat in seen:
            continue
        seen.add(cat)
        files = [f for f in members(cat, "file")]
        if files:
            found[cat] = files
        if d < depth:
            queue += [(c, d + 1) for c in members(cat, "subcat")]
    return found


def fetch_hotels():
    query = ('[out:json][timeout:90];area["ISO3166-1"="AM"][admin_level=2]->.a;'
             '(node["tourism"="hotel"]["name"](area.a);way["tourism"="hotel"]["name"](area.a););out center tags;')
    out = subprocess.run(["curl", "-s", "-m", "120", "-A", UA, "--data-urlencode", "data=" + query, OVERPASS],
                         capture_output=True, check=True)
    elements = json.loads(out.stdout.decode("utf-8"))["elements"]
    trimmed = []
    for element in elements:
        item = {"type": element["type"], "id": element["id"],
                "tags": {k: v for k, v in element["tags"].items() if k in KEEP}}
        if "lat" in element:
            item["lat"], item["lon"] = element["lat"], element["lon"]
        else:
            item["center"] = element["center"]
        trimmed.append(item)
    DATA.mkdir(exist_ok=True)
    (DATA / "hotels_osm.json").write_text(json.dumps(trimmed, ensure_ascii=False, indent=0), encoding="utf-8")
    print("hotels from OpenStreetMap:", len(trimmed), file=sys.stderr)


fetch_hotels()
collected = {}
hotel_cats = walk("Category:Hotels in Armenia", 2)
print("hotel categories with files:", len(hotel_cats), file=sys.stderr)
for cat, files in hotel_cats.items():
    collected[cat] = info(files[:25])

for cat in ["Category:Hotel rooms", "Category:Hotel bedrooms", "Category:Hotel bathrooms", "Category:Hotel lobbies",
            "Category:Hotel rooms in Armenia", "Category:Bedrooms in Armenia", "Category:Hotel living rooms",
            "Category:Living rooms", "Category:Bedrooms", "Category:Private houses in Yerevan", "Category:Villas in Armenia",
            "Category:Houses in Armenia", "Category:Dilijan", "Category:Tsaghkadzor", "Category:Gyumri", "Category:Jermuk",
            "Category:Goris", "Category:Sevan (town)", "Category:Lake Sevan", "Category:Vanadzor", "Category:Kapan",
            "Category:Ijevan", "Category:Ashtarak", "Category:Gavar", "Category:Garni", "Category:Stepanavan",
            "Category:Sisian", "Category:Yeghegnadzor", "Category:Alaverdi", "Category:Aghveran", "Category:Areni"]:
    try:
        files = members(cat, "file")
    except Exception as exc:  # noqa: BLE001
        print("skip", cat, exc, file=sys.stderr)
        continue
    collected[cat] = info(files[:200])
    print(cat, len(files), "->", len(collected[cat]), file=sys.stderr)

with open(OUT, "w", encoding="utf-8") as fh:
    json.dump(collected, fh, ensure_ascii=False, indent=1)
print("saved", sum(len(v) for v in collected.values()), "photos in", len(collected), "categories", file=sys.stderr)
