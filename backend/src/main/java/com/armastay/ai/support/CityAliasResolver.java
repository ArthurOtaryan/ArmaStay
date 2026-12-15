package com.armastay.ai.support;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Maps hy / ru / en city names to canonical English DB values.
 * Only known aliases are rewritten; unknown strings pass through for whitelist validation.
 * Places missing here are looked up in {@link ArmeniaPlaces} (GeoNames villages and towns).
 */
@Component
public class CityAliasResolver {

    private static final Map<String, String> ALIASES = aliases();
    private static final Map<String, String> RUSSIAN_NAMES = russianNames();
    private static final Map<String, String> ARMENIAN_NAMES = armenianNames();
    // A word right after "рядом с" / "в (районе)" / "near" / "in", or an Armenian word before "մոտ" or ending in "-ում".
    private static final Pattern PLACE_WORD = Pattern.compile(
            "(?<!\\p{L})(?:(?:рядом\\s+с|около|возле|недалеко\\s+от|близ|под|в|во|из|near|around|close\\s+to|in)\\s+"
                    + "(?:(?:районе|района|области|округе|селе|деревне|городе|поселке|посёлке|квартале|district\\s+of|village\\s+of)\\s+)?"
                    + "([\\p{L}'’-]{4,}))"
                    + "|(?<!\\p{L})(?:(\\p{IsArmenian}{4,})\\s+մոտ)|(?<!\\p{L})(\\p{IsArmenian}{3,}ում)(?!\\p{L})",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final int MAX_ENDING = 3;

    private static Map<String, String> aliases() {
        Map<String, String> map = new LinkedHashMap<>();
        put(map, "Yerevan", "yerevan", "ереван", "երևան", "երեւան");
        put(map, "Sevan", "sevan", "севан", "սևան", "սեւան");
        put(map, "Dilijan", "dilijan", "дилижан", "дилишан", "դիլիջան");
        put(map, "Gyumri", "gyumri", "гюмри", "кюмри", "գյումրի");
        put(map, "Vanadzor", "vanadzor", "ванадзор", "ванаджор", "վանաձոր");
        put(map, "Kapan", "kapan", "капан", "կապան");
        put(map, "Jermuk", "jermuk", "джермук", "ջերմուկ");
        put(map, "Tsaghkadzor", "tsaghkadzor", "цахкадзор", "ծաղկաձոր");
        put(map, "Goris", "goris", "горис", "գորիս");
        put(map, "Ashtarak", "ashtarak", "аштарак", "աշտարակ");
        put(map, "Hrazdan", "hrazdan", "раздан", "հրազդան");
        put(map, "Ijevan", "ijevan", "иджеван", "իջևան", "իջեւան");
        put(map, "Armavir", "armavir", "армавир", "արմավիր");
        put(map, "Abovyan", "abovyan", "абовян", "աբովյան");
        put(map, "Gavar", "gavar", "гавар", "գավառ");
        put(map, "Martuni", "martuni", "мартуни", "մարտունի");
        put(map, "Chambarak", "chambarak", "чамбарак", "ճամբարակ");
        put(map, "Vardenis", "vardenis", "варденис", "վարդենիս");
        put(map, "Vedi", "vedi", "веди", "վեդի");
        put(map, "Artashat", "artashat", "арташат", "արտաշատ");
        put(map, "Masis", "masis", "масис", "մասիս");
        put(map, "Vagharshapat", "vagharshapat", "echmiadzin", "etchmiadzin", "ejmiatsin", "вагаршапат", "эчмиадзин", "эчмиадзине", "էջմիածին", "վաղարշապատ");
        put(map, "Garni", "garni", "гарни", "գառնի");
        put(map, "Arzni", "arzni", "арзни", "արզնի");
        put(map, "Charentsavan", "charentsavan", "чаренцаван", "չարենցավան");
        put(map, "Yeghvard", "yeghvard", "егвард", "եղվարդ");
        put(map, "Hankavan", "hankavan", "анкаван", "հանքավան");
        put(map, "Byurakan", "byurakan", "бюракан", "բյուրական");
        put(map, "Aparan", "aparan", "апаран", "ապարան");
        put(map, "Talin", "talin", "талин", "թալին");
        put(map, "Areni", "areni", "арени", "արենի");
        put(map, "Yeghegnadzor", "yeghegnadzor", "ехегнадзор", "եղեգնաձոր");
        put(map, "Vayk", "vayk", "вайк", "վայք");
        put(map, "Sisian", "sisian", "сисиан", "սիսիան");
        put(map, "Tatev", "tatev", "татев", "տաթև", "տաթեւ");
        put(map, "Meghri", "meghri", "мегри", "մեղրի");
        put(map, "Kajaran", "kajaran", "каджаран", "քաջարան");
        put(map, "Alaverdi", "alaverdi", "алаверди", "ալավերդի");
        put(map, "Stepanavan", "stepanavan", "степанаван", "ստեփանավան");
        put(map, "Spitak", "spitak", "спитак");
        put(map, "Noyemberyan", "noyemberyan", "ноемберян", "նոյեմբերյան");
        put(map, "Sharm El Sheikh", "sharm el sheikh", "sharm el-sheikh", "sharm", "шарм-эль-шейх", "шарм эль шейх",
                "шарм", "շարմ էլ շեյխ", "շարմ");
        put(map, "Hurghada", "hurghada", "хургада", "хургаде", "հուրգադա");
        return Map.copyOf(map);
    }

    private static Map<String, String> russianNames() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("Yerevan", "Ереван");
        map.put("Sevan", "Севан");
        map.put("Dilijan", "Дилижан");
        map.put("Gyumri", "Гюмри");
        map.put("Sharm El Sheikh", "Шарм-эль-Шейх");
        map.put("Hurghada", "Хургада");
        map.put("Vanadzor", "Ванадзор");
        map.put("Kapan", "Капан");
        map.put("Jermuk", "Джермук");
        map.put("Tsaghkadzor", "Цахкадзор");
        map.put("Goris", "Горис");
        map.put("Ashtarak", "Аштарак");
        map.put("Hrazdan", "Раздан");
        map.put("Ijevan", "Иджеван");
        map.put("Armavir", "Армавир");
        map.put("Abovyan", "Абовян");
        map.put("Gavar", "Гавар");
        map.put("Martuni", "Мартуни");
        map.put("Chambarak", "Чамбарак");
        map.put("Vardenis", "Варденис");
        map.put("Vedi", "Веди");
        map.put("Artashat", "Арташат");
        map.put("Masis", "Масис");
        map.put("Vagharshapat", "Эчмиадзин");
        map.put("Garni", "Гарни");
        map.put("Arzni", "Арзни");
        map.put("Charentsavan", "Чаренцаван");
        map.put("Yeghvard", "Егвард");
        map.put("Hankavan", "Анкаван");
        map.put("Byurakan", "Бюракан");
        map.put("Aparan", "Апаран");
        map.put("Talin", "Талин");
        map.put("Areni", "Арени");
        map.put("Yeghegnadzor", "Ехегнадзор");
        map.put("Vayk", "Вайк");
        map.put("Sisian", "Сисиан");
        map.put("Tatev", "Татев");
        map.put("Meghri", "Мегри");
        map.put("Kajaran", "Каджаран");
        map.put("Alaverdi", "Алаверди");
        map.put("Stepanavan", "Степанаван");
        map.put("Spitak", "Спитак");
        map.put("Noyemberyan", "Ноемберян");
        return Map.copyOf(map);
    }

