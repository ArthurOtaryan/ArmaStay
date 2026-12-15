"""
Builds src/main/resources/seed/catalog.json, the dev demo catalog read by DevSeedPlan.

100 places, 115 listings:
  * 50 real hotels of Armenia from OpenStreetMap (names, streets, coordinates; data (c) OpenStreetMap
    contributors, ODbL). 15 of them list two room types (Standard, Deluxe), the rest one. Prices are invented
    test values and hotels get NO invented reviews: the listing text says the data is a demo and the hotel does not
    work with ArmaStay.
  * 50 houses in real towns: 48 invented houses plus the two houses of the demo host (fixed names used by tests and
    README.md). Houses keep invented reviews, as before.

Every listing gets 3-5 free-licensed Wikimedia Commons photos with author and license (docs/seed-photo-credits.md):
the hotel's own photos when Commons has them, otherwise a photo of the town; room, bathroom and living-room photos are
illustrations, not the rooms of that hotel or house.

Inputs (committed, so the build needs no network): data/hotels_osm.json and data/photos.json, made by
fetch_sources.py. Usage:
    python build_catalog.py
"""
import json
import math
import random
import re
from pathlib import Path

HERE = Path(__file__).parent
DATA = HERE / "data"
RESOURCES = HERE.parent.parent / "src" / "main" / "resources" / "seed"
OUT = RESOURCES / "catalog.json"
CREDITS = HERE.parent.parent.parent / "docs" / "seed-photo-credits.md"
RNG = random.Random(20261127)  # fixed seed: the same catalog on every build

# city: (lat, lon, radius km, Russian locative, Commons town categories)
CITIES = {
    "Yerevan": (40.1792, 44.4991, 9, "Ереване", []),
    "Gyumri": (40.7942, 43.8453, 5, "Гюмри", ["Category:Gyumri"]),
    "Dilijan": (40.7408, 44.8631, 6, "Дилижане", ["Category:Dilijan"]),
    "Sevan": (40.5550, 44.9531, 8, "Севане", ["Category:Sevan (town)", "Category:Lake Sevan"]),
    "Tsaghkadzor": (40.5333, 44.7167, 4, "Цахкадзоре", ["Category:Tsaghkadzor"]),
    "Jermuk": (39.8417, 45.6722, 4, "Джермуке", ["Category:Jermuk"]),
    "Goris": (39.5078, 46.3386, 5, "Горисе", ["Category:Goris"]),
    "Vanadzor": (40.8128, 44.4883, 5, "Ванадзоре", ["Category:Vanadzor"]),
    "Kapan": (39.2075, 46.4058, 5, "Капане", ["Category:Kapan"]),
    "Ashtarak": (40.2991, 44.3620, 4, "Аштараке", ["Category:Ashtarak"]),
    "Ijevan": (40.8756, 45.1492, 5, "Иджеване", ["Category:Ijevan"]),
    "Gavar": (40.3580, 45.1260, 4, "Гаваре", ["Category:Gavar"]),
    "Garni": (40.1194, 44.7300, 3, "Гарни", ["Category:Garni"]),
    "Stepanavan": (41.0083, 44.3867, 4, "Степанаване", ["Category:Stepanavan"]),
    "Sisian": (39.5208, 46.0322, 4, "Сисиане", ["Category:Sisian"]),
    "Alaverdi": (41.0975, 44.6722, 4, "Алаверди", ["Category:Alaverdi"]),
}
YEREVAN_VIEWS = ["Category:Private houses in Yerevan", "Category:Hotels in Yerevan"]

# How many real hotels per town, and the base price of a standard room there (test units).
HOTEL_PLAN = {
    "Yerevan": (16, 72), "Dilijan": (6, 58), "Gyumri": (5, 48), "Tsaghkadzor": (5, 62), "Goris": (4, 42),
    "Sevan": (3, 55), "Jermuk": (3, 60), "Vanadzor": (2, 38), "Kapan": (1, 36), "Alaverdi": (1, 34),
    "Ijevan": (1, 40), "Sisian": (1, 38), "Stepanavan": (1, 36), "Garni": (1, 50),
}
TWO_ROOM_HOTELS = 15
ROOM_TYPES = {"Standard": (1.0, 2, 1, 1), "Deluxe": (1.6, 2, 2, 1)}
ROOM_TYPE_RU = {"Standard": "Стандарт", "Deluxe": "Делюкс"}

