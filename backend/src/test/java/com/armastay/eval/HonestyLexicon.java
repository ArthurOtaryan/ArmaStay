package com.armastay.eval;

import com.armastay.entity.MentionStance;
import com.armastay.honesty.HonestyAggregator;
import com.armastay.honesty.HonestyAspect;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Baseline for the honesty experiment (no LLM): keyword lists per aspect and negative cues in hy / ru / en.
 * A promise = an aspect whose keyword is in the description. A review votes on an aspect when one of its sentences
 * has the aspect keyword: against when that sentence also has a negative cue, otherwise for. The votes go through the
 * same {@link HonestyAggregator} as the real pipeline, so only the reading of the texts differs.
 */
final class HonestyLexicon {

    private static final Map<HonestyAspect, List<String>> KEYWORDS = new EnumMap<>(HonestyAspect.class);
    private static final List<String> NEGATIVE = List.of(
            // en
            "not ", "no ", "n't", "nothing like", "slow", "noisy", "loud", "noise", "dirty", "dust", "far ", "far,", "broken",
            "uncomfortable", "squeaky", "useless", "terrible", "disconnect", "hurt", "small", "paid", "only ", "too soft",
            "disagree", "years ago", "old ",
            // ru
            "не ", "нет", "медлен", "шум", "грязн", "пыль", "плесен", "далеко", "сломан", "неудоб", "скрип", "продавлен",
            "болел", "ужасн", "тесно", "маленьк", "пропада", "жарко", "облез", "стар", "только", "ждали", "скромн",
            // hy
            " չ", "չէր", "ոչ ", "դանդաղ", "աղմուկ", "աղմկոտ", "կեղտ", "փոշի", "հեռու", "անհարմար", "ճռռ", "ցավ",
            "սարսափելի", "փոքր", "նեղվածք", "անջատվ", "շոգ", "հին", "միայն", "սպասեցինք", "համեստ", "փափուկ");

    static {
        KEYWORDS.put(HonestyAspect.NOISE, List.of("quiet", "noise", "noisy", "loud", "peaceful", "music", "traffic", "club", "trucks",
                "тих", "тиш", "шум", "музык", "спокойн", "выспат", "грузовик", "ремонт",
                "հանգիստ", "լռություն", "աղմ", "երաժշտ", "քնել", "բեռնատար", "խաղաղ", "վերանորոգ"));
        KEYWORDS.put(HonestyAspect.CLEANLINESS, List.of("clean", "spotless", "dirty", "dust", "hair", "tidy", "mold",
                "чист", "грязн", "пыль", "плесен", "уборк", "մաքուր", "մաքր", "կեղտ", "փոշի", "կոկիկ", "մազ"));
        KEYWORDS.put(HonestyAspect.WIFI, List.of("wi-fi", "wifi", "internet", "интернет", "вайфай", "ինտերնետ"));
        KEYWORDS.put(HonestyAspect.LOCATION, List.of("minute", "walk", "centre", "center", "square", "metro", "far ", "taxi", "location",
                "минут", "метро", "центр", "далеко", "такси", "расположен", "րոպե", "մետրո", "կենտրոն", "հեռու", "տաքսի", "դիրք"));
        KEYWORDS.put(HonestyAspect.VIEW, List.of("view", "ararat", "вид ", "вид,", "арарат", "տեսարան", "արարատ"));
        KEYWORDS.put(HonestyAspect.HEATING_COOLING, List.of("heating", "air conditioning", "the ac ", "warm", "cool", "heat",
                "кондиционер", "отоплен", "тёпл", "тепл", "жарко", "бойлер", "обогрев", "օդորակիչ", "տաք", "ջեռուց", "շոգ"));
        KEYWORDS.put(HonestyAspect.PARKING, List.of("park", "парков", "կայան"));
        KEYWORDS.put(HonestyAspect.KITCHEN_EQUIPMENT, List.of("kitchen", "cook", "кухн", "խոհանոց"));
        KEYWORDS.put(HonestyAspect.SPACE_CAPACITY, List.of("bedroom", "bathroom", "spacious", "spacius", "guests", "small", "sofa",
                "спальн", "ванн", "простор", "прастор", "тесно", "маленьк", "ննջասենյակ", "լոգասենյակ", "ընդարձ", "փոքր", "նեղվածք"));
        KEYWORDS.put(HonestyAspect.BEDS_COMFORT, List.of("bed", "mattress", "кроват", "матрас", "մահճակալ", "ներքնակ"));
        KEYWORDS.put(HonestyAspect.HOST_COMMUNICATION, List.of("host", "communication", "responsive", "answer", "replied",
                "хозя", "отвеча", "связ", "отзывчив", "տանտեր", "տանտիր", "պատասխան", "արձագանք", "կապի"));
        KEYWORDS.put(HonestyAspect.PHOTOS_MATCH, List.of("photo", "picture", "фото", "լուսանկար", "նկար"));
        KEYWORDS.put(HonestyAspect.BREAKFAST_FOOD, List.of("breakfast", "завтрак", "նախաճաշ"));
        KEYWORDS.put(HonestyAspect.CHECK_IN, List.of("check-in", "check in", "keys", "заселен", "заселил", "ключ", "ждали",
                "մուտք", "բանալի", "տեղավորվ"));
    }

    private HonestyLexicon() {
    }

    record Review(String text, LocalDate date) {
    }

    static List<HonestyAspect> promises(String description) {
        String text = " " + description.toLowerCase(Locale.ROOT) + " ";
        List<HonestyAspect> found = new ArrayList<>();
        KEYWORDS.forEach((aspect, words) -> {
            if (words.stream().anyMatch(text::contains)) {
                found.add(aspect);
            }
        });
        return found;
    }

    /** Votes of one review: aspect → stance (against wins when sentences disagree). */
    static Map<HonestyAspect, MentionStance> votes(String review) {
        Map<HonestyAspect, MentionStance> votes = new LinkedHashMap<>();
        for (String sentence : review.toLowerCase(Locale.ROOT).split("[.!?։…;\\n]")) {
            String padded = " " + sentence + " ";
            boolean negative = NEGATIVE.stream().anyMatch(padded::contains);
            KEYWORDS.forEach((aspect, words) -> {
                if (words.stream().anyMatch(padded::contains)) {
                    MentionStance stance = negative ? MentionStance.CONTRADICTS : MentionStance.SUPPORTS;
                    votes.merge(aspect, stance, (old, now) -> old == MentionStance.CONTRADICTS ? old : now);
                }
            });
        }
        return votes;
    }

    static HonestyAggregator.Report judge(String description, List<Review> reviews, HonestyAggregator aggregator, LocalDate today) {
        List<HonestyAggregator.Claim> claims = promises(description).stream()
                .map(aspect -> new HonestyAggregator.Claim(aspect, aspect.name(), description))
                .toList();
        List<HonestyAggregator.Mention> mentions = new ArrayList<>();
        for (int i = 0; i < reviews.size(); i++) {
            long reviewId = i + 1L;
            Review review = reviews.get(i);
            votes(review.text()).forEach((aspect, stance) ->
                    mentions.add(new HonestyAggregator.Mention(reviewId, aspect, stance, review.text(), review.date())));
        }
        return aggregator.aggregate(claims, mentions, List.of(), today);
    }
}
