package com.armastay.security;

import com.armastay.config.JwtProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Set;

/**
 * The web app's session: the JWT travels in an httpOnly cookie, so page scripts (and any XSS) never see it.
 * SameSite=Strict keeps other sites from sending it; on top of that a cookie-only request that changes
 * something must carry {@link #CSRF_HEADER}, which a foreign page cannot add without a CORS preflight we refuse.
 * API clients may still send "Authorization: Bearer ...", which needs neither.
 */
@Component
public class AuthCookie {

    public static final String NAME = "armastay_session";
    public static final String CSRF_HEADER = "X-Requested-With";
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    private final boolean secure;
    private final Duration maxAge;

    @Autowired
    public AuthCookie(@Value("${auth.cookie.secure:false}") boolean secure, JwtProperties jwtProperties) {
        this(secure, jwtProperties.getExpirationMs());
    }

    public AuthCookie(boolean secure, long maxAgeMs) {
        this.secure = secure;
        this.maxAge = Duration.ofMillis(Math.max(0, maxAgeMs));
    }

    /** Set-Cookie value that starts the session. */
    public String issue(String token) {
        return base(token).maxAge(maxAge).build().toString();
    }

    /** Set-Cookie value that ends the session in the browser. */
    public String clear() {
        return base("").maxAge(Duration.ZERO).build().toString();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path("/");
    }

    public static String read(HttpServletRequest request) {
        Cookie[] cookies = request == null ? null : request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (NAME.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }

    /** A cookie may sign in a reading request; a changing one also needs the app's own header. */
    public static boolean csrfSafe(HttpServletRequest request) {
        if (request == null || request.getMethod() == null) {
            return false;
        }
        if (SAFE_METHODS.contains(request.getMethod().toUpperCase())) {
            return true;
        }
        String header = request.getHeader(CSRF_HEADER);
        return header != null && !header.isBlank();
    }
}
