package com.fincore.schedulerservice.scheduler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.schedulerservice.dto.ScheduledTransferCommandDto;
import com.fincore.schedulerservice.entity.OutboxEvent;
import com.fincore.schedulerservice.logging.TraceContext;
import com.fincore.schedulerservice.repository.OutboxEventRepository;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Header;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private OutboxPublisher outboxPublisher;

    @Test
    @SuppressWarnings("unchecked")
    void publishEvents_shouldSendStoredEventTraceAndMarkPublished() throws Exception {
        ScheduledTransferCommandDto command = command();
        OutboxEvent event = outboxEvent(command, "event-trace-id", "event-span-id");
        when(outboxEventRepository.findUnpublishedForUpdate()).thenReturn(List.of(event));
        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture((SendResult<String, Object>) mock(SendResult.class)));

        TraceContext.putTraceId("publisher-trace-id");
        TraceContext.putSpanId("publisher-span-id");
        try {
            outboxPublisher.publishEvents();
        } finally {
            TraceContext.clear();
        }

        ArgumentCaptor<ProducerRecord<String, Object>> recordCaptor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(recordCaptor.capture());
        ProducerRecord<String, Object> sent = recordCaptor.getValue();
        assertThat(sent.topic()).isEqualTo("scheduler.transfer.commands");
        assertThat(sent.key()).isEqualTo(command.executionId().toString());
        assertHeader(sent, "X-Trace-Id", "event-trace-id");
        assertHeader(sent, "X-Span-Id", "event-span-id");

        assertThat(event.getPublishedAt()).isNotNull();
        verify(outboxEventRepository).saveAndFlush(event);
    }

    @Test
    @SuppressWarnings("unchecked")
    void publishEvents_shouldUseStoredTraceForEachEvent() throws Exception {
        OutboxEvent first = outboxEvent(command(), "trace-1", "span-1");
        OutboxEvent second = outboxEvent(command(), "trace-2", "span-2");
        when(outboxEventRepository.findUnpublishedForUpdate()).thenReturn(List.of(first, second));
        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture((SendResult<String, Object>) mock(SendResult.class)));

        TraceContext.putTraceId("publisher-trace-id");
        TraceContext.putSpanId("publisher-span-id");
        try {
            outboxPublisher.publishEvents();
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

    private ScheduledTransferCommandDto command() {
        return new ScheduledTransferCommandDto(
                UUID.randomUUID(),
                "exec-key",
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                10_000L,
                "RUB"
        );
    }

    private OutboxEvent outboxEvent(ScheduledTransferCommandDto command, String traceId, String spanId) throws Exception {
        return OutboxEvent.builder()
                .id(UUID.randomUUID())
                .aggregateId(command.executionId())
                .eventType("ExecuteScheduledTransferCommand")
                .payload(objectMapper.writeValueAsString(command))
                .traceId(traceId)
                .spanId(spanId)
                .build();
    }

    private void assertHeader(ProducerRecord<String, Object> record, String name, String expectedValue) {
        Header header = record.headers().lastHeader(name);
        assertThat(header).isNotNull();
        assertThat(new String(header.value(), StandardCharsets.UTF_8)).isEqualTo(expectedValue);
    }
}
