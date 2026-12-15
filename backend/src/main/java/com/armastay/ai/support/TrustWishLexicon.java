package com.armastay.ai.support;

import com.armastay.amenities.AmenityCatalog;
import com.armastay.honesty.HonestyAspect;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a guest asks the platform to check (CON-2): "тихое" = NOISE confirmed by guests, "не переплатить" = fair price,
 * "с защитой" = event protection. One dictionary (ru/en/hy) for the fast path, the intent extractor and follow-ups.
 *
 * <p>An amenity ("с парковкой", "с Wi-Fi") stays the amenity filter of 07c: the host ticked it, and what guests have
 * disproved is left out anyway (excludeContradicted). Its aspect has to be <i>confirmed</i> only when the guest asks for
 * that: "проверенный Wi-Fi", "быстрый интернет", "confirmed parking". Aspects without an amenity (quiet, clean, near the
 * centre…) can only be checked against reviews, so naming one means "confirmed".
 */
public final class TrustWishLexicon {

    /**
     * @param aspects    aspects that must be confirmed
     * @param negated    aspects the guest says do not matter
     * @param fairPrice  TRUE wanted, FALSE not needed, null not mentioned
     * @param protection TRUE wanted, FALSE not needed, null not mentioned
     */
    public record Wishes(Set<HonestyAspect> aspects, Set<HonestyAspect> negated, Boolean fairPrice, Boolean protection) {
        public static final Wishes NONE = new Wishes(Set.of(), Set.of(), null, null);

        public boolean isEmpty() {
            return aspects.isEmpty() && negated.isEmpty() && fairPrice == null && protection == null;
        }
    }

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final String B = "(?<!\\p{L})";
    private static final String E = "(?!\\p{L})";

    /** Aspects that only reviews can confirm. */
    private static final Map<HonestyAspect, Pattern> ASPECTS = new EnumMap<>(HonestyAspect.class);
    /** The same topics as bare nouns, only for "убери условие про …". */
    private static final Map<HonestyAspect, Pattern> TOPICS = new EnumMap<>(HonestyAspect.class);

    static {
        put(HonestyAspect.NOISE,
                B + "тих(?:ий|ая|ое|ие|ую|ом|ой|их|ого|ими|им)" + E + "|тишин|" + B + "спокойн(?:ый|ая|ое|ые|ую|ом|ой|ых|ого)" + E
                        + "|не\\s+шумн|нешумн|без\\s+шума|бесшумн"
                        + "|" + B + "quiet|" + B + "peaceful|not\\s+noisy|no\\s+noise|noise[- ]free"
                        + "|հանգիստ" + E + "|հանգիստը|լռություն|անաղմուկ|առանց\\s+աղմուկի",
                "шум|noise|noisy|հանգստ|աղմուկ");
        put(HonestyAspect.CLEANLINESS,
                B + "чист(?:ый|ая|ое|ые|ую|ом|ой|ых|ого)" + E + "|чистот|" + B + "clean(?:liness)?" + E + "|spotless|մաքուր|մաքրությ",
                "гряз|dirt|կեղտ");
        put(HonestyAspect.LOCATION,
                "(?:близко|рядом|недалеко|возле|около|вблизи)\\s+(?:к|от|с|со)?\\s*центр|" + B + "в\\s+(?:самом\\s+)?центре" + E
                        + "|(?:close|near|next)\\s+to\\s+(?:the\\s+)?(?:city\\s+)?cent(?:er|re)"
                        + "|near\\s+(?:the\\s+)?(?:city\\s+)?cent(?:er|re)|in\\s+the\\s+(?:city\\s+)?cent(?:er|re)|central\\s+location"
                        + "|կենտրոնին\\s+մոտ|կենտրոնի\\s+մոտ|կենտրոնում",
                "центр|расположен|cent(?:er|re)|location|կենտրոն");
        put(HonestyAspect.VIEW,
                B + "с\\s+(?:красив\\p{L}*\\s+|хорош\\p{L}*\\s+)?видом" + E + "|красив\\p{L}*\\s+вид(?:ом)?" + E
                        + "|(?:nice|good|great|beautiful)\\s+view|with\\s+a\\s+view|գեղեցիկ\\s+տեսարան|տեսարանով",
                B + "вид(?:а|ом)?" + E + "|" + B + "view|տեսարան");
        put(HonestyAspect.BEDS_COMFORT,
                "удобн\\p{L}*\\s+(?:кроват|постел|матрас)|comfortable\\s+(?:bed|mattress)|comfy\\s+bed|հարմարավետ\\s+(?:մահճակալ|անկողին)",
                "кроват|матрас|" + B + "beds?" + E + "|mattress|մահճակալ");
        put(HonestyAspect.HOST_COMMUNICATION,
                "(?:отзывчив|приветлив|дружелюбн)\\p{L}*\\s+хозя|(?:friendly|responsive|helpful)\\s+host|(?:բարեհամբույր|հյուրընկալ)\\s+տանտեր",
                "хозяин|хозяйк|" + B + "host" + E + "|տանտեր");
        put(HonestyAspect.PHOTOS_MATCH,
                "как\\s+на\\s+фото|соответству\\p{L}*\\s+фото|same\\s+as\\s+(?:in\\s+)?the\\s+photos|matches?\\s+the\\s+photos|ինչպես\\s+(?:լուսա)?նկար",
                "фото|photo|լուսանկար");
    }

