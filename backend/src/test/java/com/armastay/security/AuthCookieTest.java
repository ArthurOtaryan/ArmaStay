package com.armastay.security;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthCookieTest {

    private final AuthCookie cookie = new AuthCookie(true, 86_400_000L);

    @Test
    void sessionCookieIsHiddenFromScripts() {
        String header = cookie.issue("abc.def.ghi");
        assertTrue(header.startsWith(AuthCookie.NAME + "=abc.def.ghi"));
        assertTrue(header.contains("HttpOnly"));
        assertTrue(header.contains("Secure"));
        assertTrue(header.contains("SameSite=Strict"));
        assertTrue(header.contains("Max-Age=86400"));
    }

    @Test
    void clearEndsTheCookie() {
        assertTrue(cookie.clear().contains("Max-Age=0"));
    }

    @Test
    void readsOnlyOurCookie() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        assertNull(AuthCookie.read(request));
        request.setCookies(new Cookie("other", "x"), new Cookie(AuthCookie.NAME, "tok"));
        assertEquals("tok", AuthCookie.read(request));
    }

    @Test
    void changingRequestNeedsAppHeader() {
        assertTrue(AuthCookie.csrfSafe(new MockHttpServletRequest("GET", "/bookings")));
        MockHttpServletRequest post = new MockHttpServletRequest("POST", "/bookings/cancel/1");
        assertFalse(AuthCookie.csrfSafe(post));
        post.addHeader(AuthCookie.CSRF_HEADER, "ArmaStay");
        assertTrue(AuthCookie.csrfSafe(post));
    }
}
