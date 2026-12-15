package com.armastay.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.dto.Response;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

@Component
public class ChatRateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ChatRateLimitFilter.class);
    private static final Pattern CHAT_MESSAGE_PATH = Pattern.compile(".*/chat/conversations/\\d+/messages/?$");

    private final ChatRateLimiter chatRateLimiter;
    private final ChatRateLimitProperties chatRateLimitProperties;
    private final ObjectMapper objectMapper;

    public ChatRateLimitFilter(
            ChatRateLimiter chatRateLimiter,
            ChatRateLimitProperties chatRateLimitProperties,
            ObjectMapper objectMapper
    ) {
        this.chatRateLimiter = chatRateLimiter;
        this.chatRateLimitProperties = chatRateLimitProperties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!chatRateLimitProperties.isMessageRateLimitEnabled()) {
            return true;
        }
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        return path == null || !CHAT_MESSAGE_PATH.matcher(path).matches();
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String key = resolveRateLimitKey(request);
        ChatRateLimiter.RateLimitDecision decision = chatRateLimiter.tryAcquire(key, chatRateLimitProperties);

        if (!decision.isAllowed()) {
            log.warn("Chat rate limit exceeded: requestId={}, userId={}, key={}, retryAfterSeconds={}",
                    MDC.get(ChatMdcKeys.REQUEST_ID),
                    MDC.get(ChatMdcKeys.USER_ID),
                    key,
                    decision.getRetryAfterSeconds());
            writeTooManyRequests(response, decision);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private String resolveRateLimitKey(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)
                && authentication.getName() != null
                && !authentication.getName().isBlank()) {
            return "user:" + authentication.getName();
        }
        return "ip:" + resolveClientIp(request);
    }

    private String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        return remoteAddr == null || remoteAddr.isBlank() ? "unknown" : remoteAddr;
    }

    private void writeTooManyRequests(
            HttpServletResponse response,
            ChatRateLimiter.RateLimitDecision decision
    ) throws IOException {
        response.setStatus(429);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader("Retry-After", String.valueOf(decision.getRetryAfterSeconds()));

        Response body = new Response();
        body.setStatusCode(429);
        body.setMessage(decision.getMessage());
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