    private static void put(HonestyAspect aspect, String wish, String topic) {
        ASPECTS.put(aspect, Pattern.compile(wish, FLAGS));
        TOPICS.put(aspect, Pattern.compile(wish + "|" + topic, FLAGS));
    }

    /** A word right before an amenity that asks for proof or quality rather than for a tick. */
    private static final Pattern PROOF_BEFORE = Pattern.compile(
            "(?:провер\\p{L}*|подтвержд\\p{L}*|быстр\\p{L}*|хорош\\p{L}*|стабильн\\p{L}*|надежн\\p{L}*|надёжн\\p{L}*"
                    + "|confirmed|verified|proven|fast|reliable|good|stable|հաստատված|ստուգված|արագ|լավ|կայուն)\\s+$", FLAGS);
    /** "тёплая квартира", "well heated": heating that works, not a radiator on the list. */
    private static final Pattern WARM = Pattern.compile(
            B + "т[её]пл(?:ый|ая|ое|ые|ую|ом|ой)\\s+(?:дом|квартир|номер|жиль|комнат)|well[- ]heated|warm\\s+(?:house|flat|apartment|room)"
                    + "|տաք\\s+(?:տուն|բնակարան|սենյակ)", FLAGS);

    private static final Pattern FAIR = Pattern.compile(
            "не\\s+(?:хочу\\s+|хотелось\\s+бы\\s+|хотим\\s+)?перепла\\p{L}*|без\\s+переплат"
                    + "|(?:честн|справедлив|адекватн|нормальн)\\p{L}*\\s+цен|цен\\p{L}*\\s+(?:честн|справедлив|адекватн)"
                    + "|fair(?:ly)?[- ]price|fair\\s+(?:nightly\\s+)?prices?|(?:not|n't|without|no)\\s+(?:want\\s+to\\s+)?overpay|reasonabl[ey]\\s+price"
                    + "|չգերավճար|առանց\\s+գերավճար|(?:արդար|ազնիվ|ողջամիտ)\\s+գ(?:ին|ն)", FLAGS);
    private static final Pattern FAIR_TOPIC = Pattern.compile(
            "переплат|честн\\p{L}*\\s+цен|цен\\p{L}*\\s+честн|fair|overpay|գերավճար|արդար", FLAGS);

    /** Free cancellation ("if I cancel") is about the guest's own plans, not about the event. */
    private static final Pattern PROTECTION = Pattern.compile(
            B + "с\\s+защитой|защит\\p{L}*\\s+(?:событи|брон)|защищ[её]нн\\p{L}*\\s+(?:брон|жиль)"
                    + "|если\\s+(?!(?:я|мы)" + E + ")(?:\\p{L}+\\s+){0,3}?отмен|на\\s+случай\\s+отмены\\s+(?:концерт|событ|фестивал|матч|мероприят)"
                    + "|with\\s+(?:event\\s+)?protection|event[- ]protect|protected\\s+(?:booking|stay)"
                    + "|" + B + "if\\s+(?!(?:i|we)" + E + ")(?:[\\p{L}']+\\s+){0,4}?cancel"
                    + "|պաշտպանությամբ|պաշտպանված\\s+ամրագր|եթե\\s+(?!(?:ես|մենք)" + E + ")(?:\\p{L}+\\s+){0,3}?չեղարկ", FLAGS);
    private static final Pattern PROTECTION_TOPIC = Pattern.compile("защит|protect|պաշտպան", FLAGS);