# Invented houses (names checked against obvious real brands; any match is coincidental): city -> (base price, names)
HOUSES = {
    "Yerevan": (38, ["Kond Courtyard Apartment", "Cascade Steps Flat", "Old Kentron Loft", "Saryan Balcony Flat",
                     "Opera Quarter Apartment", "Arabkir Garden House"]),
    "Gyumri": (28, ["Kumayri Tuff House", "Rustaveli Courtyard Home", "Old Gyumri Family House", "Shirak Meadow Cottage",
                     "Black Fortress View House"]),
    "Dilijan": (40, ["Pine Forest Cabin", "Parz Lake Cottage", "Sharambeyan Wooden House", "Getapnya River House",
                     "Tavush Hillside Chalet", "Dilijan Fern House"]),
    "Sevan": (42, ["Sevan Shore Cottage", "Peninsula Fisherman's House", "Blue Lake Family House",
                   "Sevanavank View Cottage", "Gegham Breeze House"]),
    "Tsaghkadzor": (45, ["Ski Slope Chalet", "Kecharis Garden House", "Teghenis Log Cabin", "Alpine Meadow House"]),
    "Jermuk": (36, ["Mineral Water Cottage", "Arpa Gorge House", "Jermuk Pine House"]),
    "Goris": (26, ["Goris Stone Pillar House", "Syunik Orchard House", "Khndzoresk Cliff Cottage", "Old Goris Courtyard Home"]),
    "Vanadzor": (24, ["Pambak Valley House", "Lori Garden Cottage"]),
    "Kapan": (24, ["Khustup Foothill House", "Voghji River Cottage"]),
    "Ashtarak": (30, ["Kasakh Gorge House", "Ashtarak Apricot House"]),
    "Ijevan": (30, ["Ijevan Vineyard House", "Makaravank Forest Cottage", "Aghstev River House"]),
    "Gavar": (30, ["Gavar Lake Road House", "Noratus Meadow Cottage"]),
    "Garni": (34, ["Garni Gorge Guest House", "Azat Valley Orchard House"]),
    "Stepanavan": (26, ["Lori Fortress View House"]),
    "Sisian": (26, ["Vorotan River House"]),
}
HOST_HOUSES = [
    # Fixed names: tests and README.md refer to them.
    ("Sevan Lakeside House", "Sevan", 2, "APPROVED"),
    ("Dilijan Forest House", "Dilijan", 3, "PENDING"),
]
STREETS = {
    "Yerevan": ["ул. Абовяна", "ул. Туманяна", "ул. Сарьяна", "ул. Пушкина", "пр. Маштоца", "ул. Исаакяна"],
    "Gyumri": ["ул. Руставели", "ул. Варпетац", "ул. Горького"], "Dilijan": ["ул. Мясникяна", "ул. Гетапня", "ул. Калинина"],
    "Sevan": ["ул. Наиряна", "ул. Камо"], "Tsaghkadzor": ["ул. Братьев Орбели", "ул. Кечареци"],
    "Jermuk": ["ул. Шаумяна", "ул. Мирзояна"], "Goris": ["ул. Маштоца", "ул. Сюники"], "Vanadzor": ["ул. Нжде"],
    "Kapan": ["ул. Шаумяна"], "Ashtarak": ["ул. Нерсеса Аштаракеци"], "Ijevan": ["ул. Ереванян"],
    "Gavar": ["ул. Айрапетяна"], "Garni": ["ул. Чаренца"], "Stepanavan": ["ул. Гарегина Нжде"], "Sisian": ["ул. Сисакана"],
    "Alaverdi": ["ул. Сармена"],
}
ROOMS_RU = {1: "одна комната", 2: "две комнаты", 3: "три комнаты", 4: "четыре комнаты"}
HOUSE_TEXT = [
    "Дом целиком в {city_in}: {rooms}, кухня и двор. Подходит для семьи или компании друзей, есть парковка.",
    "Уютный частный дом на {street} в {city_in}. {rooms_cap}, оборудованная кухня, стиральная машина и Wi-Fi.",
    "Отдельный дом для спокойного отдыха в {city_in}: {rooms}, веранда и садовая мебель. Хозяева встречают гостей.",
]
REVIEW_PROFILES = [
    [5, 5, 4, 5, 5], [4, 5, 4, 4], [4, 4, 3, 4, 5], [3, 4, 3, 3], [5, 4, 5], [3, 2, 3, 4, 3],
    [4, 4, 5, 4, 4, 5], [2, 3, 3, 2], [5, 5, 5, 4], [4, 3, 4],
]
HOTEL_NOTE = ("Сведения об отеле — из OpenStreetMap. Демо-данные: цена и наличие условные, отель не сотрудничает "
              "с ArmaStay; фото номеров — иллюстрации.")
