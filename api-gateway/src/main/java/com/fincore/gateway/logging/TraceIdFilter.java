package com.fincore.gateway.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

public class TraceIdFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(TraceIdFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String incomingTraceId = request.getHeader(TraceContext.TRACE_ID_HEADER);
        String traceId = incomingTraceId == null || incomingTraceId.isBlank()
                ? TraceContext.generateTraceId()
                : incomingTraceId;
        String incomingSpanId = request.getHeader(TraceContext.SPAN_ID_HEADER);
        String spanId = incomingSpanId == null || incomingSpanId.isBlank()
                ? TraceContext.generateSpanId()
                : incomingSpanId;

        TraceContext.putTraceId(traceId);
        TraceContext.putSpanId(spanId);
        response.setHeader(TraceContext.TRACE_ID_HEADER, traceId);
        response.setHeader(TraceContext.SPAN_ID_HEADER, spanId);

        HttpServletRequest tracedRequest = new TraceHeaderRequestWrapper(request, traceId, spanId);
        log.info("{} {} - Request received, traceId: {}, spanId: {}",
                request.getMethod(), request.getRequestURI(), traceId, spanId);
        try {
            filterChain.doFilter(tracedRequest, response);
        } finally {
            log.info("{} {} - Request completed with status: {}, traceId: {}, spanId: {}",
                    request.getMethod(), request.getRequestURI(), response.getStatus(), traceId, spanId);
            TraceContext.clear();
        }
    }

    private static final class TraceHeaderRequestWrapper extends HttpServletRequestWrapper {

        private final String traceId;
        private final String spanId;

        private TraceHeaderRequestWrapper(HttpServletRequest request, String traceId, String spanId) {
            super(request);
            this.traceId = traceId;
            this.spanId = spanId;
        }

        @Override
        public String getHeader(String name) {
            if (TraceContext.TRACE_ID_HEADER.equalsIgnoreCase(name)) {
                return traceId;
            }
            if (TraceContext.SPAN_ID_HEADER.equalsIgnoreCase(name)) {
                return spanId;
            }
            return super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            if (TraceContext.TRACE_ID_HEADER.equalsIgnoreCase(name)) {
                return Collections.enumeration(List.of(traceId));
            }
            if (TraceContext.SPAN_ID_HEADER.equalsIgnoreCase(name)) {
                return Collections.enumeration(List.of(spanId));
            }
            return super.getHeaders(name);
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            Set<String> names = new LinkedHashSet<>(Collections.list(super.getHeaderNames()));
            names.add(TraceContext.TRACE_ID_HEADER);
            names.add(TraceContext.SPAN_ID_HEADER);
            return Collections.enumeration(names);
        }
    }
}
