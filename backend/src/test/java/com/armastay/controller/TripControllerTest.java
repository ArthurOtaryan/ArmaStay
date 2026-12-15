package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.trips.TripIntentExtractor;
import com.armastay.trips.TripRequest;
import com.armastay.trips.TripSuggestionService;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TripControllerTest {

    private final TripIntentExtractor extractor = mock(TripIntentExtractor.class);
    private final TripSuggestionService service = mock(TripSuggestionService.class);

    private static TripSuggestionService.TripAnswer answer(List<String> problems) {
        return new TripSuggestionService.TripAnswer(null, problems, List.of(), null, List.of(), "Yerevan", "Yerevan");
    }

    @Test
    void switchedOffAnswers404AndTouchesNothing() {
        TripController controller = new TripController(extractor, service, false);
        assertThat(controller.suggest(new TripRequest(null, 5, 1, 0, null, null, null, null, null, null, null))
                .getStatusCode().value()).isEqualTo(404);
        assertThat(controller.parse(new TripController.TextRequest("11 days")).getStatusCode().value()).isEqualTo(404);
        verifyNoInteractions(extractor, service);
    }

    @Test
    void emptyOrTooLongTextIs400() {
        TripController controller = new TripController(extractor, service, true);
        assertThat(controller.parse(new TripController.TextRequest(" ")).getStatusCode().value()).isEqualTo(400);
        assertThat(controller.suggestText(new TripController.TextRequest("x".repeat(1001))).getStatusCode().value()).isEqualTo(400);
        assertThat(controller.suggest(null).getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void problemsAre400AndNoTripIs200WithAnEmptyList() {
        TripController controller = new TripController(extractor, service, true);
        TripRequest request = new TripRequest(null, 5, 1, 0, null, null, null, null, null, null, null);
        when(service.suggest(any())).thenReturn(answer(List.of("start_date_missing")));
        ResponseEntity<Response> bad = controller.suggest(request);
        assertThat(bad.getStatusCode().value()).isEqualTo(400);
        assertThat(bad.getBody().getMessage()).contains("start_date_missing");
        when(service.suggest(any())).thenReturn(answer(List.of("no_trip")));
        ResponseEntity<Response> none = controller.suggest(request);
        assertThat(none.getStatusCode().value()).isEqualTo(200);
        assertThat(none.getBody().getMessage()).isEqualTo("No trip found");
    }
}
