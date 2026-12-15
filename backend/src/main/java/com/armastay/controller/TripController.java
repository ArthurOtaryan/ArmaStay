package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.trips.TripIntentExtractor;
import com.armastay.trips.TripRequest;
import com.armastay.trips.TripSuggestionService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * "11 days in Armenia, nature and monasteries" (SUG): read the request, suggest trips. Read-only — booking is the
 * route of task 06 (/routes/book) with the variant the guest picks.
 */
@RestController
@RequestMapping("/trips")
public class TripController {

    private final TripIntentExtractor extractor;
    private final TripSuggestionService suggestions;
    private final boolean enabled;

    public TripController(TripIntentExtractor extractor, TripSuggestionService suggestions,
                          @Value("${trips.enabled:true}") boolean enabled) {
        this.extractor = extractor;
        this.suggestions = suggestions;
        this.enabled = enabled;
    }

    public record TextRequest(String text) {
    }

    /** Text → draft request (model or rules). Signed-in only: it may call the model. */
    @PostMapping("/parse")
    public ResponseEntity<Response> parse(@RequestBody(required = false) TextRequest body) {
        ResponseEntity<Response> invalid = checkText(body);
        if (invalid != null) {
            return invalid;
        }
        TripIntentExtractor.TripDraft draft = extractor.extract(body.text());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("request", draft.request());
        data.put("source", draft.source());
        data.put("problems", draft.request().problems(java.time.LocalDate.now()));
        return RouteController.reply(200, "successful", data);
    }

    /** Text → draft → suggestions, in one call (the planner page). Signed-in only, like /parse. */
    @PostMapping("/suggest-text")
    public ResponseEntity<Response> suggestText(@RequestBody(required = false) TextRequest body) {
        ResponseEntity<Response> invalid = checkText(body);
        if (invalid != null) {
            return invalid;
        }
        TripIntentExtractor.TripDraft draft = extractor.extract(body.text());
        return answer(suggestions.suggest(draft.request()));
    }

    /** Fields → suggestions. Public and read-only, like /routes/plan: no model, nothing is held. */
    @PostMapping("/suggest")
    public ResponseEntity<Response> suggest(@RequestBody(required = false) TripRequest request) {
        if (!enabled) {
            return RouteController.reply(404, "Trip suggestions are switched off", null);
        }
        if (request == null) {
            return RouteController.reply(400, "Trip request is required", null);
        }
        return answer(suggestions.suggest(request));
    }

    private ResponseEntity<Response> answer(TripSuggestionService.TripAnswer answer) {
        if (!answer.problems().isEmpty() && !answer.problems().contains("no_trip")) {
            return RouteController.reply(400, "Check the request: " + String.join(", ", answer.problems()), answer);
        }
        return RouteController.reply(200, answer.variants().isEmpty() ? "No trip found" : "successful", answer);
    }

    private ResponseEntity<Response> checkText(TextRequest body) {
        if (!enabled) {
            return RouteController.reply(404, "Trip suggestions are switched off", null);
        }
        if (body == null || body.text() == null || body.text().isBlank()) {
            return RouteController.reply(400, "Describe the trip, e.g. \"11 days from 5 June, nature and monasteries, two of us\"", null);
        }
        if (body.text().length() > 1000) {
            return RouteController.reply(400, "The description is too long (1000 characters at most)", null);
        }
        return null;
    }
}
