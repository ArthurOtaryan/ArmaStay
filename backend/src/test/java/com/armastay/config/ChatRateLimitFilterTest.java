package com.armastay.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChatRateLimitFilterTest {

    private ChatRateLimitProperties properties;
    private ChatRateLimitFilter filter;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        properties = new ChatRateLimitProperties();
        properties.setMaxMessagesPerMinute(1);
        properties.setMaxMessagesPerHour(10);
        filter = new ChatRateLimitFilter(new ChatRateLimiter(), properties, new ObjectMapper());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldNotFilter_getRequests() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/chat/conversations/1/messages");
        assertTrue(filter.shouldNotFilter(request));
    }

    @Test
    void doFilterInternal_returns429OnSecondMessage() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "user@example.com",
                "n/a",
                List.of(new SimpleGrantedAuthority("USER"))
        ));

        MockHttpServletRequest first = postMessage();
        MockHttpServletResponse firstResponse = new MockHttpServletResponse();
        filter.doFilter(first, firstResponse, new MockFilterChain());
        assertEquals(200, firstResponse.getStatus());

        MockHttpServletRequest second = postMessage();
        MockHttpServletResponse secondResponse = new MockHttpServletResponse();
        filter.doFilter(second, secondResponse, new MockFilterChain());

        assertEquals(429, secondResponse.getStatus());
        assertNotNull(secondResponse.getHeader("Retry-After"));
        assertTrue(secondResponse.getContentAsString().contains("Too many chat messages"));
    }

    private MockHttpServletRequest postMessage() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/chat/conversations/10/messages");
        request.setServletPath("/chat/conversations/10/messages");
        request.setRequestURI("/chat/conversations/10/messages");
        return request;
    }
}
