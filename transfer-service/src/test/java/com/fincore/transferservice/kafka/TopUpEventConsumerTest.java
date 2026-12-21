package com.fincore.transferservice.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.transferservice.dto.TopUpEventDto;
import com.fincore.transferservice.entity.Operation;
import com.fincore.transferservice.repository.OperationRepository;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TopUpEventConsumerTest {

    @Mock
    private OperationRepository operationRepository;

    @Mock
    private ObjectMapper objectMapper;

    @InjectMocks
    private TopUpEventConsumer topUpEventConsumer;

    @Test
    void consumeTopUpEvent_Success() throws Exception {
        String jsonMessage = "{\"transactionId\":\"123e4567-e89b-12d3-a456-426614174000\",\"accountId\":\"123e4567-e89b-12d3-a456-426614174001\",\"amountMinor\":1000,\"currency\":\"RUB\",\"status\":\"COMPLETED\",\"createdAt\":\"2026-01-01T00:00:00\"}";

        UUID txId = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
        UUID accId = UUID.fromString("123e4567-e89b-12d3-a456-426614174001");
        TopUpEventDto eventDto = new TopUpEventDto(
                txId,
                accId,
                1000L,
                "RUB",
                "COMPLETED",
                LocalDateTime.parse("2026-01-01T00:00:00")
        );

        when(objectMapper.readValue(jsonMessage, TopUpEventDto.class)).thenReturn(eventDto);
        when(operationRepository.findByReferenceId(txId)).thenReturn(Optional.empty());

        ConsumerRecord<String, String> record = new ConsumerRecord<>("top-up-events", 0, 0, null, jsonMessage);
        topUpEventConsumer.consumeTopUpEvent(record);

        ArgumentCaptor<Operation> operationCaptor = ArgumentCaptor.forClass(Operation.class);
        verify(operationRepository).save(operationCaptor.capture());

        Operation savedOperation = operationCaptor.getValue();
        assertThat(savedOperation).isNotNull();
        assertThat(savedOperation.getReferenceId()).isEqualTo(txId);
        assertThat(savedOperation.getReceiverAccountId()).isEqualTo(accId);
        assertThat(savedOperation.getAmountMinor()).isEqualTo(1000L);
        assertThat(savedOperation.getCurrency()).isEqualTo("RUB");
    }

    @Test
    void consumeTopUpEvent_AlreadyExists_DoesNotSave() throws Exception {
        String jsonMessage = "{\"transactionId\":\"123e4567-e89b-12d3-a456-426614174000\",\"accountId\":\"123e4567-e89b-12d3-a456-426614174001\",\"amountMinor\":1000,\"currency\":\"RUB\",\"status\":\"COMPLETED\",\"createdAt\":\"2026-01-01T00:00:00\"}";

        UUID txId = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
        TopUpEventDto eventDto = new TopUpEventDto(
                txId,
                UUID.randomUUID(),
                1000L,
                "RUB",
                "COMPLETED",
                LocalDateTime.parse("2026-01-01T00:00:00")
        );

        when(objectMapper.readValue(jsonMessage, TopUpEventDto.class)).thenReturn(eventDto);
        when(operationRepository.findByReferenceId(txId)).thenReturn(Optional.of(new Operation()));

        ConsumerRecord<String, String> record = new ConsumerRecord<>("top-up-events", 0, 0, null, jsonMessage);
        topUpEventConsumer.consumeTopUpEvent(record);

        verify(operationRepository, never()).save(any(Operation.class));
    }
}
