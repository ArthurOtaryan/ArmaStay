package com.armastay.events;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.support.CityGeoCatalog;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Large venues with sourced coordinates (events/venues.json). An event whose venue is not here
 * gets the centre of its city from {@link CityGeoCatalog} and is marked approximate.
 */
@Component
public class VenueCatalog {

    public record Venue(String name, List<String> aliases, String city, double latitude, double longitude, Integer capacity) {
    }

    public record Location(String venueName, double latitude, double longitude, boolean approximate, Integer capacity) {
    }

    private final List<Venue> venues;
    private final CityGeoCatalog cityGeoCatalog;

    public VenueCatalog(CityGeoCatalog cityGeoCatalog) {
        this.cityGeoCatalog = cityGeoCatalog;
        this.venues = load();
    }

    public List<Venue> venues() {
        return venues;
    }

    /** The catalog venue whose name or alias appears in {@code venueName} (longest alias wins). */
    public Optional<Venue> find(String venueName, String city) {
        if (venueName == null || venueName.isBlank()) {
            return Optional.empty();
        }
        String text = normalize(venueName);
        Venue best = null;
        int bestLength = 0;
        for (Venue venue : venues) {
            if (city != null && !venue.city().equalsIgnoreCase(city)) {
                continue;
            }
            for (String alias : names(venue)) {
                String key = normalize(alias);
                if (key.length() > bestLength && (text.contains(key) || allWordsIn(key, text))) {
                    best = venue;
                    bestLength = key.length();
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /** Venue coordinates, else the city centre (approximate), else empty when the city is unknown too. */
    public Optional<Location> locate(String venueName, String city) {
        Optional<Venue> venue = find(venueName, city);
        if (venue.isPresent()) {
            Venue found = venue.get();
            return Optional.of(new Location(found.name(), found.latitude(), found.longitude(), false, found.capacity()));
        }
        return cityGeoCatalog.findCenter(city)
                .map(center -> new Location(venueName, center.latitude(), center.longitude(), true, null));
    }

    /** "концертный зал хачатуряна" inside "концертный зал им арама хачатуряна": every word of a multi-word alias. */
    private static boolean allWordsIn(String alias, String text) {
        String[] words = alias.split(" ");
        if (words.length < 2) {
            return false;
        }
        List<String> textWords = List.of(text.split(" "));
        for (String word : words) {
            if (!textWords.contains(word)) {
                return false;
            }
        }
        return true;
    }

    private static List<String> names(Venue venue) {
        List<String> names = new ArrayList<>(venue.aliases());
        names.add(venue.name());
        return names;
    }

    static String normalize(String value) {
        return value.toLowerCase(Locale.ROOT).replace('ё', 'е').replaceAll("[\"«»“”'’.,]", " ").replaceAll("\\s+", " ").trim();
    }

    private static List<Venue> load() {
        try (InputStream stream = VenueCatalog.class.getResourceAsStream("/events/venues.json")) {
            if (stream == null) {
                return List.of();
            }
            JsonNode root = new ObjectMapper().readTree(stream);
            List<Venue> venues = new ArrayList<>();
            for (JsonNode node : root.path("venues")) {
                List<String> aliases = new ArrayList<>();
                node.path("aliases").forEach(alias -> aliases.add(alias.asText()));
                venues.add(new Venue(node.path("name").asText(), List.copyOf(aliases), node.path("city").asText(),
                        node.path("latitude").asDouble(), node.path("longitude").asDouble(),
                        node.path("capacity").isNumber() ? node.path("capacity").asInt() : null));
            }
            return List.copyOf(venues);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not read events/venues.json", exception);
        }
    }
}