HOUSE_NOTE = "Демо-объявление: дом и хозяин придуманы, фото — иллюстрации."


def distance_km(lat1, lon1, lat2, lon2):
    return math.hypot((lat1 - lat2) * 111.0, (lon1 - lon2) * 84.0)


def city_of(lat, lon):
    best = None
    for city, (clat, clon, radius, *_rest) in CITIES.items():
        d = distance_km(lat, lon, clat, clon)
        if d <= radius and (best is None or d < best[1]):
            best = (city, d)
    return best[0] if best else None


LATIN = re.compile(r"[A-Za-z0-9 '&.,\-\"()]+")
STOP = {"hotel", "hotels", "the", "a", "an", "and", "yerevan", "boutique", "luxury", "collection", "resort", "spa",
        "suites", "suite", "in", "of", "by", "b", "amp"}
# Commons categories of a single hotel are in Yerevan unless listed here.
HOTEL_CATEGORY_CITY = {"Category:Sevan Motel": "Sevan"}
GENERIC_HOTEL_CATEGORIES = ("Category:Hotels in", "Category:Hotel rooms", "Category:Hotel bedrooms",
                            "Category:Hotel bathrooms", "Category:Hotel lobbies", "Category:Hotel living rooms",
                            "Category:Best Western", "Category:Marriott hotels", "Category:Hotel Ibis in")
# Town photos: scenery and streets only (no ATMs, dumps, birds, protests...).
SCENIC = re.compile(r"view|panoram|street|church|monaster|vank|lake|square|town|city|cent(er|re)|landscape|mountain|"
                    r"gorge|canyon|river|park|old|avenue|cathedral|fortress|bridge|waterfall|temple|sunset|winter|"
                    r"autumn|spring|summer|forest|valley|village|house|building|shore|beach|peninsula", re.I)
UNSCENIC = re.compile(r"atm|waste|dump|bird|stadium|protest|revolution|bus|\bcar\b|train|portrait|shop|store|graffiti|"
                      r"statue|monument|sign|grave|cemetery|memorial|police|school|hospital|factory|chemical|plant|"
                      r"poster|museum exhibit|interior|ruin|abandoned|demolition|garbage|people|man|woman|boy|girl",
                      re.I)


# Illustrations of rooms: the file name must say it shows a room; no museum or historic interiors.
INTERIOR = re.compile(r"room|bed|chambre|zimmer|suite|quarto|pok[oó]j|habitaci|camera|interior|lobby|bath|living|"
                      r"wohn|salon|lounge|lobi|hall|kamer|номер|комнат", re.I)
HISTORIC = re.compile(r"museum|muzeum|century|palace|castle|victorian|historic|reconstruct|roman|carnuntum|haus des|"
                      r"\b1[5-9]\d\d\b|\d+th|17\.|18\.|19\.|church|kirche|exhibit|ausstellung|\bman\b|woman|people|girl|boy|"
                      r"embraer|aircraft|plane|yacht|ship|train|empty|showroom", re.I)
OWN_SKIP = re.compile(r"construction|before the reconstruct|demolition|site of", re.I)
CITY_WORDS = {"yerevan", "erevan", "gyumri", "dilijan", "sevan", "tsaghkadzor", "jermuk", "goris", "vanadzor", "kapan",
              "ijevan", "sisian", "garni", "stepanavan", "alaverdi", "armenia", "arm", "nie"}


