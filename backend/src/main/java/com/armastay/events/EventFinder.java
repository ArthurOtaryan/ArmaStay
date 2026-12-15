package com.armastay.events;

import com.armastay.ai.support.CityAliasResolver;
import com.armastay.entity.Event;
import com.armastay.entity.EventStatus;
import com.armastay.repository.EventRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Finds approved, not yet finished events for the guest side (chat tool and "near event" search).
 * Names are matched word by word across scripts: "концерт Меладзе", "Meladze" and "Մելաձե" all reach "Meladze".
 */
@Component
public class EventFinder {

    /** Words that describe the kind of event, not which one. */
    private static final Set<String> GENERIC = Set.of(
            "концерт", "концерта", "концерте", "фестиваль", "фестиваля", "фестивале", "матч", "матча", "шоу",
            "выступление", "event", "concert", "festival", "match", "show", "the", "live", "tour",
            "համերգ", "համերգը", "համերգին", "փառատոն", "փառատոնին", "խաղ", "демо", "demo",
            "and", "for", "with", "для", "или", "еду", "going");

    private static final Map<Character, String> RU = Map.ofEntries(
            Map.entry('а', "a"), Map.entry('б', "b"), Map.entry('в', "v"), Map.entry('г', "g"), Map.entry('д', "d"),
            Map.entry('е', "e"), Map.entry('ж', "zh"), Map.entry('з', "z"), Map.entry('и', "i"), Map.entry('й', "y"),
            Map.entry('к', "k"), Map.entry('л', "l"), Map.entry('м', "m"), Map.entry('н', "n"), Map.entry('о', "o"),
            Map.entry('п', "p"), Map.entry('р', "r"), Map.entry('с', "s"), Map.entry('т', "t"), Map.entry('у', "u"),
            Map.entry('ф', "f"), Map.entry('х', "kh"), Map.entry('ц', "ts"), Map.entry('ч', "ch"), Map.entry('ш', "sh"),
            Map.entry('щ', "sh"), Map.entry('ы', "y"), Map.entry('э', "e"), Map.entry('ю', "yu"), Map.entry('я', "ya"),
            Map.entry('ь', ""), Map.entry('ъ', ""));

    private static final Map<Character, String> HY = Map.ofEntries(
            Map.entry('ա', "a"), Map.entry('բ', "b"), Map.entry('գ', "g"), Map.entry('դ', "d"), Map.entry('ե', "e"),
            Map.entry('զ', "z"), Map.entry('է', "e"), Map.entry('ը', "y"), Map.entry('թ', "t"), Map.entry('ժ', "zh"),
            Map.entry('ի', "i"), Map.entry('լ', "l"), Map.entry('խ', "kh"), Map.entry('ծ', "ts"), Map.entry('կ', "k"),
            Map.entry('հ', "h"), Map.entry('ձ', "dz"), Map.entry('ղ', "gh"), Map.entry('ճ', "ch"), Map.entry('մ', "m"),
            Map.entry('յ', "y"), Map.entry('ն', "n"), Map.entry('շ', "sh"), Map.entry('ո', "o"), Map.entry('չ', "ch"),
            Map.entry('պ', "p"), Map.entry('ջ', "j"), Map.entry('ռ', "r"), Map.entry('ս', "s"), Map.entry('վ', "v"),
            Map.entry('տ', "t"), Map.entry('ր', "r"), Map.entry('ց', "ts"), Map.entry('ւ', "v"), Map.entry('փ', "p"),
            Map.entry('ք', "k"), Map.entry('օ', "o"), Map.entry('ֆ', "f"));

    private final EventRepository eventRepository;
    private final CityAliasResolver cityAliasResolver;
    private final Clock clock;

    public EventFinder(EventRepository eventRepository, CityAliasResolver cityAliasResolver, Clock clock) {
        this.eventRepository = eventRepository;
        this.cityAliasResolver = cityAliasResolver;
        this.clock = clock;
    }

