package com.armastay.trips;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.GeoDistance;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The hand-written places of Armenia for trip suggestions (resources/trips/places.json), checked at start-up:
 * known tags and seasons, a stay town that {@link CityGeoCatalog} knows, nights 1-7 with min ≤ max, interest 1-5,
 * names and descriptions in en/ru/hy, a place at most {@value #MAX_DAY_TRIP_KM} km from where guests sleep.
 * The model never adds places or facts: this file is the only source.
 */
@Component
public class TripPlaceCatalog {

    public static final String RESOURCE = "trips/places.json";
    /** A place is a day trip from its stay town: farther than this is a mistake in the file. */
    static final double MAX_DAY_TRIP_KM = 90;

    private static final TripPlaceCatalog SHARED = new TripPlaceCatalog();

    private final List<TripPlace> places;
    private final Map<String, TripPlace> byId;
    private final Map<String, List<TripPlace>> byStayTown;

    public TripPlaceCatalog() {
        this(RESOURCE);
    }

    TripPlaceCatalog(String resource) {
        this.places = List.copyOf(read(resource));
        Map<String, TripPlace> ids = new LinkedHashMap<>();
        Map<String, List<TripPlace>> towns = new LinkedHashMap<>();
        for (TripPlace place : places) {
            ids.put(place.id(), place);
            towns.computeIfAbsent(place.stayTown(), town -> new ArrayList<>()).add(place);
        }
        this.byId = Map.copyOf(ids);
        Map<String, List<TripPlace>> frozen = new LinkedHashMap<>();
        towns.forEach((town, list) -> frozen.put(town, List.copyOf(list)));
        this.byStayTown = frozen;
    }

    /** One loaded copy for code outside Spring (the evaluation, tests). */
    public static TripPlaceCatalog shared() {
        return SHARED;
    }

    public List<TripPlace> places() {
        return places;
    }

    public Optional<TripPlace> find(String id) {
        return Optional.ofNullable(id == null ? null : byId.get(id.trim().toLowerCase(Locale.ROOT)));
    }

    /** Towns guests sleep in, in file order. */
    public List<String> stayTowns() {
        return List.copyOf(byStayTown.keySet());
    }

    public List<TripPlace> placesIn(String stayTown) {
        return byStayTown.getOrDefault(stayTown, List.of());
    }

    private static List<TripPlace> read(String resource) {
        JsonNode root;
        try (InputStream in = TripPlaceCatalog.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Missing " + resource);
            }
            root = new ObjectMapper().readTree(in);
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read " + resource, exception);
        }
        CityGeoCatalog towns = new CityGeoCatalog();
        List<TripPlace> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (JsonNode node : root.path("places")) {
            String id = required(node, "id");
            if (!id.equals(id.toLowerCase(Locale.ROOT)) || !seen.add(id)) {
                throw new IllegalStateException("Place id must be unique and lower case: " + id);
            }
            String stayTown = required(node, "stayTown");
            CityGeoCatalog.CityProfile town = towns.findProfile(stayTown)
                    .filter(profile -> profile.name().equals(stayTown))
                    .orElseThrow(() -> new IllegalStateException(id + ": stay town is not a catalog town: " + stayTown));
            double lat = node.path("lat").asDouble(Double.NaN);
            double lon = node.path("lon").asDouble(Double.NaN);
            if (!(lat > 38.8 && lat < 41.4 && lon > 43.4 && lon < 46.7)) {
                throw new IllegalStateException(id + ": coordinates outside Armenia");
            }
            if (GeoDistance.km(lat, lon, town.latitude(), town.longitude()) > MAX_DAY_TRIP_KM) {
                throw new IllegalStateException(id + ": farther than a day trip from " + stayTown);
            }
            int min = node.path("minNights").asInt(0);
            int max = node.path("maxNights").asInt(0);
            if (min < 1 || max < min || max > 7) {
                throw new IllegalStateException(id + ": nights must be 1 <= min <= max <= 7");
            }
            int interest = node.path("interest").asInt(0);
            if (interest < 1 || interest > 5) {
                throw new IllegalStateException(id + ": interest must be 1-5");
            }
            Set<TripInterest> tags = enums(node.path("tags"), TripInterest.class, id);
            if (tags.isEmpty()) {
                throw new IllegalStateException(id + ": no tags");
            }
            Set<Season> best = enums(node.path("bestSeasons"), Season.class, id);
            Set<Season> closed = enums(node.path("closedSeasons"), Season.class, id);
            if (best.isEmpty() || best.stream().anyMatch(closed::contains)) {
                throw new IllegalStateException(id + ": best seasons must be set and open");
            }
            result.add(new TripPlace(id, text(node.path("name"), id), lat, lon, stayTown, tags, min, max,
                    best, closed, interest, text(node.path("description"), id), node.path("reviewed").asBoolean(false)));
        }
        if (result.isEmpty()) {
            throw new IllegalStateException(resource + " has no places");
        }
        return result;
    }

    private static String required(JsonNode node, String field) {
        String value = node.path(field).asText("").trim();
        if (value.isEmpty()) {
            throw new IllegalStateException("Place without " + field + ": " + node);
        }
        return value;
    }

    private static TripText text(JsonNode node, String id) {
        String en = node.path("en").asText("").trim();
        String ru = node.path("ru").asText("").trim();
        String hy = node.path("hy").asText("").trim();
        if (en.isEmpty() || ru.isEmpty() || hy.isEmpty()) {
            throw new IllegalStateException(id + ": text missing in en/ru/hy");
        }
        return new TripText(en, ru, hy);
    }

    private static <E extends Enum<E>> Set<E> enums(JsonNode array, Class<E> type, String id) {
        Set<E> values = EnumSet.noneOf(type);
        for (JsonNode value : array) {
            try {
                values.add(Enum.valueOf(type, value.asText()));
            } catch (IllegalArgumentException exception) {
                throw new IllegalStateException(id + ": unknown " + type.getSimpleName() + " " + value.asText());
            }
        }
        return values;
    }
}
