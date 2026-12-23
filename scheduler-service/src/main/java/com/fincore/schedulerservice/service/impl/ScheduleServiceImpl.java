package com.fincore.schedulerservice.service.impl;

import com.fincore.schedulerservice.client.LedgerGrpcClient;
import com.fincore.schedulerservice.dto.*;
import com.fincore.schedulerservice.entity.ScheduledOperation;
import com.fincore.schedulerservice.entity.enums.ScheduleStatus;
import com.fincore.schedulerservice.entity.enums.ScheduleType;
import com.fincore.schedulerservice.exception.ScheduleValidationException;
import com.fincore.schedulerservice.exception.SchedulerException;
import com.fincore.schedulerservice.mapper.ExecutionMapper;
import com.fincore.schedulerservice.mapper.ScheduleMapper;
import com.fincore.schedulerservice.scheduler.ScheduledTransferJob;
import com.fincore.schedulerservice.repository.ScheduledExecutionRepository;
import com.fincore.schedulerservice.repository.ScheduledOperationRepository;
import com.fincore.schedulerservice.service.ScheduleService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.quartz.CronScheduleBuilder;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Date;
import java.util.TimeZone;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScheduleServiceImpl implements ScheduleService {

    private final ScheduledOperationRepository operationRepository;
    private final ScheduledExecutionRepository executionRepository;
    private final ScheduleMapper scheduleMapper;
    private final ExecutionMapper executionMapper;
    private final Scheduler quartzScheduler;
    private final LedgerGrpcClient ledgerGrpcClient;

    @Override
    @Transactional
    public ScheduleShortResponseDto createSchedule(ScheduleCreateDto dto, UUID ownerId) {
        log.info("Creating schedule for user: {}, type: {}", ownerId, dto.scheduleType());
        validateCreateDto(dto);

        ledgerGrpcClient.checkAccounts(dto.fromAccountId(), dto.toAccountId(), ownerId, dto.currency());

        ScheduledOperation operation = scheduleMapper.toEntity(dto, ownerId);
        ScheduledOperation saved = operationRepository.save(operation);

        scheduleQuartzJob(saved);

        log.info("Schedule successfully created with id: {}", saved.getId());
        return scheduleMapper.toShortDto(saved);
    }

    private void scheduleQuartzJob(ScheduledOperation operation) {
        try {
            JobDetail jobDetail = JobBuilder.newJob(ScheduledTransferJob.class)
                    .withIdentity("job_" + operation.getId(), "transfer_group")
                    .usingJobData("scheduleId", operation.getId().toString())
                    .storeDurably()
                    .build();

            Trigger trigger;
            if (operation.getScheduleType() == ScheduleType.ONCE) {
                Date executeAtDate = Date.from(operation.getExecuteAt().toInstant());
                trigger = TriggerBuilder.newTrigger()
                        .withIdentity("trigger_" + operation.getId(), "transfer_group")
                        .startAt(executeAtDate)
                        .withSchedule(SimpleScheduleBuilder.simpleSchedule().withMisfireHandlingInstructionFireNow())
                        .build();
            } else {
                trigger = TriggerBuilder.newTrigger()
                        .withIdentity("trigger_" + operation.getId(), "transfer_group")
                        .withSchedule(CronScheduleBuilder.cronSchedule(operation.getCronExpression())
                                .inTimeZone(TimeZone.getTimeZone(operation.getTimeZone()))
                                .withMisfireHandlingInstructionFireAndProceed())
                        .build();
            }

            quartzScheduler.scheduleJob(jobDetail, trigger);
            log.info("Quartz job and trigger scheduled successfully for operation ID: {}", operation.getId());
        } catch (org.quartz.SchedulerException e) {
            log.error("Failed to schedule Quartz job for operation ID: {}", operation.getId());
            throw new SchedulerException("Failed to schedule transfer", e);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ScheduleShortResponseDto> getAllSchedulesByUser(
            UUID ownerId,
            ScheduleStatus status,
            ScheduleType scheduleType,
            Pageable pageable
    ) {
        log.info("Fetching schedules for user: {}, status: {}, type: {}", ownerId, status, scheduleType);

        Page<ScheduledOperation> operations = operationRepository.findAllByFilters(
                ownerId, status, scheduleType, pageable);
        Page<ScheduleShortResponseDto> result = operations.map(scheduleMapper::toShortDto);
        log.info("Successfully fetched {} schedule(s) for user: {}", result.getTotalElements(), ownerId);
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public ScheduleResponseDto getScheduleById(UUID scheduleId, UUID ownerId) {
        log.info("Fetching schedule by id: {} for user: {}", scheduleId, ownerId);
        ScheduledOperation operation = findOperationOrThrow(scheduleId, ownerId);
        log.info("Successfully fetched schedule: {} for user: {}", scheduleId, ownerId);
        return scheduleMapper.toDto(operation);
    }

    @Override
    @Transactional
    public ScheduleResponseDto updateSchedule(UUID scheduleId, UUID ownerId, ScheduleUpdateDto dto) {
        log.info("Updating schedule: {} for user: {}", scheduleId, ownerId);
        ScheduledOperation operation = findOperationOrThrow(scheduleId, ownerId);

        if (operation.getStatus() != ScheduleStatus.ACTIVE) {
            throw new ScheduleValidationException("Only active schedules can be updated");
        }

        if (dto.amount() != null) {
            operation.setAmountMinor(dto.amount().multiply(BigDecimal.valueOf(100)).longValue());
        }

        ScheduledOperation updated = operationRepository.save(operation);
        log.info("Schedule: {} was successfully updated", scheduleId);
        return scheduleMapper.toDto(updated);
    }

    @Override
    @Transactional
    public void cancelSchedule(UUID scheduleId, UUID ownerId) {
        log.info("Cancelling schedule: {} for user: {}", scheduleId, ownerId);
        ScheduledOperation operation = findOperationOrThrow(scheduleId, ownerId);

        operation.setStatus(ScheduleStatus.CANCELLED);
        operation.setNextExecutionAt(null);
        operationRepository.save(operation);

        try {
            quartzScheduler.deleteJob(new JobKey("job_" + scheduleId, "transfer_group"));
            log.info("Quartz job deleted for cancelled schedule: {}", scheduleId);
        } catch (org.quartz.SchedulerException e) {
            log.error("Failed to delete Quartz job for schedule: {}", scheduleId);
        }

        log.info("Schedule: {} was successfully cancelled", scheduleId);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ExecutionResponseDto> getScheduleExecutions(UUID scheduleId, UUID ownerId, Pageable pageable) {
        log.info("Fetching executions for schedule: {} and user: {}", scheduleId, ownerId);
        findOperationOrThrow(scheduleId, ownerId);

        Page<ExecutionResponseDto> result = executionRepository
                .findAllByScheduledOperationId(scheduleId, pageable)
                .map(executionMapper::toDto);
        log.info("Successfully fetched {} execution(s) for schedule: {} and user: {}",
                result.getTotalElements(), scheduleId, ownerId);
        return result;
    }

    private ScheduledOperation findOperationOrThrow(UUID scheduleId, UUID ownerId) {
        return operationRepository.findByIdAndOwnerUserId(scheduleId, ownerId)
                .orElseThrow(() -> new EntityNotFoundException("Schedule not found or access denied"));
    }

    private void validateCreateDto(ScheduleCreateDto dto) {
        if (dto.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ScheduleValidationException("Amount must be greater than zero");
        }
        if (dto.currency() == null || dto.currency().isBlank()) {
            throw new ScheduleValidationException("Currency is required");
        }
        if (dto.fromAccountId().equals(dto.toAccountId())) {
            throw new ScheduleValidationException("Cannot transfer to the same account");
        }
        ScheduleType type;
        try {
            type = ScheduleType.valueOf(dto.scheduleType());
        } catch (IllegalArgumentException e) {
            throw new ScheduleValidationException("Invalid schedule type: " + dto.scheduleType());
        }
        if (type == ScheduleType.ONCE) {
            if (dto.executeAt() == null) {
                throw new ScheduleValidationException("ExecuteAt is required for ONCE schedule");
            }
            if (!dto.executeAt().isAfter(OffsetDateTime.now())) {
                throw new ScheduleValidationException("ExecuteAt must be in the future");
            }
        }
        if (type == ScheduleType.RECURRING) {
            if (dto.cronExpression() == null || dto.cronExpression().isBlank()) {
                throw new ScheduleValidationException("CronExpression is required for RECURRING schedule");
            }
            if (dto.timeZone() == null || dto.timeZone().isBlank()) {
                throw new ScheduleValidationException("TimeZone is required for RECURRING schedule");
            }
        }
    }
}
