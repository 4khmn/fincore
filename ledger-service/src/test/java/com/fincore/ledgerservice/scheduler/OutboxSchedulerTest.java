package com.fincore.ledgerservice.scheduler;

import com.fincore.ledgerservice.entity.OutboxEvent;
import com.fincore.ledgerservice.logging.TraceContext;
import com.fincore.ledgerservice.repository.OutboxEventRepository;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Header;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxSchedulerTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @InjectMocks
    private OutboxScheduler outboxScheduler;

    @Test
    void processOutboxEvents_shouldSendAndMarkProcessed_whenUnprocessedEventsExist() {
        OutboxEvent event = OutboxEvent.builder()
                .id(UUID.randomUUID())
                .aggregateType("ACCOUNT")
                .aggregateId("acc-123")
                .eventType("TOP_UP")
                .payload("{\"test\":\"payload\"}")
                .traceId("event-trace-id")
                .spanId("event-span-id")
                .processed(false)
                .build();

        when(outboxEventRepository.findByProcessedFalse(any())).thenReturn(List.of(event));

        TraceContext.putTraceId("scheduler-trace-id");
        TraceContext.putSpanId("scheduler-span-id");
        try {
            outboxScheduler.processOutboxEvents();
        } finally {
            TraceContext.clear();
        }

        ArgumentCaptor<ProducerRecord<String, Object>> recordCaptor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(recordCaptor.capture());
        ProducerRecord<String, Object> sent = recordCaptor.getValue();
        assertThat(sent.topic()).isEqualTo("top-up-events");
        assertThat(sent.key()).isEqualTo("acc-123");
        assertThat(sent.value()).isEqualTo("{\"test\":\"payload\"}");
        assertHeader(sent, "X-Trace-Id", "event-trace-id");
        assertHeader(sent, "X-Span-Id", "event-span-id");

        assertThat(event.isProcessed()).isTrue();
        verify(outboxEventRepository).saveAndFlush(event);
    }

    @Test
    void processOutboxEvents_shouldUseStoredTraceForEachEvent() {
        OutboxEvent first = OutboxEvent.builder()
                .id(UUID.randomUUID())
                .aggregateType("ACCOUNT")
                .aggregateId("acc-1")
                .eventType("TOP_UP")
                .payload("{\"test\":1}")
                .traceId("trace-1")
                .spanId("span-1")
                .build();
        OutboxEvent second = OutboxEvent.builder()
                .id(UUID.randomUUID())
                .aggregateType("ACCOUNT")
                .aggregateId("acc-2")
                .eventType("TOP_UP")
                .payload("{\"test\":2}")
                .traceId("trace-2")
                .spanId("span-2")
                .build();

        when(outboxEventRepository.findByProcessedFalse(any())).thenReturn(List.of(first, second));

        TraceContext.putTraceId("scheduler-trace-id");
        TraceContext.putSpanId("scheduler-span-id");
        try {
            outboxScheduler.processOutboxEvents();
        } finally {
            TraceContext.clear();
        }

        ArgumentCaptor<ProducerRecord<String, Object>> recordCaptor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate, times(2)).send(recordCaptor.capture());
        List<ProducerRecord<String, Object>> records = recordCaptor.getAllValues();
        assertHeader(records.get(0), "X-Trace-Id", "trace-1");
        assertHeader(records.get(0), "X-Span-Id", "span-1");
        assertHeader(records.get(1), "X-Trace-Id", "trace-2");
        assertHeader(records.get(1), "X-Span-Id", "span-2");

        verify(outboxEventRepository).saveAndFlush(first);
        verify(outboxEventRepository).saveAndFlush(second);
    }

    @Test
    void processOutboxEvents_shouldFallbackToSchedulerTrace_whenEventHasNoTrace() {
        OutboxEvent event = OutboxEvent.builder()
                .id(UUID.randomUUID())
                .aggregateType("ACCOUNT")
                .aggregateId("acc-legacy")
                .eventType("TOP_UP")
                .payload("{\"test\":\"legacy\"}")
                .build();

        when(outboxEventRepository.findByProcessedFalse(any())).thenReturn(List.of(event));

        TraceContext.putTraceId("scheduler-trace-id");
        TraceContext.putSpanId("scheduler-span-id");
        try {
            outboxScheduler.processOutboxEvents();
        } finally {
            TraceContext.clear();
        }

        ArgumentCaptor<ProducerRecord<String, Object>> recordCaptor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(recordCaptor.capture());
        assertHeader(recordCaptor.getValue(), "X-Trace-Id", "scheduler-trace-id");
        assertHeader(recordCaptor.getValue(), "X-Span-Id", "scheduler-span-id");
    }

    @Test
    void processOutboxEvents_shouldDoNothing_whenNoUnprocessedEvents() {
        when(outboxEventRepository.findByProcessedFalse(any())).thenReturn(List.of());

        outboxScheduler.processOutboxEvents();

        verifyNoInteractions(kafkaTemplate);
        verify(outboxEventRepository, never()).saveAndFlush(any());
    }

    private void assertHeader(ProducerRecord<String, Object> record, String name, String expectedValue) {
        Header header = record.headers().lastHeader(name);
        assertThat(header).isNotNull();
        assertThat(new String(header.value(), StandardCharsets.UTF_8)).isEqualTo(expectedValue);
    }
}
