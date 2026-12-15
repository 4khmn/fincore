package com.fincore.gateway.config;

import com.fincore.gateway.security.ApiErrorResponse;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

/**
 * Servlet filter that applies a Resilience4j rate limit before the Spring
 * Security filter chain, so both authenticated and unauthenticated requests
 * are protected.
 * <p>
 * The rate limit key is resolved from the client IP address only
 * ({@code request.getRemoteAddr()}). {@code X-Forwarded-For} / {@code X-Real-IP}
 * are intentionally ignored so a client cannot spoof its IP to bypass the limit.
 * <p>
 * Fail-open: if the rate limiter throws for any reason, the request is let
 * through rather than blocked.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RateLimiterFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimiterFilter.class);

    private final RateLimiterRegistry registry;
    private final RateLimiterProperties properties;
    private final ObjectMapper objectMapper;

    public RateLimiterFilter(RateLimiterRegistry registry,
                             RateLimiterProperties properties,
                             ObjectMapper objectMapper) {
        this.registry = registry;
        this.properties = properties;
        this.objectMapper = objectMapper;
        log.info("RateLimiterFilter initialized. enabled={}, capacity={}/sec, keyResolver={}",
                properties.isEnabled(), properties.getCapacity(), properties.getKeyResolver());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        if (!properties.isEnabled()) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            String key = resolveKey(request);
            RateLimiter rateLimiter = registry.rateLimiter(key, rateLimiterConfig());

            boolean acquired = rateLimiter.acquirePermission(1);
            log.debug("Rate limit: acquired={} key={} uri={}", acquired, key, request.getRequestURI());

            if (!acquired) {
                log.warn("Rate limit exceeded for key={}, uri={}", key, request.getRequestURI());
                reject(response, request);
                return;
            }
        } catch (Exception ex) {
            // Fail-open: let the request through if rate limiting itself breaks
            log.error("Rate limiter error, letting request through", ex);
        }

        filterChain.doFilter(request, response);
    }

    private RateLimiterConfig rateLimiterConfig() {
        return RateLimiterConfig.custom()
                .limitForPeriod(properties.getCapacity())
                .limitRefreshPeriod(Duration.ofSeconds(1))
                .timeoutDuration(Duration.ZERO)
                .build();
    }

    private String resolveKey(HttpServletRequest request) {
        if ("user".equalsIgnoreCase(properties.getKeyResolver())) {
            String principal = request.getUserPrincipal() != null
                    ? request.getUserPrincipal().getName()
                    : null;
            if (principal != null && !principal.isBlank()) {
                return "user:" + principal;
            }
        }
        String remoteAddr = request.getRemoteAddr();
        return "ip:" + (remoteAddr != null ? remoteAddr : "unknown");
    }

    private void reject(HttpServletResponse response, HttpServletRequest request) throws IOException {
        response.setStatus(429);
        response.setContentType(APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        ApiErrorResponse errorResponse = new ApiErrorResponse(
                429,
                "Too Many Requests",
                "Rate limit exceeded.",
                request.getRequestURI(),
                java.time.LocalDateTime.now()
        );

        objectMapper.writeValue(response.getOutputStream(), errorResponse);
    }
}
