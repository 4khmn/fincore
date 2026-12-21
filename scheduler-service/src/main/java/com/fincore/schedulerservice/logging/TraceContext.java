package com.fincore.schedulerservice.logging;

import java.util.UUID;
import org.slf4j.MDC;

public final class TraceContext {

    public static final String TRACE_ID_HEADER = "X-Trace-Id";
    public static final String SPAN_ID_HEADER = "X-Span-Id";
    public static final String MDC_TRACE_ID = "traceId";
    public static final String MDC_SPAN_ID = "spanId";

    private TraceContext() {
    }

    public static String generateTraceId() {
        return UUID.randomUUID().toString();
    }

    public static String generateSpanId() {
        return UUID.randomUUID().toString();
    }

    public static void putTraceId(String traceId) {
        if (traceId != null && !traceId.isBlank()) {
            MDC.put(MDC_TRACE_ID, traceId);
        }
    }

    public static void putSpanId(String spanId) {
        if (spanId != null && !spanId.isBlank()) {
            MDC.put(MDC_SPAN_ID, spanId);
        }
    }

    public static String getTraceId() {
        return MDC.get(MDC_TRACE_ID);
    }

    public static String getSpanId() {
        return MDC.get(MDC_SPAN_ID);
    }

    public static void ensureTraceId() {
        if (MDC.get(MDC_TRACE_ID) == null) {
            MDC.put(MDC_TRACE_ID, generateTraceId());
        }
    }

    public static void ensureSpanId() {
        if (MDC.get(MDC_SPAN_ID) == null) {
            MDC.put(MDC_SPAN_ID, generateSpanId());
        }
    }

    public static void clear() {
        MDC.clear();
    }
}
