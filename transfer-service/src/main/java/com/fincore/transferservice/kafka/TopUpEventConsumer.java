package com.fincore.transferservice.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.transferservice.dto.TopUpEventDto;
import com.fincore.transferservice.entity.Operation;
import com.fincore.transferservice.entity.enums.OperationStatus;
import com.fincore.transferservice.entity.enums.OperationType;
import com.fincore.transferservice.logging.TraceContext;
import com.fincore.transferservice.repository.OperationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneOffset;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class TopUpEventConsumer {

    private final OperationRepository operationRepository;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = "top-up-events", groupId = "transfer-service-group")
    @Transactional
    public void consumeTopUpEvent(ConsumerRecord<String, String> record) {
        String message = record.value();
        log.info("Received Kafka message from topic: {}, partition: {}, offset: {}, key: {}, traceId: {}, payload: {}",
                record.topic(), record.partition(), record.offset(), record.key(), TraceContext.getTraceId(), message);
        try {
            TopUpEventDto event = objectMapper.readValue(message, TopUpEventDto.class);
            log.info("Received top-up event for transaction: {}, traceId: {}", event.transactionId(), TraceContext.getTraceId());

            if (operationRepository.findByReferenceId(event.transactionId()).isPresent()) {
                log.info("Operation for transaction {} already exists, traceId: {}", event.transactionId(), TraceContext.getTraceId());
                return;
            }

            Operation operation = Operation.builder()
                    .id(UUID.randomUUID())
                    .senderAccountId(null)
                    .receiverAccountId(event.accountId())
                    .operationType(OperationType.TOP_UP)
                    .status(OperationStatus.valueOf(event.status()))
                    .amountMinor(event.amountMinor())
                    .currency(event.currency())
                    .referenceId(event.transactionId())
                    .createdAt(event.createdAt().atOffset(ZoneOffset.UTC))
                    .build();

            operationRepository.save(operation);
            log.info("Successfully saved top-up operation for transaction: {}, traceId: {}",
                    event.transactionId(), TraceContext.getTraceId());
        } catch (Exception e) {
            log.error("Failed to process top-up kafka message: {}", message, e);
        } finally {
            log.info("Finished processing Kafka message from topic: {}, key: {}, traceId: {}",
                    record.topic(), record.key(), TraceContext.getTraceId());
        }
    }
}
