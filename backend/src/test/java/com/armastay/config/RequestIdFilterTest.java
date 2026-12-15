package com.armastay.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class RequestIdFilterTest {

    private final RequestIdFilter requestIdFilter = new RequestIdFilter();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void doFilterInternal_generatesRequestIdAndClearsMdc() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        requestIdFilter.doFilter(request, response, filterChain);

        String requestId = response.getHeader(ChatMdcKeys.REQUEST_ID_HEADER);
        assertNotNull(requestId);
        assertFalse(requestId.isBlank());
        assertNull(MDC.get(ChatMdcKeys.REQUEST_ID));
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doFilterInternal_reusesIncomingRequestId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(ChatMdcKeys.REQUEST_ID_HEADER, "fixed-request-id");
        MockHttpServletResponse response = new MockHttpServletResponse();

        requestIdFilter.doFilter(request, response, (ServletRequest req, ServletResponse res) ->
                assertEquals("fixed-request-id", MDC.get(ChatMdcKeys.REQUEST_ID)));

        assertEquals("fixed-request-id", response.getHeader(ChatMdcKeys.REQUEST_ID_HEADER));
        assertNull(MDC.get(ChatMdcKeys.REQUEST_ID));
    }
}