    private static Map<String, String> armenianNames() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("Yerevan", "Երևան");
        map.put("Sevan", "Սևան");
        map.put("Dilijan", "Դիլիջան");
        map.put("Gyumri", "Գյումրի");
        map.put("Sharm El Sheikh", "Շարմ էլ Շեյխ");
        map.put("Hurghada", "Հուրգադա");
        map.put("Vanadzor", "Վանաձոր");
        map.put("Kapan", "Կապան");
        map.put("Jermuk", "Ջերմուկ");
        map.put("Tsaghkadzor", "Ծաղկաձոր");
        map.put("Goris", "Գորիս");
        map.put("Ashtarak", "Աշտարակ");
        map.put("Hrazdan", "Հրազդան");
        map.put("Ijevan", "Իջևան");
        map.put("Armavir", "Արմավիր");
        map.put("Abovyan", "Աբովյան");
        map.put("Gavar", "Գավառ");
        map.put("Martuni", "Մարտունի");
        map.put("Chambarak", "Ճամբարակ");
        map.put("Vardenis", "Վարդենիս");
        map.put("Vedi", "Վեդի");
        map.put("Artashat", "Արտաշատ");
        map.put("Masis", "Մասիս");
        map.put("Vagharshapat", "Էջմիածին");
        map.put("Garni", "Գառնի");
        map.put("Arzni", "Արզնի");
        map.put("Charentsavan", "Չարենցավան");
        map.put("Yeghvard", "Եղվարդ");
        map.put("Hankavan", "Հանքավան");
        map.put("Byurakan", "Բյուրական");
        map.put("Aparan", "Ապարան");
        map.put("Talin", "Թալին");
        map.put("Areni", "Արենի");
        map.put("Yeghegnadzor", "Եղեգնաձոր");
        map.put("Vayk", "Վայք");
        map.put("Sisian", "Սիսիան");
        map.put("Tatev", "Տաթև");
        map.put("Meghri", "Մեղրի");
        map.put("Kajaran", "Քաջարան");
        map.put("Alaverdi", "Ալավերդի");
        map.put("Stepanavan", "Ստեփանավան");
        map.put("Spitak", "Սպիտակ");
        map.put("Noyemberyan", "Նոյեմբերյան");
        return Map.copyOf(map);
    }

    private static void put(Map<String, String> map, String canonical, String... aliases) {
        map.put(canonical.toLowerCase(Locale.ROOT), canonical);
        for (String alias : aliases) {
            map.put(alias.toLowerCase(Locale.ROOT), canonical);
        }
    }

    public String resolve(String city) {
        if (city == null || city.isBlank()) {
            return city;
        }
        String trimmed = city.trim();
        String mapped = ALIASES.get(trimmed.toLowerCase(Locale.ROOT));
        if (mapped != null) {
            return mapped;
        }
        return ArmeniaPlaces.find(trimmed).map(ArmeniaPlaces.Place::name).orElse(trimmed);
    }

    public String displayLocationName(String canonical, QueryLanguage language) {
        if (canonical == null || canonical.isBlank()) {
            return canonical;
        }
        Map<String, String> russian = Map.ofEntries(
                Map.entry("Gegharkunik", "Гегаркуник"), Map.entry("Aragatsotn", "Арагацотн"),
                Map.entry("Ararat", "Арарат"), Map.entry("Armavir", "Армавир"), Map.entry("Kotayk", "Котайк"),
                Map.entry("Lori", "Лори"), Map.entry("Shirak", "Ширак"), Map.entry("Syunik", "Сюник"),
                Map.entry("Tavush", "Тавуш"), Map.entry("Vayots Dzor", "Вайоц Дзор"), Map.entry("Yerevan", "Ереван"));
        Map<String, String> armenian = Map.ofEntries(
                Map.entry("Gegharkunik", "Գեղարքունիք"), Map.entry("Aragatsotn", "Արագածոտն"),
                Map.entry("Ararat", "Արարատ"), Map.entry("Armavir", "Արմավիր"), Map.entry("Kotayk", "Կոտայք"),
                Map.entry("Lori", "Լոռի"), Map.entry("Shirak", "Շիրակ"), Map.entry("Syunik", "Սյունիք"),
                Map.entry("Tavush", "Տավուշ"), Map.entry("Vayots Dzor", "Վայոց ձոր"), Map.entry("Yerevan", "Երևան"));
        return switch (language) {
            case RU -> russian.getOrDefault(canonical, displayName(canonical, language));
            case HY -> armenian.getOrDefault(canonical, displayName(canonical, language));
            case EN -> canonical;
        };
    }

    /**
     * City name to show in a reply. Tool arguments stay English.
     */
    public String displayName(String canonical, QueryLanguage language) {
        if (canonical == null || canonical.isBlank()) {
            return canonical;
        }

        if (language == QueryLanguage.RU && RUSSIAN_NAMES.containsKey(canonical)) {
            return RUSSIAN_NAMES.get(canonical);
        }
        if (language == QueryLanguage.HY && ARMENIAN_NAMES.containsKey(canonical)) {
            return ARMENIAN_NAMES.get(canonical);
        }
        if (language == QueryLanguage.EN) {
            return canonical;
        }
        return ArmeniaPlaces.find(canonical)
                .map(place -> language == QueryLanguage.RU ? place.russian() : place.armenian())
                .orElse(canonical);
    }

    /**
     * Last known city mentioned in free text, including inflected forms
     * such as "Севаном" or "Սևանի".
     */
    public Optional<String> findCanonicalInText(String text) {
        List<String> cities = findAllCanonicalInText(text);
        if (cities.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(cities.get(cities.size() - 1));
    }

    /**
     * Every known city in the phrase, in the order written.
     * "в Ереване либо в Гюмри" → Yerevan, Gyumri.
     */
    public List<String> findAllCanonicalInText(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        String lower = text.toLowerCase(Locale.ROOT);
        List<CityHit> hits = new ArrayList<>();
        for (Map.Entry<String, String> entry : ALIASES.entrySet()) {
            String alias = entry.getKey();
            int from = 0;
            while (from < lower.length()) {
                int at = lower.indexOf(alias, from);
                if (at < 0) {
                    break;
                }
                boolean boundaryBefore = at == 0 || !Character.isLetter(lower.charAt(at - 1));
                if (boundaryBefore) {
                    hits.add(new CityHit(at, alias.length(), entry.getValue()));
                }
                from = at + 1;
            }
        }
        hits.sort(Comparator.comparingInt(CityHit::at).thenComparing(Comparator.comparingInt(CityHit::length).reversed()));

        List<String> cities = new ArrayList<>();
        int coveredUntil = -1;
        for (CityHit hit : hits) {
            if (hit.at < coveredUntil) {
                continue;
            }
            coveredUntil = hit.at + hit.length;
            if (!cities.contains(hit.canonical)) {
                cities.add(hit.canonical);
            }
        }
        if (cities.isEmpty()) {
            findVillage(text).ifPresent(cities::add);
        }
        return cities;
    }

    /**
     * A GeoNames place in a location phrase: "рядом с Мармашеном", "в Одзуне", "Մարմաշենի մոտ".
     * Only words in such a phrase are tried, so ordinary words are not read as village names.
     */
    private Optional<String> findVillage(String text) {
        Matcher matcher = PLACE_WORD.matcher(text);
        while (matcher.find()) {
            String word = matcher.group(1) != null ? matcher.group(1)
                    : matcher.group(2) != null ? matcher.group(2) : matcher.group(3);
            for (int cut = 0; cut <= MAX_ENDING && word.length() - cut >= 4; cut++) {
                Optional<ArmeniaPlaces.Place> place = ArmeniaPlaces.find(word.substring(0, word.length() - cut));
                if (place.isPresent()) {
                    return Optional.of(place.get().name());
                }
            }
        }
        return Optional.empty();
    }

    private record CityHit(int at, int length, String canonical) {
    }
}
