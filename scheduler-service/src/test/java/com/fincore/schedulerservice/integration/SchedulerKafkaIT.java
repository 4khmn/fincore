package com.fincore.schedulerservice.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.schedulerservice.dto.ScheduledTransferCommandDto;
import com.fincore.schedulerservice.dto.ScheduledTransferResultDto;
import com.fincore.schedulerservice.entity.OutboxEvent;
import com.fincore.schedulerservice.entity.ScheduledExecution;
import com.fincore.schedulerservice.entity.ScheduledOperation;
import com.fincore.schedulerservice.entity.enums.ExecutionStatus;
import com.fincore.schedulerservice.entity.enums.ScheduleStatus;
import com.fincore.schedulerservice.entity.enums.ScheduleType;
import com.fincore.schedulerservice.logging.TraceContext;
import com.fincore.schedulerservice.scheduler.OutboxPublisher;
import com.fincore.schedulerservice.repository.OutboxEventRepository;
import com.fincore.schedulerservice.repository.ScheduledExecutionRepository;
import com.fincore.schedulerservice.repository.ScheduledOperationRepository;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SchedulerKafkaIT extends BaseIT {

    private static final String RESULT_TOPIC = "transfer.scheduled.results";
    private static final String COMMAND_TOPIC = "scheduler.transfer.commands";

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ScheduledOperationRepository operationRepository;

    @Autowired
    private ScheduledExecutionRepository executionRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private OutboxPublisher outboxPublisher;

    @Test
    void transferResult_shouldBeConsumedAndUpdateExecution() throws Exception {
        ScheduledOperation operation = createActiveSchedule();
        UUID executionId = UUID.randomUUID();
        String executionKey = "exec-" + UUID.randomUUID();
        executionRepository.save(ScheduledExecution.builder()
                .id(executionId)
                .scheduledOperation(operation)
                .executionKey(executionKey)
                .status(ExecutionStatus.PROCESSING)
                .scheduledFor(OffsetDateTime.now())
                .build());

        UUID transferId = UUID.randomUUID();
        ScheduledTransferResultDto result = new ScheduledTransferResultDto(
                executionId,
                executionKey,
                operation.getId(),
                operation.getFromAccountId(),
                operation.getToAccountId(),
                BigDecimal.valueOf(100.00),
                "RUB",
                "COMPLETED",
                null,
                transferId,
                OffsetDateTime.now()
        );

        sendKafkaMessage(RESULT_TOPIC, executionKey, objectMapper.writeValueAsString(result));

        await().atMost(30, TimeUnit.SECONDS).untilAsserted(() -> {
            ScheduledExecution updatedExecution = executionRepository.findByExecutionKey(executionKey).orElseThrow();
            assertThat(updatedExecution.getStatus()).isEqualTo(ExecutionStatus.COMPLETED);
            assertThat(updatedExecution.getTransferId()).isEqualTo(transferId);
            assertThat(updatedExecution.getExecutedAt()).isNotNull();

            ScheduledOperation updatedOperation = operationRepository.findById(operation.getId()).orElseThrow();
            assertThat(updatedOperation.getStatus()).isEqualTo(ScheduleStatus.COMPLETED);
            assertThat(updatedOperation.getNextExecutionAt()).isNull();
        });
    }

    @Test
    void outboxPublisher_shouldPublishCommandToKafka() throws Exception {
        UUID executionId = UUID.randomUUID();
        UUID scheduleId = UUID.randomUUID();
        UUID fromAccountId = UUID.randomUUID();
        UUID toAccountId = UUID.randomUUID();
        String executionKey = "exec-" + UUID.randomUUID();

        ScheduledTransferCommandDto command = new ScheduledTransferCommandDto(
                executionId,
                executionKey,
                scheduleId,
                fromAccountId,
                toAccountId,
                10_000L,
                "RUB"
        );
        String traceId = "scheduler-trace-id";
        String spanId = "scheduler-span-id";
        OutboxEvent event = outboxEventRepository.save(OutboxEvent.builder()
                .id(UUID.randomUUID())
                .aggregateId(executionId)
                .eventType("ExecuteScheduledTransferCommand")
                .payload(objectMapper.writeValueAsString(command))
                .traceId(traceId)
                .spanId(spanId)
                .build());

        TraceContext.putTraceId("publisher-trace-id");
        TraceContext.putSpanId("publisher-span-id");
        try {
            outboxPublisher.publishEvents();
        } finally {
            TraceContext.clear();
        }

        try (KafkaConsumer<String, String> consumer = createKafkaConsumer()) {
            consumer.subscribe(List.of(COMMAND_TOPIC));
            ConsumerRecord<String, String> record = awaitKafkaRecord(consumer, executionId.toString());

            JsonNode body = objectMapper.readTree(record.value());
            assertThat(body.path("executionId").asText()).isEqualTo(executionId.toString());
            assertThat(body.path("executionKey").asText()).isEqualTo(executionKey);
            assertThat(body.path("scheduleId").asText()).isEqualTo(scheduleId.toString());
            assertThat(body.path("fromAccountId").asText()).isEqualTo(fromAccountId.toString());
            assertThat(body.path("toAccountId").asText()).isEqualTo(toAccountId.toString());
            assertThat(body.path("amountMinor").asLong()).isEqualTo(10_000L);
            assertThat(body.path("currency").asText()).isEqualTo("RUB");
            assertTraceHeaders(record, traceId, spanId);
        }

        assertThat(outboxEventRepository.findById(event.getId()).orElseThrow().getPublishedAt()).isNotNull();
    }

    private ScheduledOperation createActiveSchedule() {
        ScheduledOperation operation = ScheduledOperation.builder()
                .id(UUID.randomUUID())
                .ownerUserId(UUID.randomUUID())
                .fromAccountId(UUID.randomUUID())
                .toAccountId(UUID.randomUUID())
                .amountMinor(10_000L)
                .currency("RUB")
                .scheduleType(ScheduleType.ONCE)
                .executeAt(OffsetDateTime.now().plusHours(1))
                .timeZone("UTC")
                .status(ScheduleStatus.ACTIVE)
                .nextExecutionAt(OffsetDateTime.now().plusMinutes(5))
                .build();
        return operationRepository.save(operation);
    }
}
