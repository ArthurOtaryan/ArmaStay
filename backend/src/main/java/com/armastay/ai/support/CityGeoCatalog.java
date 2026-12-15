package com.armastay.ai.support;

import com.armastay.entity.StayTag;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Canonical city centers, marz, and stay tags for Armenia search.
 * Lookup table — not GeoJSON.
 */
@Component
public class CityGeoCatalog {

    public record CityCenter(String name, double latitude, double longitude) {
    }

    public record CityProfile(
            String name,
            double latitude,
            double longitude,
            String marz,
            Set<StayTag> stayTags
    ) {
        public CityCenter center() {
            return new CityCenter(name, latitude, longitude);
        }
    }

    /** The only region outside Armenia: two demo resorts. Routes and trips (by car) never use it. */
    public static final String EGYPT = "Egypt";

    private static final Map<String, String> MARZ_ALIASES = Map.ofEntries(
            Map.entry("egypt", EGYPT),
            Map.entry("египет", EGYPT),
            Map.entry("египт", EGYPT), // "в Египте"
            Map.entry("եգիպտոս", EGYPT),
            Map.entry("yerevan", "Yerevan"),
            Map.entry("ереван", "Yerevan"),
            Map.entry("երևան", "Yerevan"),
            Map.entry("երեւան", "Yerevan"),
            Map.entry("aragatsotn", "Aragatsotn"),
            Map.entry("арагацотн", "Aragatsotn"),
            Map.entry("արագածոտն", "Aragatsotn"),
            Map.entry("armavir", "Armavir"),
            Map.entry("армавир", "Armavir"),
            Map.entry("արմավիր", "Armavir"),
            Map.entry("gegharkunik", "Gegharkunik"),
            Map.entry("гехаркуник", "Gegharkunik"),
            Map.entry("гегаркуник", "Gegharkunik"),
            Map.entry("геракркуник", "Gegharkunik"),
            Map.entry("գեղարքունիք", "Gegharkunik"),
            Map.entry("kotayk", "Kotayk"),
            Map.entry("котайк", "Kotayk"),
            Map.entry("կոտայք", "Kotayk"),
            Map.entry("lori", "Lori"),
            Map.entry("лори", "Lori"),
            Map.entry("լոռի", "Lori"),
            Map.entry("shirak", "Shirak"),
            Map.entry("ширак", "Shirak"),
            Map.entry("շիրակ", "Shirak"),
            Map.entry("syunik", "Syunik"),
            Map.entry("сюник", "Syunik"),
            Map.entry("սյունիք", "Syunik"),
            Map.entry("tavush", "Tavush"),
            Map.entry("тавуш", "Tavush"),
            Map.entry("տավուշ", "Tavush"),
            Map.entry("vayots dzor", "Vayots Dzor"),
            Map.entry("vayots-dzor", "Vayots Dzor"),
            Map.entry("vayotsdzor", "Vayots Dzor"),
            Map.entry("вайоц дзор", "Vayots Dzor"),
            Map.entry("вайоц-дзор", "Vayots Dzor"),
            Map.entry("վայոց ձոր", "Vayots Dzor"),
            Map.entry("վայոց-ձոր", "Vayots Dzor")
    );

    private static final List<CityProfile> PROFILES = List.of(
            profile("Yerevan", 40.1792, 44.4991, "Yerevan", StayTag.CITY),
            profile("Sevan", 40.5550, 44.9531, "Gegharkunik", StayTag.LAKE),
            profile("Gavar", 40.3580, 45.1260, "Gegharkunik", StayTag.LAKE),
            profile("Martuni", 40.1370, 45.3050, "Gegharkunik", StayTag.LAKE),
            profile("Chambarak", 40.5960, 45.3540, "Gegharkunik", StayTag.LAKE),
            profile("Vardenis", 40.1830, 45.7280, "Gegharkunik", StayTag.LAKE),
            profile("Dilijan", 40.7408, 44.8631, "Tavush", StayTag.MONASTERY),
            profile("Gyumri", 40.7942, 43.8453, "Shirak", StayTag.CITY),
            profile("Vanadzor", 40.8128, 44.4883, "Lori", StayTag.CITY),
            profile("Kapan", 39.2075, 46.4058, "Syunik", StayTag.CITY),
            profile("Jermuk", 39.8417, 45.6722, "Vayots Dzor", StayTag.SPA, StayTag.WINE),
            profile("Tsaghkadzor", 40.5333, 44.7167, "Kotayk", StayTag.SKI),
            profile("Goris", 39.5078, 46.3386, "Syunik", StayTag.MONASTERY),
            profile("Ashtarak", 40.2991, 44.3620, "Aragatsotn", StayTag.MONASTERY),
            profile("Hrazdan", 40.4975, 44.7662, "Kotayk", StayTag.CITY),
            profile("Ijevan", 40.8756, 45.1492, "Tavush", StayTag.WINE),
            profile("Armavir", 40.1545, 44.0382, "Armavir", StayTag.MONASTERY),
            profile("Abovyan", 40.2739, 44.6334, "Kotayk", StayTag.CITY),
            profile("Vedi", 39.9106, 44.7278, "Ararat", StayTag.WINE),
            profile("Artashat", 39.9539, 44.5506, "Ararat", StayTag.CITY),
            profile("Masis", 40.0676, 44.4358, "Ararat", StayTag.CITY),
            profile("Vagharshapat", 40.1653, 44.2925, "Armavir", StayTag.MONASTERY),
            profile("Garni", 40.1194, 44.7339, "Kotayk", StayTag.MONASTERY),
            profile("Arzni", 40.2967, 44.5967, "Kotayk", StayTag.SPA),
            profile("Charentsavan", 40.4028, 44.6417, "Kotayk", StayTag.CITY),
            profile("Yeghvard", 40.3250, 44.4814, "Kotayk", StayTag.CITY),
            profile("Hankavan", 40.6333, 44.4833, "Kotayk", StayTag.SPA),
            profile("Byurakan", 40.3389, 44.2719, "Aragatsotn", StayTag.MONASTERY),
            profile("Aparan", 40.5933, 44.3589, "Aragatsotn", StayTag.CITY),
            profile("Talin", 40.3911, 43.8711, "Aragatsotn", StayTag.CITY),
            profile("Areni", 39.7206, 45.1847, "Vayots Dzor", StayTag.WINE),
            profile("Yeghegnadzor", 39.7611, 45.3333, "Vayots Dzor", StayTag.WINE, StayTag.MONASTERY),
            profile("Vayk", 39.6889, 45.4667, "Vayots Dzor", StayTag.CITY),
            profile("Sisian", 39.5208, 46.0322, "Syunik", StayTag.CITY),
            profile("Tatev", 39.3797, 46.2500, "Syunik", StayTag.MONASTERY),
            profile("Meghri", 38.9031, 46.2444, "Syunik", StayTag.CITY),
            profile("Kajaran", 39.1511, 46.1600, "Syunik", StayTag.CITY),
            profile("Alaverdi", 41.0975, 44.6714, "Lori", StayTag.MONASTERY),
            profile("Stepanavan", 41.0094, 44.3867, "Lori", StayTag.CITY),
            profile("Spitak", 40.8322, 44.2675, "Lori", StayTag.CITY),
            profile("Noyemberyan", 41.1722, 44.9997, "Tavush", StayTag.WINE),
            profile("Sharm El Sheikh", 27.9158, 34.3300, EGYPT),
            profile("Hurghada", 27.2579, 33.8116, EGYPT)
    );

