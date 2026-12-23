package com.fincore.gateway.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

public class TraceIdFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(TraceIdFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String traceId = request.getHeader(TraceContext.TRACE_ID_HEADER);
        if (traceId == null || traceId.isBlank()) {
            traceId = TraceContext.generateTraceId();
        }
        String spanId = request.getHeader(TraceContext.SPAN_ID_HEADER);
        if (spanId == null || spanId.isBlank()) {
            spanId = TraceContext.generateSpanId();
        }

        TraceContext.putTraceId(traceId);
        TraceContext.putSpanId(spanId);
        response.setHeader(TraceContext.TRACE_ID_HEADER, traceId);
        response.setHeader(TraceContext.SPAN_ID_HEADER, spanId);

        log.info("{} {} - Request received, traceId: {}, spanId: {}",
                request.getMethod(), request.getRequestURI(), traceId, spanId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            log.info("{} {} - Request completed with status: {}, traceId: {}, spanId: {}",
                    request.getMethod(), request.getRequestURI(), response.getStatus(), traceId, spanId);
            TraceContext.clear();
        }
    }
}
