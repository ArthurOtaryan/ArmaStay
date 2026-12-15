package com.armastay.config.seed;

import com.armastay.entity.PropertyKind;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Plausible amenities for a dev-catalog listing (AMN-7), deterministic by kind, town and id, so a rerun gives the
 * same ticks. Rules of thumb: hotels have the hotel basics; houses have a kitchen and a washing machine; the hot
 * Ararat valley has air conditioning, the mountains have heating and often a generator; views follow the town.
 */
public final class DemoAmenityPlan {

    /** Summers above 35 °C: air conditioning is expected. */
    static final Set<String> HOT = Set.of("Yerevan", "Vagharshapat", "Artashat", "Masis", "Vedi", "Armavir", "Ashtarak",
            "Abovyan", "Areni", "Yeghegnadzor", "Meghri", "Kapan", "Ijevan", "Noyemberyan", "Talin");
    static final Set<String> LAKE = Set.of("Sevan", "Gavar", "Martuni", "Chambarak", "Vardenis");
    static final Set<String> MOUNTAINS = Set.of("Dilijan", "Tsaghkadzor", "Jermuk", "Goris", "Tatev", "Hankavan", "Stepanavan",
            "Alaverdi", "Aparan", "Byurakan", "Garni", "Sisian", "Vayk", "Kajaran", "Spitak", "Vanadzor", "Hrazdan", "Ijevan");
    /** Towns on the Ararat plain with the mountain in sight on a clear day. */
    static final Set<String> ARARAT_SIGHT = Set.of("Yerevan", "Vagharshapat", "Artashat", "Masis", "Vedi", "Armavir",
            "Ashtarak", "Abovyan", "Garni", "Byurakan");
    /** Bigger towns: apartments with balconies and lifts, paid parking in the centre. */
    static final Set<String> CITIES = Set.of("Yerevan", "Gyumri", "Vanadzor");

    private DemoAmenityPlan() {
    }

    public static Map<String, String> amenitiesFor(long id, PropertyKind kind, String city, int maxChildren) {
        Map<String, String> ticks = new LinkedHashMap<>();
        String town = city == null ? "" : city;
        boolean house = kind == PropertyKind.HOUSE;
        boolean urban = CITIES.contains(town);
        boolean rural = !urban && !HOT.contains(town);

        ticks.put("WIFI", house ? (id % 3 == 0 ? "30" : "60") : "100");
        ticks.put("HEATING", null);
        ticks.put("HOT_WATER_24H", null);
        ticks.put("TOWELS", null);
        if (HOT.contains(town)) {
            ticks.put("AIR_CONDITIONING", house && id % 2 == 1 ? "ONE_ROOM" : "ALL_ROOMS");
        }

        if (house) {
            ticks.put("KITCHEN", null);
            ticks.put("FRIDGE", null);
            ticks.put("STOVE", null);
            ticks.put("KETTLE", null);
            ticks.put("DISHES", null);
            ticks.put("WASHING_MACHINE", null);
            if (id % 2 == 0) {
                ticks.put("MICROWAVE", null);
            }
            if (id % 3 == 1) {
                ticks.put("COFFEE_MAKER", null);
            }
            if (!urban || id % 3 == 0) {
                ticks.put("PARKING", "FREE");
            }
            if (urban) {
                ticks.put("BALCONY", null);
            } else {
                ticks.put("GARDEN", null);
                ticks.put("BBQ_GRILL", null);
            }
            if (id % 4 == 0) {
                ticks.put("PETS_ALLOWED", null);
            }
            if (maxChildren > 0) {
                ticks.put("CHILD_FRIENDLY", null);
            }
            if (rural) {
                ticks.put("BACKUP_POWER", null);
                if (id % 3 == 0) {
                    ticks.put("WATER_TANK", null);
                }
                if (id % 5 == 0) {
                    ticks.put("TONIR", null);
                }
            }
            ticks.put("FIRST_AID_KIT", null);
        } else {
            ticks.put("TV", null);
            ticks.put("PRIVATE_BATHROOM", null);
            ticks.put("HAIR_DRYER", null);
            ticks.put("KETTLE", null);
            ticks.put("PARKING", "Yerevan".equals(town) ? "PAID" : "FREE");
            if (urban) {
                ticks.put("ELEVATOR", null);
            }
            if (id % 2 == 0) {
                ticks.put("BREAKFAST", null);
            }
            if (id % 3 == 0) {
                ticks.put("WORKSPACE", null);
            }
            ticks.put("FIRE_EXTINGUISHER", null);
            ticks.put("SMOKE_DETECTOR", null);
        }

        if (LAKE.contains(town)) {
            ticks.put("LAKE_VIEW", null);
        } else if (MOUNTAINS.contains(town)) {
            ticks.put("MOUNTAIN_VIEW", null);
        }
        if (ARARAT_SIGHT.contains(town) && id % 3 == 0) {
            ticks.put("ARARAT_VIEW", null);
        }
        return ticks;
    }
}
