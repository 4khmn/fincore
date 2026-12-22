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
import org.springframework.data.domain.PageRequest;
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
                .processed(false)
                .build();

        when(outboxEventRepository.findByProcessedFalse(any(PageRequest.of(0, 50).getClass())))
                .thenReturn(List.of(event));

        TraceContext.putTraceId("test-trace-id");
        TraceContext.putSpanId("test-span-id");
        outboxScheduler.processOutboxEvents();
        TraceContext.clear();

        verify(kafkaTemplate).send(any(ProducerRecord.class));
        ArgumentCaptor<ProducerRecord<String, Object>> recordCaptor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(recordCaptor.capture());
        ProducerRecord<String, Object> sent = recordCaptor.getValue();
        assertThat(sent.topic()).isEqualTo("top-up-events");
        assertThat(sent.key()).isEqualTo("acc-123");
        assertThat(sent.value()).isEqualTo("{\"test\":\"payload\"}");
        // traceId и spanId должны распространяться в заголовках Kafka-сообщения
        Header traceHeader = sent.headers().lastHeader("X-Trace-Id");
        Header spanHeader = sent.headers().lastHeader("X-Span-Id");
        assertThat(traceHeader).isNotNull();
        assertThat(spanHeader).isNotNull();
        assertThat(new String(traceHeader.value(), StandardCharsets.UTF_8)).isEqualTo("test-trace-id");
        assertThat(new String(spanHeader.value(), StandardCharsets.UTF_8)).isEqualTo("test-span-id");

        assertThat(event.isProcessed()).isTrue();
        verify(outboxEventRepository).save(event);
    }

    @Test
    void processOutboxEvents_shouldDoNothing_whenNoUnprocessedEvents() {
        when(outboxEventRepository.findByProcessedFalse(any())).thenReturn(List.of());

        outboxScheduler.processOutboxEvents();

        verifyNoInteractions(kafkaTemplate);
        verify(outboxEventRepository, never()).save(any());
    }
}
