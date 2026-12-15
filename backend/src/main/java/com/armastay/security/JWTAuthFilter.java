package com.armastay.security;


import com.armastay.service.CustomUserDetailsService;
import com.armastay.utils.JWTUtils;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import com.armastay.config.ChatMdcKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.armastay.utils.LogPrivacy;
import org.slf4j.MDC;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.io.IOException;
import java.util.Collection;
import java.util.List;

@Component
public class JWTAuthFilter extends OncePerRequestFilter {

    private static final Logger logger = LoggerFactory.getLogger(JWTAuthFilter.class);

    private static final List<String> PUBLIC_PATHS = List.of(
        "/auth/",
        "/rooms/all",
        "/rooms/types",
        "/rooms/cities",
        "/rooms/geo-catalog",
        "/rooms/search",
        "/rooms/room-by-id/",
        "/rooms/all-available-rooms",
        "/rooms/available-rooms-by-date-and-type",
        "/bookings/get-by-confirmation-code/",
        "/reviews/room/",
        "/api/stripe/webhook"
    );

    @Autowired
    private JWTUtils jwtUtils;
    @Autowired
    private CustomUserDetailsService customUserDetailsService;

    boolean isPublicPath(String path) {
        return PUBLIC_PATHS.stream().anyMatch(path::contains);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull FilterChain filterChain) throws ServletException, IOException {
        final String authHeader = request.getHeader("Authorization");
        final String jwtToken;
        final String userEmail;
        final String requestPath = request.getRequestURI();

        String bearer = null;
        if (authHeader == null || authHeader.isBlank()) {
            String cookieToken = AuthCookie.read(request);
            if (cookieToken == null) {
                if (!isPublicPath(requestPath)) {
                    logger.warn("No Authorization header or session cookie for protected path: {}", requestPath);
                }
                filterChain.doFilter(request, response);
                return;
            }
            if (!AuthCookie.csrfSafe(request)) {
                logger.warn("Session cookie without {} header ignored for {} {}", AuthCookie.CSRF_HEADER, request.getMethod(), requestPath);
                filterChain.doFilter(request, response);
                return;
            }
            bearer = cookieToken;
        } else if (!authHeader.startsWith("Bearer ")) {
            logger.warn("Invalid Authorization header format for path: {}", requestPath);
            filterChain.doFilter(request, response);
            return;
        } else {
            bearer = authHeader.substring(7);
        }

        try {
            jwtToken = bearer;
            if (jwtToken.isBlank()) {
                logger.warn("Empty JWT token received for path: {}", requestPath);
                filterChain.doFilter(request, response);
                return;
            }
            
            userEmail = jwtUtils.extractUsername(jwtToken);
            if (userEmail == null || userEmail.isBlank()) {
                logger.warn("Failed to extract username from JWT token for path: {}", requestPath);
                filterChain.doFilter(request, response);
                return;
            }

            if (SecurityContextHolder.getContext().getAuthentication() == null) {
                UserDetails userDetails = customUserDetailsService.loadUserByUsername(userEmail);
                Collection<? extends GrantedAuthority> grantedAuthorities = jwtUtils.isValidToken(jwtToken, userDetails)
                        ? sessionAuthorities(jwtToken, userDetails)
                        : null;
                if (grantedAuthorities != null && !rolesFitAccount(grantedAuthorities, userDetails)) {
                    logger.warn("JWT role no longer fits account for user: {}", LogPrivacy.maskEmail(userDetails.getUsername()));
                    grantedAuthorities = null;
                }
                if (grantedAuthorities != null) {
                    SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
                    logger.debug("User details loaded: username={}, authorities={}", LogPrivacy.maskEmail(userDetails.getUsername()), grantedAuthorities);

                    UsernamePasswordAuthenticationToken token = new UsernamePasswordAuthenticationToken(
                        userDetails, 
                        null, 
                        grantedAuthorities
                    );
                    
                    token.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    securityContext.setAuthentication(token);
                    SecurityContextHolder.setContext(securityContext);
                    MDC.put(ChatMdcKeys.USER_ID, LogPrivacy.maskEmail(userEmail));
                    logger.debug("Authentication successful for user: {} with authorities: {}", LogPrivacy.maskEmail(userDetails.getUsername()), grantedAuthorities);
                } else {
                    logger.warn("Invalid JWT token for user: {} and path: {}", LogPrivacy.maskEmail(userDetails.getUsername()), requestPath);
                }
            }
        } catch (Exception e) {
            logger.error("Error processing JWT token for path {}: {}", requestPath, e.getMessage());
        }

        filterChain.doFilter(request, response);
    }

    private static boolean rolesFitAccount(Collection<? extends GrantedAuthority> sessionAuthorities, UserDetails userDetails) {
        String accountRole = userDetails.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .findFirst()
                .orElse(null);
        return !sessionAuthorities.isEmpty() && sessionAuthorities.stream()
                .allMatch(granted -> UserRoles.isSessionRoleAllowed(accountRole, granted.getAuthority()));
    }

    private Collection<? extends GrantedAuthority> sessionAuthorities(String jwtToken, UserDetails userDetails) {
        try {
            List<String> claimed = jwtUtils.extractAuthorities(jwtToken);
            if (claimed != null && !claimed.isEmpty()) {
                return claimed.stream()
                        .filter(authority -> authority != null && !authority.isBlank())
                        .map(SimpleGrantedAuthority::new)
                        .toList();
            }
        } catch (Exception e) {
            logger.warn("JWT session role missing, using account role: {}", e.getMessage());
        }
        return userDetails.getAuthorities();
    }
}