def clean_name(value):
    value = re.sub(r"[\"«»“”]", "", value or "")
    return re.sub(r"\s+", " ", value).strip(" -,")


def display_name(tags):
    for key in ("name:en", "int_name", "name"):
        value = clean_name(tags.get(key))
        if value and LATIN.fullmatch(value):
            return value
    return None


def tokens(text):
    return {w for w in re.sub(r"[^a-z0-9]+", " ", (text or "").lower()).split() if w not in STOP}


def norm(text):
    return " ".join(sorted(tokens(text)))


class Photos:
    """Free-licensed Commons photos by category; generic pools hand each photo to few listings."""

    def __init__(self, data):
        self.data = {cat: [p for p in photos if self.good(p)] for cat, photos in data.items()}
        self.pointer = {}

    @staticmethod
    def good(photo):
        if photo["width"] < 1000 or photo["width"] < photo["height"] * 1.15:
            return False
        if photo.get("year") and photo["year"] < 2005:
            return False
        if len(short_url(photo)) > 500:
            return False
        return not re.search(r"\b1[89]\d\d\b|guide|map|plan|scan|logo|sign", photo["file"], re.I)

    def pool(self, *categories, scenic=False, interior=False):
        out = []
        for cat in categories:
            for photo in self.data.get(cat, []):
                if scenic and (not SCENIC.search(photo["file"]) or UNSCENIC.search(photo["file"])):
                    continue
                if interior and (not INTERIOR.search(photo["file"]) or HISTORIC.search(photo["file"])):
                    continue
                out.append(photo)
        return out

    def take(self, key, *categories, count=1, scenic=False, interior=False):
        pool = self.pool(*categories, scenic=scenic, interior=interior)
        if not pool:
            return []
        start = self.pointer.get(key, 0)
        picked = [pool[(start + i) % len(pool)] for i in range(min(count, len(pool)))]
        self.pointer[key] = start + len(picked)
        return picked

    def hotel_own(self, name, city):
        """The hotel's own photos: a Commons category named after it, or files named after it in its town's hotel category."""
        wanted = tokens(name)
        if not wanted:
            return []
        for cat, photos in self.data.items():
            if not photos or cat.startswith(GENERIC_HOTEL_CATEGORIES):
                continue
            label = cat.split(":", 1)[1]
            label_tokens = tokens(label)
            if HOTEL_CATEGORY_CITY.get(cat, "Yerevan") != city or not label_tokens:
                continue
            if label_tokens == wanted or (len(label_tokens) >= 2 and label_tokens <= wanted):
                usable = [p for p in photos if not OWN_SKIP.search(p["file"])]
                usable.sort(key=lambda p: -len(wanted & tokens(p["file"])))
                return usable[:2]
        distinctive = wanted - CITY_WORDS
        if not distinctive or len(" ".join(distinctive)) < 4:
            return []
        town_hotels = self.data.get(f"Category:Hotels in {city}", [])
        return [p for p in town_hotels if distinctive <= tokens(p["file"]) and not OWN_SKIP.search(p["file"])][:2]


def short_url(photo):
    """The shorter of the thumbnail URL and Special:FilePath (room_images.url is VARCHAR(512))."""
    file_path = "https://commons.wikimedia.org/wiki/Special:FilePath/" + \
        __import__("urllib.parse").parse.quote(photo["file"]) + "?width=1200"
    return min(photo["url"], file_path, key=len)


def as_photo(photo):
    return {"url": short_url(photo), "author": photo["author"], "license": photo["license"],
            "source": photo["source"], "file": photo["file"]}


def town_photo(photos, city, key):
    cats = CITIES[city][4]
    if not cats:  # Yerevan: no town category crawled; quiet street views instead
        return photos.take(key, "Category:Private houses in Yerevan", "Category:Houses in Armenia", count=1)
    return photos.take(key, *cats, count=1, scenic=True) or photos.take(key, *cats, count=1)


