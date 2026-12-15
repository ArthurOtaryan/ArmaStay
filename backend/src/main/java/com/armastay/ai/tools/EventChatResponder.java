package com.armastay.ai.tools;

import com.armastay.ai.intent.SearchIntent;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.QueryLanguage;
import com.armastay.entity.Event;
import com.armastay.events.EventFinder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * "Еду на концерт X, найди жильё рядом": one matching event → rooms around its venue;
 * several → ask which one; none → say so and offer an ordinary search. Never guesses an event.
 */
@Component
public class EventChatResponder {

    private static final int MAX_CHOICES = 5;

    private final EventFinder eventFinder;
    private final DirectSearchFastPath directSearchFastPath;
    private final CityAliasResolver cityAliasResolver;

    public EventChatResponder(EventFinder eventFinder, DirectSearchFastPath directSearchFastPath, CityAliasResolver cityAliasResolver) {
        this.eventFinder = eventFinder;
        this.directSearchFastPath = directSearchFastPath;
        this.cityAliasResolver = cityAliasResolver;
    }

    public Optional<DirectSearchFastPath.FastSearchAnswer> answer(String userText, SearchIntent intent) {
        if (intent == null || intent.eventQuery() == null) {
            return Optional.empty();
        }
        QueryLanguage language = QueryLanguage.detect(userText);
        // checkOut is the departure day: an event that starts on it is not during the stay.
        java.time.LocalDate lastNight = intent.checkIn() == null || intent.checkOut() == null ? intent.checkOut() : intent.checkOut().minusDays(1);
        List<Event> events = eventFinder.search(intent.eventQuery(), intent.city(), intent.checkIn(), lastNight);
        if (events.isEmpty()) {
            return Optional.of(replyOnly(notFound(language, intent.eventQuery())));
        }
        if (events.size() > 1) {
            return Optional.of(replyOnly(chooseOne(language, events)));
        }
        return directSearchFastPath.searchNearEvent(userText, intent, target(events.get(0), language));
    }

    private static final java.util.regex.Pattern EVENT_CUE = java.util.regex.Pattern.compile(
            "концерт|фестивал|спектакл|(?<!\\p{L})матч|concert|festival|(?<!\\p{L})match(?!\\p{L}|e)|համերգ|փառատոն",
            java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE);

    /**
     * The same search without the model ("еду на концерт в Ереване 28 ноября"): an event word, one town and a day.
     * One approved event there on that day → search around it; several → ask which. Anything else is left to the
     * ordinary search, so nothing is guessed. Off together with the concierge.
     */
    public Optional<DirectSearchFastPath.FastSearchAnswer> answerByRules(String userText) {
        if (userText == null || !directSearchFastPath.isConciergeEnabled() || !EVENT_CUE.matcher(userText).find()) {
            return Optional.empty();
        }
        List<String> towns = cityAliasResolver.findAllCanonicalInText(userText);
        var days = directSearchFastPath.datesIn(userText);
        if (towns.size() != 1 || days.isEmpty()) {
            return Optional.empty();
        }
        List<Event> events = eventFinder.search(null, towns.get(0), days.get().checkIn(), days.get().checkOut().minusDays(1));
        if (events.isEmpty()) {
            return Optional.empty();
        }
        if (events.size() > 1) {
            return Optional.of(replyOnly(chooseOne(QueryLanguage.detect(userText), events)));
        }
        return directSearchFastPath.searchNearEvent(userText, directSearchFastPath.rulesFilters(userText),
                target(events.get(0), QueryLanguage.detect(userText)));
    }

    /** Events an answer to "near which event?" names; generic words alone ("концерт") name none, not all of them. */
    public List<Event> eventsNamed(String text) {
        return text == null || EventFinder.hasNoDistinctiveWords(text) ? List.of() : eventFinder.search(text, null, null, null);
    }

    /** "Which of these do you mean?" */
    public String askWhich(QueryLanguage language, List<Event> events) {
        return chooseOne(language, events);
    }

    private static DirectSearchFastPath.EventSearchTarget target(Event event, QueryLanguage language) {
        return new DirectSearchFastPath.EventSearchTarget(
                event.getId(), event.getTitle() + rescheduledNote(event, language), event.getStartsOn(), event.getEndsOn(),
                event.getCity(), event.getVenueName(), event.getSourceUrl());
    }

    private static DirectSearchFastPath.FastSearchAnswer replyOnly(String reply) {
        return new DirectSearchFastPath.FastSearchAnswer(null, null, reply, null);
    }

    static String notFound(QueryLanguage language, String query) {
        return switch (language) {
            case RU -> "Не нашёл событие «" + query + "» среди подтверждённых предстоящих событий. "
                    + "Могу поискать жильё обычным поиском: назовите город и даты.";
            case HY -> "«" + query + "» միջոցառումը չգտա հաստատված առաջիկա միջոցառումների մեջ։ "
                    + "Կարող եմ սովորական որոնում անել․ նշեք քաղաքը և ամսաթվերը։";
            case EN -> "I couldn't find “" + query + "” among confirmed upcoming events. "
                    + "I can run an ordinary search instead: tell me the city and dates.";
        };
    }

    /** Guests see a moved event with its new dates and a note (EVP-1). */
    static String rescheduledNote(Event event, QueryLanguage language) {
        if (event.getStatus() != com.armastay.entity.EventStatus.RESCHEDULED) {
            return "";
        }
        String from = event.getOriginalStartsOn() == null ? "" : " " + event.getOriginalStartsOn();
        return switch (language) {
            case RU -> " (перенесено" + (from.isEmpty() ? "" : " с" + from) + ")";
            case HY -> " (տեղափոխված է" + (from.isEmpty() ? "" : from + "-ից") + ")";
            case EN -> " (rescheduled" + (from.isEmpty() ? "" : " from" + from) + ")";
        };
    }

    private String chooseOne(QueryLanguage language, List<Event> events) {
        StringBuilder reply = new StringBuilder(switch (language) {
            case RU -> "Нашёл несколько подходящих событий. Какое вы имеете в виду?";
            case HY -> "Գտա մի քանի համապատասխան միջոցառում։ Ո՞րը նկատի ունեք։";
            case EN -> "Several events match. Which one do you mean?";
        });
        events.stream().limit(MAX_CHOICES).forEach(event -> reply.append("\n- ").append(event.getTitle())
                .append(", ").append(event.getStartsOn()).append(rescheduledNote(event, language))
                .append(", ").append(cityAliasResolver.displayName(event.getCity(), language))
                .append(event.getVenueName() == null ? "" : ", " + event.getVenueName()));
        reply.append("\n").append(switch (language) {
            case RU -> "Напишите название точнее.";
            case HY -> "Գրեք անունը ավելի ճշգրիտ։";
            case EN -> "Please write the name more precisely.";
        });
        return reply.toString();
    }
}
