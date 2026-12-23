package com.fincore.schedulerservice.kafka;

import com.fincore.schedulerservice.dto.ScheduledTransferResultDto;
import com.fincore.schedulerservice.entity.ScheduledExecution;
import com.fincore.schedulerservice.entity.ScheduledOperation;
import com.fincore.schedulerservice.entity.enums.ExecutionStatus;
import com.fincore.schedulerservice.entity.enums.ScheduleStatus;
import com.fincore.schedulerservice.entity.enums.ScheduleType;
import com.fincore.schedulerservice.logging.TraceContext;
import com.fincore.schedulerservice.repository.ScheduledExecutionRepository;
import com.fincore.schedulerservice.repository.ScheduledOperationRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledTransferResultConsumer {

    private static final String TOPIC = "transfer.scheduled.results";

    private final ScheduledExecutionRepository executionRepository;
    private final ScheduledOperationRepository operationRepository;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = TOPIC, groupId = "scheduler-service-group")
    @Transactional
    public void consumeTransferResult(ConsumerRecord<String, String> record) {
        String message = record.value();
        log.info("Received Kafka message from topic: {}, partition: {}, offset: {}, key: {}, traceId: {}, payload: {}",
                record.topic(), record.partition(), record.offset(), record.key(), TraceContext.getTraceId(), message);
        try {
            ScheduledTransferResultDto result = objectMapper.readValue(message, ScheduledTransferResultDto.class);

            String executionKey = result.executionKey();
            ScheduledExecution execution = executionRepository.findByExecutionKey(executionKey)
                    .orElseGet(() -> {
                        log.warn("No scheduled execution found for executionKey: {}", executionKey);
                        return null;
                    });

            if (execution == null) {
                return;
            }

            // Идемпотентность: если выполнение уже в финальном статусе, игнорируем повторное событие
            if (execution.getStatus() == ExecutionStatus.COMPLETED || execution.getStatus() == ExecutionStatus.FAILED) {
                log.info("Execution {} already in final status {}, ignoring duplicate result",
                        executionKey, execution.getStatus());
                return;
            }

            // Обновляем выполнение
            execution.setTransferId(result.transferId());
            execution.setExecutedAt(result.processedAt() != null ? result.processedAt() : OffsetDateTime.now());
            execution.setStatus("COMPLETED".equalsIgnoreCase(result.status())
                    ? ExecutionStatus.COMPLETED : ExecutionStatus.FAILED);
            executionRepository.save(execution);

            ScheduledOperation operation = execution.getScheduledOperation();

            // Для ONCE завершаем расписание; для RECURRING оставляем ACTIVE (следующий запуск по cron)
            if (operation.getScheduleType() == ScheduleType.ONCE) {
                operation.setStatus("COMPLETED".equalsIgnoreCase(result.status())
                        ? ScheduleStatus.COMPLETED : ScheduleStatus.FAILED);
                operation.setNextExecutionAt(null);
                operationRepository.save(operation);
            }

            log.info("Processed transfer result for executionKey={}: status={}, transferId={}, traceId={}",
                    executionKey, execution.getStatus(), result.transferId(), TraceContext.getTraceId());
        } catch (Exception e) {
            log.error("Failed to process transfer result: {}", message, e);
        } finally {
            log.info("Finished processing Kafka message from topic: {}, key: {}, traceId: {}",
                    record.topic(), record.key(), TraceContext.getTraceId());
        }
    }
}