def pick_hotels(osm, photos):
    candidates = []
    for element in osm:
        tags = element["tags"]
        name = display_name(tags)
        lat = element.get("lat") or element["center"]["lat"]
        lon = element.get("lon") or element["center"]["lon"]
        city = city_of(lat, lon)
        if not name or not city or city not in HOTEL_PLAN:
            continue
        own = bool(photos.hotel_own(name, city))
        score = 10 * own + 3 * ("addr:street" in tags) + 2 * ("stars" in tags) + ("website" in tags) + ("name:en" in tags)
        candidates.append({"name": name, "city": city, "lat": round(lat, 6), "lon": round(lon, 6),
                           "street": tags.get("addr:street"), "number": tags.get("addr:housenumber"),
                           "stars": tags.get("stars"), "osm": f"{element['type']}/{element['id']}", "score": score})
    picked, seen = [], set()
    for city, (count, _base) in HOTEL_PLAN.items():
        local = sorted((c for c in candidates if c["city"] == city), key=lambda c: (-c["score"], c["name"]))
        for candidate in local:
            if len([p for p in picked if p["city"] == city]) >= count:
                break
            key = norm(candidate["name"]) or candidate["name"].lower()
            if key in seen:
                continue
            seen.add(key)
            picked.append(candidate)
    return picked


def hotel_listings(photos, hotels):
    listings = []
    for number, hotel in enumerate(hotels):
        city = hotel["city"]
        base = HOTEL_PLAN[city][1]
        stars = int(hotel["stars"]) if (hotel["stars"] or "").isdigit() else 3
        own = photos.hotel_own(hotel["name"], city)
        hotel["own_photos"] = len(own)
        types = ["Standard", "Deluxe"] if number < TWO_ROOM_HOTELS else [["Standard", "Deluxe"][number % 2]]
        address = ", ".join(x for x in [hotel["street"], hotel["number"]] if x) or STREETS[city][number % len(STREETS[city])]
        for room_type in types:
            factor, adults, children, rooms = ROOM_TYPES[room_type]
            price = round(base * factor * (0.85 + 0.1 * stars) * RNG.uniform(0.92, 1.08), 0)
            rooms_photos = photos.take("hotel-room", "Category:Hotel rooms in Armenia", "Category:Hotel bedrooms",
                                       "Category:Hotel rooms", count=2, interior=True)
            extra = photos.take("hotel-bath", "Category:Hotel bathrooms", "Category:Hotel lobbies", count=1, interior=True)
            # Own photos first; without them a room photo (an illustration) leads, the town comes last.
            ordered = own + rooms_photos + extra if own else rooms_photos + extra + town_photo(photos, city, f"town-{city}")
            text = (f"Номер «{ROOM_TYPE_RU[room_type]}» в отеле «{hotel['name']}» в {CITIES[city][3]}"
                    f"{', ' + address if hotel['street'] else ''}. {HOTEL_NOTE}")
            listings.append({
                "kind": "HOTEL", "name": hotel["name"], "roomType": room_type, "city": city,
                "address": f"{address}, {city}", "lat": hotel["lat"], "lon": hotel["lon"],
                "apartmentRooms": rooms, "price": f"{price:.2f}", "maxAdults": adults, "maxChildren": children,
                "description": text, "owner": None, "moderation": "APPROVED",
                "photos": [as_photo(p) for p in ordered],
                "source": {"osm": hotel["osm"], "stars": hotel["stars"], "ownPhotos": len(own)},
                "reviewScores": [],
            })
    return listings


def spot(city, index):
    lat, lon = CITIES[city][0], CITIES[city][1]
    angle = index * 2.39996  # golden angle spreads houses around the centre
    distance = 0.004 + 0.0022 * (index % 7)
    return round(lat + distance * 0.9 * math.sin(angle), 6), round(lon + distance * math.cos(angle), 6)


