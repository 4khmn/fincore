package com.fincore.gateway.filter;

import com.fincore.gateway.security.ApiErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

/**
 * Gateway-фильтр, который возвращает единый JSON-ответ 404 для путей,
 * которые не подходят ни под один маршрут сервиса (напр. /api/v2/....).
 * <p>
 * Работает до маршрутизации Spring Cloud Gateway, поэтому неиспользуемые
 * пути отсекаются на шлюзе и никогда не доходят до бэкенд-сервисов.
 * <p>
 * Пути вне под {@code /api/**} (actuator, swagger, favicon и т.п.) пропускаются
 * дальше без изменений.
 * <p>
 * Обратите внимание: {@code spring.cloud.gateway.routes} в application.yml и
 * этот список префиксов нужно поддерживать в актуальном состоянии вместе.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GatewayRouteNotFoundFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(GatewayRouteNotFoundFilter.class);

    // Keep in sync with spring.cloud.gateway.routes predicates in application.yml
    private static final List<String> SERVICE_PATH_PREFIXES = List.of(
            "/api/v1/auth",
            "/api/v1/profiles",
            "/api/v1/avatars",
            "/api/v1/accounts",
            "/api/v1/transfers",
            "/api/v1/operations",
            "/api/v1/schedules"
    );

    private final ObjectMapper objectMapper;

    public GatewayRouteNotFoundFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String path = request.getRequestURI();

        // Не-API пути (actuator, swagger, favicon и т.п.) не трогаем
        if (!path.startsWith("/api/")) {
            filterChain.doFilter(request, response);
            return;
        }

        boolean matchesKnownService = SERVICE_PATH_PREFIXES.stream()
                .anyMatch(prefix -> path.equals(prefix) || path.startsWith(prefix + "/"));

        if (!matchesKnownService) {
            log.warn("No route found for path: {} {}", request.getMethod(), path);
            writeNotFound(response, path);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private void writeNotFound(HttpServletResponse response, String path) throws IOException {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        response.setContentType(APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        ApiErrorResponse errorResponse = new ApiErrorResponse(
                404,
                "Not Found",
                "The requested path was not found: " + path,
                path,
                LocalDateTime.now()
        );

        objectMapper.writeValue(response.getOutputStream(), errorResponse);
    }
}
