package com.armastay.ai.support;

import com.armastay.entity.StayTag;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Resolves free-form location mentions to the search vocabulary.
 * The returned values are safe tool arguments; fuzzy matching is limited to
 * known gazetteer entries to avoid inventing a city.
 */
@Component
public class LocationResolver {
    private static final Pattern PROXIMITY = Pattern.compile(
            "\\b(около|рядом|недалеко|окрестност|район|near|around|close\\s+to)\\b|(?:ի|ի)\\s*մոտ",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MARZ_CUE = Pattern.compile(
            "област|марз|регион|province|region|մարզ|շրջան",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern LAKE_SEVAN = Pattern.compile(
            "озер\\w*\\s+севан|lake\\s+sevan|սևան\\w*\\s+լիճ|լիճ\\s+սևան|у\\s+озера\\s+севан",
            Pattern.CASE_INSENSITIVE);

    private final CityAliasResolver cityAliasResolver;
    private final CityGeoCatalog cityGeoCatalog;

    public LocationResolver(CityAliasResolver cityAliasResolver, CityGeoCatalog cityGeoCatalog) {
        this.cityAliasResolver = cityAliasResolver;
        this.cityGeoCatalog = cityGeoCatalog;
    }

    public Optional<Location> resolve(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        String normalized = normalize(text);

        if (LAKE_SEVAN.matcher(normalized).find()) {
            return Optional.of(new Location("LANDMARK", "lake-sevan", "Lake Sevan",
                    null, cityGeoCatalog.cityNamesFor("Gegharkunik", StayTag.LAKE), null));
        }

        List<String> cities = cityAliasResolver.findAllCanonicalInText(text);
        if (!cities.isEmpty()) {
            String city = cities.get(cities.size() - 1);
            boolean proximity = isProximity(normalized);
            return Optional.of(new Location(
                    proximity ? "NEAR_CITY" : "CITY",
                    city.toLowerCase(Locale.ROOT),
                    city,
                    cityGeoCatalog.findProfile(city).map(CityGeoCatalog.CityProfile::marz).orElse(null),
                    List.of(city),
                    proximity ? 30.0 : null
            ));
        }

        Optional<String> resolvedMarz = cityGeoCatalog.resolveMarzInText(normalized);
        if (resolvedMarz.isPresent()) {
            String marz = resolvedMarz.get();
            return Optional.of(new Location("MARZ", marz.toLowerCase(Locale.ROOT), marz,
                    marz, cityGeoCatalog.cityNamesFor(marz, null), null));
        }
        for (String marz : cityGeoCatalog.marzes()) {
            if (containsFuzzy(normalized, marz)) {
                return Optional.of(new Location("MARZ", marz.toLowerCase(Locale.ROOT), marz,
                        marz, cityGeoCatalog.cityNamesFor(marz, null), null));
            }
        }
        return Optional.empty();
    }

    private boolean isProximity(String normalized) {
        return normalized.contains("около")
                || normalized.contains("рядом")
                || normalized.contains("недалеко")
                || normalized.contains("окрестност")
                || normalized.contains("район")
                || normalized.contains("near ")
                || normalized.contains("around ")
                || normalized.contains("close to")
                || normalized.contains("մոտ");
    }

    private boolean containsFuzzy(String text, String value) {
        String candidate = normalize(value);
        if (text.contains(candidate)) {
            return true;
        }
        for (String token : text.split("\\s+")) {
            if (token.length() >= 5 && levenshtein(token, candidate) <= 2) {
                return true;
            }
        }
        return false;
    }

    private String normalize(String value) {
        return Normalizer.normalize(value.toLowerCase(Locale.ROOT).replace('ё', 'е'), Normalizer.Form.NFKC)
                .replace("և", "եւ")
                .replaceAll("[,.;:!?()]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private int levenshtein(String left, String right) {
        if (left.equals(right)) return 0;
        int[] previous = new int[right.length() + 1];
        for (int j = 0; j <= right.length(); j++) previous[j] = j;
        for (int i = 1; i <= left.length(); i++) {
            int[] current = new int[right.length() + 1];
            current[0] = i;
            for (int j = 1; j <= right.length(); j++) {
                current[j] = Math.min(
                        Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + (left.charAt(i - 1) == right.charAt(j - 1) ? 0 : 1));
            }
            previous = current;
        }
        return previous[right.length()];
    }

    public record Location(
            String type,
            String id,
            String displayName,
            String marz,
            List<String> cities,
            Double radiusKm
    ) {
    }
}