def house(photos, name, city, index, rooms, base, owner, moderation):
    lat, lon = spot(city, index)
    streets = STREETS[city]
    street = streets[index % len(streets)]
    text = HOUSE_TEXT[index % len(HOUSE_TEXT)].format(
        city_in=CITIES[city][3], rooms=ROOMS_RU[rooms], rooms_cap=ROOMS_RU[rooms].capitalize(), street=street)
    price = round(base * (0.75 + 0.3 * rooms) * RNG.uniform(0.9, 1.12), 0)
    inside = photos.take("house-living", "Category:Living rooms", "Category:Hotel living rooms", count=1, interior=True) + \
        photos.take("house-bed", "Category:Bedrooms in Armenia", "Category:Bedrooms", count=1, interior=True)
    outside = town_photo(photos, city, f"town-{city}") + \
        photos.take("house-outside", "Category:Houses in Armenia", "Category:Private houses in Yerevan", count=1)
    return {
        "kind": "HOUSE", "name": name, "roomType": "House", "city": city,
        "address": f"{street}, {7 + (index * 13) % 90}, {city}", "lat": lat, "lon": lon,
        "apartmentRooms": rooms, "price": f"{price:.2f}", "maxAdults": min(8, 2 * rooms), "maxChildren": 2,
        "minNights": 2 + index % 2, "cancellationPolicy": ["FLEXIBLE", "MODERATE", "STRICT"][index % 3],
        "securityDeposit": ["0.00", "50.00", "100.00"][index % 3],
        "description": f"{text} {HOUSE_NOTE}", "owner": owner, "moderation": moderation,
        "photos": [as_photo(p) for p in inside + outside],
    }


def main():
    osm = json.loads((DATA / "hotels_osm.json").read_text(encoding="utf-8"))
    photos = Photos(json.loads((DATA / "photos.json").read_text(encoding="utf-8")))
    hotels = pick_hotels(osm, photos)
    if len(hotels) < 50:
        raise SystemExit(f"only {len(hotels)} hotels found in hotels_osm.json")
    listings = hotel_listings(photos, hotels)

    houses, index = [], 0
    for city, (base, names) in HOUSES.items():
        for name in names:
            index += 1
            houses.append(house(photos, name, city, index, 1 + index % 4, base, None, "APPROVED"))
    for number, house_listing in enumerate(houses):
        house_listing["reviewScores"] = [] if number % 4 == 3 else REVIEW_PROFILES[number % len(REVIEW_PROFILES)]
    for name, city, rooms, moderation in HOST_HOUSES:
        index += 1
        host = house(photos, name, city, index, rooms, HOUSES[city][0], "host", moderation)
        host["reviewScores"] = []
        houses.append(host)
    listings += houses

    short = [l["name"] for l in listings if len(l["photos"]) < 3]
    if short:
        raise SystemExit(f"listings with fewer than 3 photos: {short[:5]}")
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps({"listings": listings}, ensure_ascii=False, indent=1), encoding="utf-8")
    write_credits(listings)
    hotel_count = len({l["name"] for l in listings if l["kind"] == "HOTEL"})
    print("hotels with their own photos:", sum(1 for h in hotels if h.get("own_photos")))
    print(f"wrote {OUT.name}: {len(listings)} listings - {hotel_count} hotels "
          f"({sum(l['kind'] == 'HOTEL' for l in listings)} rooms), {len(houses)} houses; "
          f"{len({p['file'] for l in listings for p in l['photos']})} distinct photos")


def write_credits(listings):
    lines = [
        "# Demo catalog: sources and photo credits",
        "",
        "Built by `backend/scripts/seed/build_catalog.py` from `backend/scripts/seed/data/` (fetched with `fetch_sources.py`).",
        "",
        "* **Hotels** are real hotels of Armenia from [OpenStreetMap](https://www.openstreetmap.org) "
        "(© OpenStreetMap contributors, [ODbL](https://opendatacommons.org/licenses/odbl/)). Prices and availability "
        "are invented test values, they have no invented reviews, and the hotels do not work with ArmaStay. "
        "For the local demo only, not for a public site.",
        "* **Houses** and their hosts are invented; towns are real.",
        "* **Photos** are free-licensed files from [Wikimedia Commons](https://commons.wikimedia.org), hotlinked, not "
        "copied. Room, bathroom and living-room photos are illustrations, not the rooms of that place.",
        "",
        "| Listing | City | Photo | Author | License |",
        "|---|---|---|---|---|",
    ]
    for listing in listings:
        for photo in listing["photos"]:
            author = re.sub(r"\s+", " ", photo["author"]).replace("|", "/")
            lines.append(f"| {listing['name']} ({listing['roomType']}) | {listing['city']} | "
                         f"[{photo['file']}]({photo['source']}) | {author} | {photo['license']} |")
    CREDITS.write_text("\n".join(lines) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
