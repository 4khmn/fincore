package com.fincore.schedulerservice.logging;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.header.Headers;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

public final class KafkaTraceUtils {

    private KafkaTraceUtils() {
    }

    public static <T> CompletableFuture<SendResult<String, T>> sendWithTrace(
            KafkaTemplate<String, T> template, String topic, String key, T value) {
        ProducerRecord<String, T> record = new ProducerRecord<>(topic, key, value);
        Headers headers = record.headers();
        String traceId = TraceContext.getTraceId();
        String spanId = TraceContext.getSpanId();
        if (traceId != null) {
            headers.add(new RecordHeader("X-Trace-Id", traceId.getBytes(StandardCharsets.UTF_8)));
        }
        if (spanId != null) {
            headers.add(new RecordHeader("X-Span-Id", spanId.getBytes(StandardCharsets.UTF_8)));
        }
        return template.send(record);
    }

    public static void fromKafkaHeaders(Headers headers) {
        String traceId = lastHeader(headers, "X-Trace-Id");
        String spanId = lastHeader(headers, "X-Span-Id");
        TraceContext.putTraceId(traceId);
        TraceContext.putSpanId(spanId);
    }

    private static String lastHeader(Headers headers, String name) {
        if (headers == null) {
            return null;
        }
        Header header = headers.lastHeader(name);
        return header != null ? new String(header.value(), StandardCharsets.UTF_8) : null;
    }
}
