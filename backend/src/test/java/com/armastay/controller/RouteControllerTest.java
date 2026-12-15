package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.routes.RouteIntentExtractor;
import com.armastay.routes.RouteRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RouteControllerTest {

    private final RouteIntentExtractor extractor = mock(RouteIntentExtractor.class);

    @Test
    void parseReturnsTheDraftAndQuestions() {
        RouteRequest request = new RouteRequest(LocalDate.of(2027, 5, 10), 3, 0,
                List.of(new RouteRequest.Leg("Yerevan", 2), new RouteRequest.Leg("Dilijan", 2)), null, null);
        when(extractor.extract(anyString()))
                .thenReturn(Optional.of(new RouteIntentExtractor.RouteDraft(request, List.of(), "RU")));
        ResponseEntity<Response> reply = new RouteController(extractor, null, true)
                .parse(new RouteController.ParseRequest("Ереван 2, Дилижан 2"));
        assertEquals(200, reply.getStatusCode().value());
        Map<?, ?> data = (Map<?, ?>) reply.getBody().getData();
        assertEquals(request, data.get("request"));
        assertNotNull(data.get("questions"));
    }

    @Test
    void withoutAProviderTheGuestIsAskedToUseTheForm() {
        when(extractor.extract(anyString())).thenReturn(Optional.empty());
        ResponseEntity<Response> reply = new RouteController(extractor, null, true)
                .parse(new RouteController.ParseRequest("Ереван 2, Дилижан 2"));
        assertEquals(503, reply.getStatusCode().value());
        assertEquals("Could not read the route right now — please fill in the form", reply.getBody().getMessage());
    }

    @Test
    void emptyTooLongOrSwitchedOffAreRejectedWithoutCallingTheModel() {
        assertEquals(400, new RouteController(extractor, null, true).parse(new RouteController.ParseRequest(" ")).getStatusCode().value());
        assertEquals(400, new RouteController(extractor, null, true)
                .parse(new RouteController.ParseRequest("x".repeat(1001))).getStatusCode().value());
        assertEquals(404, new RouteController(extractor, null, false)
                .parse(new RouteController.ParseRequest("Ереван 2")).getStatusCode().value());
        verify(extractor, never()).extract(anyString());
    }
}