    private TrustWishLexicon() {
    }

    /** Wishes named in a message; "тишина не важна" is negated, not wanted. */
    public static Wishes match(String text) {
        if (text == null || text.isBlank()) {
            return Wishes.NONE;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        Set<HonestyAspect> wanted = EnumSet.noneOf(HonestyAspect.class);
        Set<HonestyAspect> negated = EnumSet.noneOf(HonestyAspect.class);
        ASPECTS.forEach((aspect, pattern) -> {
            Matcher matcher = pattern.matcher(lower);
            while (matcher.find()) {
                (AmenityCatalog.negatedAt(lower, matcher.start(), matcher.end()) ? negated : wanted).add(aspect);
            }
        });
        for (AmenityCatalog.Amenity amenity : AmenityCatalog.shared().all()) {
            if (amenity.aspect() == null) {
                continue;
            }
            Matcher matcher = amenity.aliases().matcher(lower);
            while (matcher.find()) {
                String before = lower.substring(Math.max(0, matcher.start() - 30), matcher.start());
                if (PROOF_BEFORE.matcher(before).find() && !AmenityCatalog.negatedAt(lower, matcher.start(), matcher.end())) {
                    wanted.add(amenity.aspect());
                }
            }
        }
        if (WARM.matcher(lower).find()) {
            wanted.add(HonestyAspect.HEATING_COOLING);
        }
        negated.removeAll(wanted);
        return new Wishes(wanted, negated, flag(FAIR, lower), flag(PROTECTION, lower));
    }

    /** What "убери условие про тишину / защиту / честную цену" talks about (bare nouns count here). */
    public static Wishes topics(String text) {
        if (text == null || text.isBlank()) {
            return Wishes.NONE;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        Set<HonestyAspect> named = EnumSet.noneOf(HonestyAspect.class);
        TOPICS.forEach((aspect, pattern) -> {
            if (pattern.matcher(lower).find()) {
                named.add(aspect);
            }
        });
        AmenityCatalog.TextMatch amenities = AmenityCatalog.shared().match(text);
        for (Set<String> codes : List.of(amenities.wanted(), amenities.negated())) {
            codes.forEach(code -> AmenityCatalog.shared().find(code).map(AmenityCatalog.Amenity::aspect).ifPresent(named::add));
        }
        return new Wishes(Set.of(), named, FAIR_TOPIC.matcher(lower).find() ? Boolean.FALSE : null,
                PROTECTION_TOPIC.matcher(lower).find() ? Boolean.FALSE : null);
    }

    /** True when an amenity's tick promises this aspect; the model may not turn such a tick into "confirmed" itself. */
    public static boolean hasAmenity(HonestyAspect aspect) {
        return AmenityCatalog.shared().all().stream().anyMatch(amenity -> amenity.aspect() == aspect);
    }

    /**
     * Amenity codes without the ones a confirmed aspect already covers: guests confirming the Wi-Fi prove more than a
     * tick. Only for an aspect with a single amenity (a confirmed "view" does not say which view).
     */
    public static List<String> withoutCovered(List<String> codes, Set<HonestyAspect> confirmed) {
        if (codes == null || codes.isEmpty() || confirmed.isEmpty()) {
            return codes == null ? List.of() : codes;
        }
        Set<String> kept = new LinkedHashSet<>(codes);
        kept.removeIf(code -> AmenityCatalog.shared().find(code).map(AmenityCatalog.Amenity::aspect)
                .filter(confirmed::contains)
                .filter(aspect -> AmenityCatalog.shared().all().stream().filter(amenity -> amenity.aspect() == aspect).count() == 1)
                .isPresent());
        return List.copyOf(kept);
    }

    private static Boolean flag(Pattern pattern, String lower) {
        Boolean result = null;
        Matcher matcher = pattern.matcher(lower);
        while (matcher.find()) {
            if (!AmenityCatalog.negatedAt(lower, matcher.start(), matcher.end())) {
                return Boolean.TRUE;
            }
            result = Boolean.FALSE;
        }
        return result;
    }
}
