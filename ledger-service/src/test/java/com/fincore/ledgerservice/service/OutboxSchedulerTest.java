package com.fincore.ledgerservice.service;

import com.fincore.ledgerservice.entity.OutboxEvent;
import com.fincore.ledgerservice.repository.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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

        outboxScheduler.processOutboxEvents();

        verify(kafkaTemplate).send(eq("top-up-events"), eq("acc-123"), eq("{\"test\":\"payload\"}"));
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
