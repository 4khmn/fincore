package com.fincore.schedulerservice.scheduler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.schedulerservice.dto.ScheduledTransferCommandDto;
import com.fincore.schedulerservice.entity.OutboxEvent;
import com.fincore.schedulerservice.entity.ScheduledExecution;
import com.fincore.schedulerservice.entity.ScheduledOperation;
import com.fincore.schedulerservice.entity.enums.ExecutionStatus;
import com.fincore.schedulerservice.entity.enums.ScheduleStatus;
import com.fincore.schedulerservice.entity.enums.ScheduleType;
import com.fincore.schedulerservice.logging.TraceContext;
import com.fincore.schedulerservice.repository.OutboxEventRepository;
import com.fincore.schedulerservice.repository.ScheduledExecutionRepository;
import com.fincore.schedulerservice.repository.ScheduledOperationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.quartz.CronExpression;
import org.quartz.Job;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.TimeZone;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledTransferJob implements Job {

    private final ScheduledOperationRepository operationRepository;
    private final ScheduledExecutionRepository executionRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public void execute(JobExecutionContext context) throws JobExecutionException {
        TraceContext.ensureTraceId();
        TraceContext.ensureSpanId();
        try {
            String scheduleIdStr = context.getJobDetail().getJobDataMap().getString("scheduleId");
            if (scheduleIdStr == null) {
                log.error("ScheduledTransferJob: scheduleId is missing in JobDataMap");
                return;
            }

            UUID scheduleId = UUID.fromString(scheduleIdStr);
            Instant fireTimeInstant = context.getScheduledFireTime().toInstant();
            OffsetDateTime scheduledFor = OffsetDateTime.ofInstant(fireTimeInstant, ZoneId.of("UTC"));

            log.info("Quartz job triggered for scheduleId: {}, scheduledFor: {}", scheduleId, scheduledFor);

            ScheduledOperation operation = operationRepository.findById(scheduleId).orElse(null);
            if (operation == null) {
                log.warn("ScheduledOperation not found for id: {}", scheduleId);
                return;
            }

            if (operation.getStatus() != ScheduleStatus.ACTIVE) {
                log.info("ScheduledOperation {} is not ACTIVE (status={}), skipping execution", scheduleId, operation.getStatus());
                return;
            }

            String executionKey = scheduleId + ":" + fireTimeInstant.toEpochMilli();

            if (executionRepository.existsByExecutionKey(executionKey)) {
                log.warn("Execution with key {} already exists, skipping duplicate trigger", executionKey);
                return;
            }

            UUID executionId = UUID.randomUUID();

            ScheduledExecution execution = ScheduledExecution.builder()
                    .id(executionId)
                    .scheduledOperation(operation)
                    .executionKey(executionKey)
                    .status(ExecutionStatus.PROCESSING)
                    .scheduledFor(scheduledFor)
                    .build();
            executionRepository.save(execution);

            try {
                ScheduledTransferCommandDto payload = new ScheduledTransferCommandDto(
                        executionId,
                        executionKey,
                        operation.getId(),
                        operation.getFromAccountId(),
                        operation.getToAccountId(),
                        operation.getAmountMinor(),
                        operation.getCurrency()
                );
                String payloadJson = objectMapper.writeValueAsString(payload);

                OutboxEvent outboxEvent = OutboxEvent.builder()
                        .id(UUID.randomUUID())
                        .aggregateId(executionId)
                        .eventType("ExecuteScheduledTransferCommand")
                        .payload(payloadJson)
                        .traceId(TraceContext.getTraceId())
                        .spanId(TraceContext.getSpanId())
                        .build();
                outboxEventRepository.save(outboxEvent);
                log.info("Created outbox event for executionId: {}, scheduleId: {}, traceId: {}",
                        executionId, scheduleId, TraceContext.getTraceId());

            } catch (Exception e) {
                log.error("Failed to serialize outbox payload for executionId: {}", executionId, e);
                throw new JobExecutionException(e);
            }

            if (operation.getScheduleType() == ScheduleType.RECURRING) {
                try {
                    CronExpression cronExpression = new CronExpression(operation.getCronExpression());
                    cronExpression.setTimeZone(TimeZone.getTimeZone(operation.getTimeZone()));
                    Date nextFire = cronExpression.getNextValidTimeAfter(Date.from(fireTimeInstant));
                    if (nextFire != null) {
                        operation.setNextExecutionAt(OffsetDateTime.ofInstant(nextFire.toInstant(), ZoneId.of(operation.getTimeZone())));
                    } else {
                        operation.setNextExecutionAt(null);
                    }
                } catch (Exception e) {
                    log.error("Failed to calculate next execution time for recurring schedule: {}", scheduleId, e);
                    operation.setNextExecutionAt(null);
                }
                operationRepository.save(operation);
            }
            // Для ONCE статус остаётся ACTIVE до получения результата от Transfer Service,
            // который обновит его на COMPLETED или FAILED через ScheduledTransferResultConsumer.

            log.info("Successfully processed trigger for scheduleId: {}, executionId: {}", scheduleId, executionId);
        } finally {
            TraceContext.clear();
        }
    }
}