    /** An approved event that has not ended, by id. */
    @Transactional(readOnly = true)
    public Optional<Event> approvedUpcoming(Long id) {
        LocalDate today = LocalDate.now(clock);
        return id == null ? Optional.empty() : eventRepository.findById(id)
                .filter(event -> event.getStatus() != null && event.getStatus().isActive())
                .filter(event -> !event.getEndsOn().isBefore(today));
    }

    /**
     * Approved upcoming events that best match {@code query} (all of them when the query is empty),
     * optionally in {@code city} and overlapping [from, to]. Ordered by start date.
     */
    @Transactional(readOnly = true)
    public List<Event> search(String query, String city, LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now(clock);
        String canonicalCity = city == null || city.isBlank() ? null : cityAliasResolver.resolve(city);
        List<Event> candidates = eventRepository
                .findActiveFrom(today).stream()
                .filter(event -> canonicalCity == null || event.getCity().equalsIgnoreCase(canonicalCity))
                .filter(event -> from == null || !event.getEndsOn().isBefore(from))
                .filter(event -> to == null || !event.getStartsOn().isAfter(to))
                .toList();
        List<String> words = queryWords(query);
        if (words.isEmpty()) {
            return candidates;
        }
        int best = 0;
        List<Event> matches = new ArrayList<>();
        for (Event event : candidates) {
            int score = score(words, event);
            if (score > best) {
                best = score;
                matches.clear();
            }
            if (score == best && score > 0) {
                matches.add(event);
            }
        }
        matches.sort(Comparator.comparing(Event::getStartsOn));
        return matches;
    }

    static int score(List<String> queryWords, Event event) {
        Set<String> titleWords = new HashSet<>(words(event.getTitle() + " " + (event.getVenueName() == null ? "" : event.getVenueName())));
        int score = 0;
        for (String word : queryWords) {
            if (titleWords.stream().anyMatch(titleWord -> sameWord(word, titleWord))) {
                score++;
            }
        }
        return score;
    }

    /** Same word up to an inflected ending: "меладзе"/"meladze", "jazz"/"jazzy", "գյումրիի"/"gyumri". */
    private static boolean sameWord(String a, String b) {
        int common = 0;
        while (common < a.length() && common < b.length() && a.charAt(common) == b.charAt(common)) {
            common++;
        }
        int shorter = Math.min(a.length(), b.length());
        return common == shorter ? shorter >= 3 : common >= 4 && common >= shorter - 2;
    }

    /** True when a text has only generic words ("концерт"): a search by it would return every event. */
    public static boolean hasNoDistinctiveWords(String text) {
        return queryWords(text).isEmpty();
    }

    static List<String> queryWords(String query) {
        return words(query).stream().filter(word -> !GenericWords.LATIN.contains(word)).distinct().toList();
    }

    /** GENERIC in the same transliterated form as query words; a holder so the maps above exist first. */
    private static final class GenericWords {
        static final Set<String> LATIN = Set.copyOf(words(String.join(" ", GENERIC)));
    }

    /** Lower-case Latin words of length 3+, with Russian and Armenian transliterated. */
    static List<String> words(String text) {
        if (text == null) {
            return List.of();
        }
        String lower = text.toLowerCase(Locale.ROOT).replace('ё', 'е').replace("եւ", "և").replace("և", "ev").replace("ու", "u");
        StringBuilder latin = new StringBuilder();
        for (char ch : lower.toCharArray()) {
            String mapped = RU.getOrDefault(ch, HY.get(ch));
            latin.append(mapped != null ? mapped : Character.isLetterOrDigit(ch) ? String.valueOf(ch) : " ");
        }
        List<String> words = new ArrayList<>();
        for (String word : latin.toString().split("\\s+")) {
            if (word.length() >= 3) {
                words.add(word);
            }
        }
        return words;
    }
}
