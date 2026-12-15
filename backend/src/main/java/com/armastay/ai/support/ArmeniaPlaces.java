package com.armastay.ai.support;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * About 1,200 Armenian towns and villages from GeoNames (CC BY 4.0), read from
 * geo/armenia-places.tsv. Used only when a place is not in the hand-made CityGeoCatalog,
 * so the search still knows nothing that is not on this list.
 */
public final class ArmeniaPlaces {

    public record Place(String name, double latitude, double longitude, String marz, String russian, String armenian) {
    }

    private static final String RESOURCE = "/geo/armenia-places.tsv";
    private static final Map<String, Place> BY_ALIAS = load();

    private ArmeniaPlaces() {
    }

    public static Optional<Place> find(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(BY_ALIAS.get(key(name)));
    }

    static String key(String name) {
        return name.trim().toLowerCase(Locale.ROOT).replace('ё', 'е').replace('’', '\'').replace("եւ", "և");
    }

    private static Map<String, Place> load() {
        Map<String, Place> byAlias = new HashMap<>();
        try (InputStream stream = ArmeniaPlaces.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                return Map.of();
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] cols = line.split("\t", -1);
                Place place = new Place(cols[0], Double.parseDouble(cols[1]), Double.parseDouble(cols[2]), cols[3],
                        cols[4].isEmpty() ? null : cols[4], cols[5].isEmpty() ? null : cols[5]);
                byAlias.putIfAbsent(key(cols[0]), place);
                for (String alias : cols[6].split("\\|")) {
                    byAlias.putIfAbsent(key(alias), place);
                }
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not read " + RESOURCE, exception);
        }
        return Map.copyOf(byAlias);
    }
}
