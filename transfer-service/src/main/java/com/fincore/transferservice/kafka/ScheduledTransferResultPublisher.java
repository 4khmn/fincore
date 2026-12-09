package com.fincore.transferservice.kafka;

import com.fincore.transferservice.dto.ScheduledTransferResultDto;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledTransferResultPublisher {

    private static final String TOPIC = "transfer.scheduled.results";

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public void publishResult(
            UUID executionId,
            String executionKey,
            UUID scheduleId,
            UUID fromAccountId,
            UUID toAccountId,
            BigDecimal amount,
            String currency,
            String status,
            String reason,
            UUID transferId
    ) {
        ScheduledTransferResultDto dto = new ScheduledTransferResultDto(
                executionId,
                executionKey,
                scheduleId,
                fromAccountId,
                toAccountId,
                amount,
                currency,
                status,
                reason,
                transferId,
                OffsetDateTime.now()
        );

        try {
            String payload = objectMapper.writeValueAsString(dto);
            kafkaTemplate.send(TOPIC, executionKey, payload);
            log.info("Published scheduled transfer result to {}: executionKey={}, status={}, transferId={}",
                    TOPIC, executionKey, status, transferId);
        } catch (Exception e) {
            log.error("Failed to publish scheduled transfer result for executionKey: {}", executionKey, e);
        }
    }
}