    private static final Map<String, CityProfile> BY_NAME = PROFILES.stream()
            .collect(Collectors.toUnmodifiableMap(profile -> key(profile.name()), profile -> profile));

    private static CityProfile profile(String name, double lat, double lon, String marz, StayTag... tags) {
        return new CityProfile(name, lat, lon, marz, Set.copyOf(Arrays.asList(tags)));
    }

    private static String key(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    public Optional<CityCenter> findCenter(String canonicalCity) {
        return findProfile(canonicalCity).map(CityProfile::center);
    }

    public Optional<CityCenter> findCenterForMarz(String marz, StayTag stayTag) {
        List<CityProfile> matches = PROFILES.stream()
                .filter(profile -> marz == null || marz.equalsIgnoreCase(profile.marz()))
                .filter(profile -> stayTag == null || profile.stayTags().contains(stayTag))
                .toList();
        if (matches.isEmpty()) {
            return Optional.empty();
        }
        double latitude = matches.stream().mapToDouble(profile -> profile.center().latitude()).average().orElseThrow();
        double longitude = matches.stream().mapToDouble(profile -> profile.center().longitude()).average().orElseThrow();
        return Optional.of(new CityCenter(marz == null ? "catalog" : marz, latitude, longitude));
    }

    public Optional<CityProfile> findProfile(String city) {
        if (city == null || city.isBlank()) {
            return Optional.empty();
        }
        CityProfile curated = BY_NAME.get(key(city));
        if (curated != null) {
            return Optional.of(curated);
        }
        // Villages and towns outside the hand-made list: coordinates and marz, no stay tags.
        return ArmeniaPlaces.find(city)
                .map(place -> new CityProfile(place.name(), place.latitude(), place.longitude(), place.marz(), Set.of()));
    }

    /** A town that can be reached by road from the other towns, so it may be a route stop. */
    public Optional<CityProfile> findArmenianProfile(String city) {
        return findProfile(city).filter(profile -> !EGYPT.equals(profile.marz()));
    }

    public List<CityProfile> profiles() {
        return PROFILES;
    }

    public List<String> marzes() {
        return PROFILES.stream()
                .map(CityProfile::marz)
                .distinct()
                .sorted()
                .toList();
    }

    public Optional<String> resolveMarz(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String canonical = MARZ_ALIASES.get(key(raw));
        if (canonical != null) {
            return Optional.of(canonical);
        }
        return marzes().stream()
                .filter(marz -> marz.equalsIgnoreCase(raw.trim()))
                .findFirst();
    }

    public Optional<String> resolveMarzInText(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        String normalized = text.toLowerCase(Locale.ROOT).replace('ё', 'е');
        for (Map.Entry<String, String> entry : MARZ_ALIASES.entrySet()) {
            if (normalized.contains(entry.getKey())) {
                return Optional.of(entry.getValue());
            }
        }
        return Optional.empty();
    }

    public List<String> cityNamesFor(String marz, StayTag stayTag) {
        return PROFILES.stream()
                .filter(profile -> marz == null || marz.equalsIgnoreCase(profile.marz()))
                .filter(profile -> stayTag == null || profile.stayTags().contains(stayTag))
                .map(CityProfile::name)
                .toList();
    }

    public List<String> intersectWithKnownCities(Collection<String> candidates, Collection<String> knownCities) {
        if (candidates == null || candidates.isEmpty() || knownCities == null) {
            return List.of();
        }
        Set<String> known = knownCities.stream()
                .filter(city -> city != null && !city.isBlank())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return candidates.stream()
                .filter(city -> known.stream().anyMatch(allowed -> allowed.equalsIgnoreCase(city)))
                .map(city -> known.stream()
                        .filter(allowed -> allowed.equalsIgnoreCase(city))
                        .findFirst()
                        .orElse(city))
                .distinct()
                .toList();
    }
}
