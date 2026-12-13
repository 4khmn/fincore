package com.fincore.schedulerservice.service.impl;

import com.fincore.schedulerservice.client.LedgerGrpcClient;
import com.fincore.schedulerservice.dto.ScheduleCreateDto;
import com.fincore.schedulerservice.dto.ScheduleShortResponseDto;
import com.fincore.schedulerservice.entity.ScheduledOperation;
import com.fincore.schedulerservice.entity.enums.ScheduleStatus;
import com.fincore.schedulerservice.entity.enums.ScheduleType;
import com.fincore.schedulerservice.exception.ScheduleValidationException;
import com.fincore.schedulerservice.exception.SchedulerException;
import com.fincore.schedulerservice.mapper.ExecutionMapper;
import com.fincore.schedulerservice.mapper.ScheduleMapper;
import com.fincore.schedulerservice.repository.ScheduledExecutionRepository;
import com.fincore.schedulerservice.repository.ScheduledOperationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.quartz.Scheduler;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ScheduleServiceImplTest {

    private static final UUID OWNER_ID = UUID.randomUUID();
    private static final UUID FROM_ACCOUNT_ID = UUID.randomUUID();
    private static final UUID TO_ACCOUNT_ID = UUID.randomUUID();
    private static final UUID SCHEDULE_ID = UUID.randomUUID();
    private static final OffsetDateTime FUTURE_DATE = OffsetDateTime.now().plusDays(1);

    @Mock
    private ScheduledOperationRepository operationRepository;
    @Mock
    private ScheduledExecutionRepository executionRepository;
    @Mock
    private ScheduleMapper scheduleMapper;
    @Mock
    private ExecutionMapper executionMapper;
    @Mock
    private Scheduler quartzScheduler;
    @Mock
    private LedgerGrpcClient ledgerGrpcClient;

    @InjectMocks
    private ScheduleServiceImpl scheduleService;

    private ScheduleCreateDto onceDto() {
        return new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                ScheduleType.ONCE.name(), "RUB", FUTURE_DATE, null, null
        );
    }

    private ScheduleCreateDto recurringDto() {
        return new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                ScheduleType.RECURRING.name(), "RUB", null, "0 0 12 * * ?", "UTC"
        );
    }

    // ==================== createSchedule ====================

    @Test
    void createSchedule_Once_Success() throws Exception {
        ScheduleCreateDto dto = onceDto();
        ScheduledOperation operation = ScheduledOperation.builder()
                .id(SCHEDULE_ID)
                .ownerUserId(OWNER_ID)
                .fromAccountId(FROM_ACCOUNT_ID)
                .toAccountId(TO_ACCOUNT_ID)
                .amountMinor(10000L)
                .currency("RUB")
                .scheduleType(ScheduleType.ONCE)
                .executeAt(FUTURE_DATE)
                .status(ScheduleStatus.ACTIVE)
                .nextExecutionAt(FUTURE_DATE)
                .build();

        when(scheduleMapper.toEntity(dto, OWNER_ID)).thenReturn(operation);
        when(operationRepository.save(operation)).thenReturn(operation);
        when(scheduleMapper.toShortDto(operation))
                .thenReturn(new ScheduleShortResponseDto(SCHEDULE_ID, "ONCE", "ACTIVE",
                        BigDecimal.valueOf(100.00), "RUB", FUTURE_DATE, null));

        ScheduleShortResponseDto result = scheduleService.createSchedule(dto, OWNER_ID);

        assertThat(result).isNotNull();
        assertThat(result.id()).isEqualTo(SCHEDULE_ID);
        assertThat(result.status()).isEqualTo("ACTIVE");

        verify(ledgerGrpcClient).checkAccounts(FROM_ACCOUNT_ID, TO_ACCOUNT_ID, OWNER_ID, "RUB");
        verify(operationRepository).save(operation);
        verify(quartzScheduler).scheduleJob(any(), any());
    }

    @Test
    void createSchedule_Once_SavesExecuteAtNotCron() throws Exception {
        ScheduleCreateDto dto = onceDto();
        ScheduledOperation operation = ScheduledOperation.builder()
                .id(SCHEDULE_ID)
                .ownerUserId(OWNER_ID)
                .fromAccountId(FROM_ACCOUNT_ID)
                .toAccountId(TO_ACCOUNT_ID)
                .amountMinor(10000L)
                .currency("RUB")
                .scheduleType(ScheduleType.ONCE)
                .executeAt(FUTURE_DATE)
                .cronExpression(null)
                .timeZone("UTC")
                .status(ScheduleStatus.ACTIVE)
                .nextExecutionAt(FUTURE_DATE)
                .build();

        when(scheduleMapper.toEntity(dto, OWNER_ID)).thenReturn(operation);
        when(operationRepository.save(operation)).thenReturn(operation);
        when(scheduleMapper.toShortDto(operation))
                .thenReturn(new ScheduleShortResponseDto(SCHEDULE_ID, "ONCE", "ACTIVE",
                        BigDecimal.valueOf(100.00), "RUB", FUTURE_DATE, null));

        scheduleService.createSchedule(dto, OWNER_ID);

        // For ONCE: executeAt set, cronExpression null
        assertThat(operation.getScheduleType()).isEqualTo(ScheduleType.ONCE);
        assertThat(operation.getExecuteAt()).isEqualTo(FUTURE_DATE);
        assertThat(operation.getCronExpression()).isNull();
        verify(scheduleMapper).toEntity(dto, OWNER_ID);
    }

    @Test
    void createSchedule_Recurring_SavesCronNotExecuteAt() throws Exception {
        ScheduleCreateDto dto = recurringDto();
        ScheduledOperation operation = ScheduledOperation.builder()
                .id(SCHEDULE_ID)
                .ownerUserId(OWNER_ID)
                .fromAccountId(FROM_ACCOUNT_ID)
                .toAccountId(TO_ACCOUNT_ID)
                .amountMinor(10000L)
                .currency("RUB")
                .scheduleType(ScheduleType.RECURRING)
                .executeAt(null)
                .cronExpression("0 0 12 * * ?")
                .timeZone("UTC")
                .status(ScheduleStatus.ACTIVE)
                .nextExecutionAt(FUTURE_DATE)
                .build();

        when(scheduleMapper.toEntity(dto, OWNER_ID)).thenReturn(operation);
        when(operationRepository.save(operation)).thenReturn(operation);
        when(scheduleMapper.toShortDto(operation))
                .thenReturn(new ScheduleShortResponseDto(SCHEDULE_ID, "RECURRING", "ACTIVE",
                        BigDecimal.valueOf(100.00), "RUB", FUTURE_DATE, null));

        scheduleService.createSchedule(dto, OWNER_ID);

        // For RECURRING: cronExpression set, executeAt null
        assertThat(operation.getScheduleType()).isEqualTo(ScheduleType.RECURRING);
        assertThat(operation.getCronExpression()).isEqualTo("0 0 12 * * ?");
        assertThat(operation.getExecuteAt()).isNull();
        assertThat(operation.getTimeZone()).isEqualTo("UTC");
    }

    @Test
    void createSchedule_Recurring_Success() throws Exception {
        ScheduleCreateDto dto = recurringDto();
        ScheduledOperation operation = ScheduledOperation.builder()
                .id(SCHEDULE_ID)
                .ownerUserId(OWNER_ID)
                .cronExpression("0 0 12 * * ?")
                .timeZone("UTC")
                .scheduleType(ScheduleType.RECURRING)
                .status(ScheduleStatus.ACTIVE)
                .build();

        when(scheduleMapper.toEntity(dto, OWNER_ID)).thenReturn(operation);
        when(operationRepository.save(operation)).thenReturn(operation);
        when(scheduleMapper.toShortDto(operation))
                .thenReturn(new ScheduleShortResponseDto(SCHEDULE_ID, "RECURRING", "ACTIVE",
                        BigDecimal.valueOf(100.00), "RUB", FUTURE_DATE, null));

        ScheduleShortResponseDto result = scheduleService.createSchedule(dto, OWNER_ID);

        assertThat(result).isNotNull();
        assertThat(result.scheduleType()).isEqualTo("RECURRING");
        verify(quartzScheduler).scheduleJob(any(), any());
    }

    @Test
    void createSchedule_DifferentCurrencies_ThrowsLedgerClientException() throws Exception {
        ScheduleCreateDto dto = onceDto();
        doThrow(new RuntimeException("Accounts have different currencies"))
                .when(ledgerGrpcClient).checkAccounts(any(), any(), any(), any());

        assertThatThrownBy(() -> scheduleService.createSchedule(dto, OWNER_ID))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("different currencies");

        verify(operationRepository, never()).save(any());
        verify(quartzScheduler, never()).scheduleJob(any(), any());
    }

    @Test
    void createSchedule_TransferToSelf_ThrowsValidationException() {
        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, FROM_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                ScheduleType.ONCE.name(), "RUB", FUTURE_DATE, null, null
        );

        assertThatThrownBy(() -> scheduleService.createSchedule(dto, OWNER_ID))
                .isInstanceOf(ScheduleValidationException.class)
                .hasMessageContaining("Cannot transfer to the same account");

        verifyNoInteractions(ledgerGrpcClient, operationRepository, quartzScheduler);
    }

    @Test
    void createSchedule_AmountZero_ThrowsValidationException() {
        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.ZERO,
                ScheduleType.ONCE.name(), "RUB", FUTURE_DATE, null, null
        );

        assertThatThrownBy(() -> scheduleService.createSchedule(dto, OWNER_ID))
                .isInstanceOf(ScheduleValidationException.class)
                .hasMessageContaining("Amount must be greater than zero");

        verifyNoInteractions(ledgerGrpcClient, operationRepository, quartzScheduler);
    }

    @Test
    void createSchedule_AmountNegative_ThrowsValidationException() {
        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(-50.00),
                ScheduleType.ONCE.name(), "RUB", FUTURE_DATE, null, null
        );

        assertThatThrownBy(() -> scheduleService.createSchedule(dto, OWNER_ID))
                .isInstanceOf(ScheduleValidationException.class)
                .hasMessageContaining("Amount must be greater than zero");

        verifyNoInteractions(ledgerGrpcClient, operationRepository, quartzScheduler);
    }

    @Test
    void createSchedule_CurrencyBlank_ThrowsValidationException() {
        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                ScheduleType.ONCE.name(), "  ", FUTURE_DATE, null, null
        );

        assertThatThrownBy(() -> scheduleService.createSchedule(dto, OWNER_ID))
                .isInstanceOf(ScheduleValidationException.class)
                .hasMessageContaining("Currency is required");

        verifyNoInteractions(ledgerGrpcClient, operationRepository, quartzScheduler);
    }

    @Test
    void createSchedule_CurrencyNull_ThrowsValidationException() {
        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                ScheduleType.ONCE.name(), null, FUTURE_DATE, null, null
        );

        assertThatThrownBy(() -> scheduleService.createSchedule(dto, OWNER_ID))
                .isInstanceOf(ScheduleValidationException.class)
                .hasMessageContaining("Currency is required");

        verifyNoInteractions(ledgerGrpcClient, operationRepository, quartzScheduler);
    }

    @Test
    void createSchedule_Once_ExecuteAtNull_ThrowsValidationException() {
        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                ScheduleType.ONCE.name(), "RUB", null, null, null
        );

        assertThatThrownBy(() -> scheduleService.createSchedule(dto, OWNER_ID))
                .isInstanceOf(ScheduleValidationException.class)
                .hasMessageContaining("ExecuteAt is required for ONCE schedule");

        verifyNoInteractions(ledgerGrpcClient, operationRepository, quartzScheduler);
    }

    @Test
    void createSchedule_Once_ExecuteAtInPast_ThrowsValidationException() {
        OffsetDateTime past = OffsetDateTime.now().minusDays(1);
        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                ScheduleType.ONCE.name(), "RUB", past, null, null
        );

        assertThatThrownBy(() -> scheduleService.createSchedule(dto, OWNER_ID))
                .isInstanceOf(ScheduleValidationException.class)
                .hasMessageContaining("ExecuteAt must be in the future");

        verifyNoInteractions(ledgerGrpcClient, operationRepository, quartzScheduler);
    }

    @Test
    void createSchedule_Once_ExecuteAtExactlyNow_ThrowsValidationException() {
        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                ScheduleType.ONCE.name(), "RUB", OffsetDateTime.now(), null, null
        );

        assertThatThrownBy(() -> scheduleService.createSchedule(dto, OWNER_ID))
                .isInstanceOf(ScheduleValidationException.class)
                .hasMessageContaining("ExecuteAt must be in the future");

        verifyNoInteractions(ledgerGrpcClient, operationRepository, quartzScheduler);
    }

    @Test
    void createSchedule_Recurring_CronExpressionNull_ThrowsValidationException() {
        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                ScheduleType.RECURRING.name(), "RUB", null, null, null
        );

        assertThatThrownBy(() -> scheduleService.createSchedule(dto, OWNER_ID))
                .isInstanceOf(ScheduleValidationException.class)
                .hasMessageContaining("CronExpression is required for RECURRING schedule");

        verifyNoInteractions(ledgerGrpcClient, operationRepository, quartzScheduler);
    }

    @Test
    void createSchedule_Recurring_CronExpressionBlank_ThrowsValidationException() {
        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                ScheduleType.RECURRING.name(), "RUB", null, "   ", null
        );

        assertThatThrownBy(() -> scheduleService.createSchedule(dto, OWNER_ID))
                .isInstanceOf(ScheduleValidationException.class)
                .hasMessageContaining("CronExpression is required for RECURRING schedule");

        verifyNoInteractions(ledgerGrpcClient, operationRepository, quartzScheduler);
    }

    @Test
    void createSchedule_Recurring_TimeZoneNull_ThrowsValidationException() {
        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                ScheduleType.RECURRING.name(), "RUB", null, "0 0 12 * * ?", null
        );

        assertThatThrownBy(() -> scheduleService.createSchedule(dto, OWNER_ID))
                .isInstanceOf(ScheduleValidationException.class)
                .hasMessageContaining("TimeZone is required for RECURRING schedule");

        verifyNoInteractions(ledgerGrpcClient, operationRepository, quartzScheduler);
    }

    @Test
    void createSchedule_Recurring_TimeZoneBlank_ThrowsValidationException() {
        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                ScheduleType.RECURRING.name(), "RUB", null, "0 0 12 * * ?", "   "
        );

        assertThatThrownBy(() -> scheduleService.createSchedule(dto, OWNER_ID))
                .isInstanceOf(ScheduleValidationException.class)
                .hasMessageContaining("TimeZone is required for RECURRING schedule");

        verifyNoInteractions(ledgerGrpcClient, operationRepository, quartzScheduler);
    }

    @Test
    void createSchedule_InvalidScheduleType_ThrowsValidationException() {
        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                "INVALID_TYPE", "RUB", FUTURE_DATE, null, null
        );

        assertThatThrownBy(() -> scheduleService.createSchedule(dto, OWNER_ID))
                .isInstanceOf(ScheduleValidationException.class)
                .hasMessageContaining("Invalid schedule type");

        verifyNoInteractions(ledgerGrpcClient, operationRepository, quartzScheduler);
    }

    @Test
    void createSchedule_LedgerClientThrows_PropagatesAndNoSave() throws Exception {
        ScheduleCreateDto dto = onceDto();
        doThrow(new RuntimeException("Ledger unavailable"))
                .when(ledgerGrpcClient).checkAccounts(any(), any(), any(), any());

        assertThatThrownBy(() -> scheduleService.createSchedule(dto, OWNER_ID))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Ledger unavailable");

        verify(operationRepository, never()).save(any());
        verify(quartzScheduler, never()).scheduleJob(any(), any());
    }

    @Test
    void createSchedule_QuartzSchedulerThrows_ThrowsSchedulerException() throws Exception {
        ScheduleCreateDto dto = onceDto();
        ScheduledOperation operation = ScheduledOperation.builder()
                .id(SCHEDULE_ID)
                .ownerUserId(OWNER_ID)
                .executeAt(FUTURE_DATE)
                .scheduleType(ScheduleType.ONCE)
                .status(ScheduleStatus.ACTIVE)
                .build();

        when(scheduleMapper.toEntity(dto, OWNER_ID)).thenReturn(operation);
        when(operationRepository.save(operation)).thenReturn(operation);
        doThrow(new org.quartz.SchedulerException("Quartz down"))
                .when(quartzScheduler).scheduleJob(any(), any());

        assertThatThrownBy(() -> scheduleService.createSchedule(dto, OWNER_ID))
                .isInstanceOf(SchedulerException.class)
                .hasMessageContaining("Failed to schedule transfer");

        // DB save still happened (before quartz scheduling)
        verify(operationRepository).save(operation);
    }

    @Test
    void createSchedule_FromAccountNullOwner_ThrowsLedgerClientException() {
        ScheduleCreateDto dto = onceDto();
        doThrow(new RuntimeException("From account does not belong to the current user"))
                .when(ledgerGrpcClient).checkAccounts(any(), any(), any(), any());

        assertThatThrownBy(() -> scheduleService.createSchedule(dto, OWNER_ID))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("does not belong to the current user");

        verify(operationRepository, never()).save(any());
    }

    // ==================== getAllSchedulesByUser ====================

    @Test
    void getAllSchedulesByUser_Success() {
        var pageable = org.springframework.data.domain.PageRequest.of(0, 10);
        org.springframework.data.domain.Page<com.fincore.schedulerservice.entity.ScheduledOperation> page = org.springframework.data.domain.Page.empty();

        when(operationRepository.findAllByFilters(OWNER_ID, null, null, pageable)).thenReturn(page);

        var result = scheduleService.getAllSchedulesByUser(OWNER_ID, null, null, pageable);

        assertThat(result).isNotNull();
        verify(operationRepository).findAllByFilters(OWNER_ID, null, null, pageable);
    }

    @Test
    void getAllSchedulesByUser_WithFilters_Success() {
        var pageable = org.springframework.data.domain.PageRequest.of(0, 10);
        org.springframework.data.domain.Page<com.fincore.schedulerservice.entity.ScheduledOperation> page = org.springframework.data.domain.Page.empty();

        when(operationRepository.findAllByFilters(
                OWNER_ID, ScheduleStatus.ACTIVE, ScheduleType.ONCE, pageable)).thenReturn(page);

        scheduleService.getAllSchedulesByUser(OWNER_ID, ScheduleStatus.ACTIVE, ScheduleType.ONCE, pageable);

        verify(operationRepository).findAllByFilters(
                OWNER_ID, ScheduleStatus.ACTIVE, ScheduleType.ONCE, pageable);
    }

    // ==================== getScheduleById ====================

    @Test
    void getScheduleById_Success() {
        ScheduledOperation operation = ScheduledOperation.builder()
                .id(SCHEDULE_ID)
                .ownerUserId(OWNER_ID)
                .scheduleType(ScheduleType.ONCE)
                .status(ScheduleStatus.ACTIVE)
                .build();

        when(operationRepository.findByIdAndOwnerUserId(SCHEDULE_ID, OWNER_ID))
                .thenReturn(Optional.of(operation));
        when(scheduleMapper.toDto(operation))
                .thenReturn(new com.fincore.schedulerservice.dto.ScheduleResponseDto(
                        SCHEDULE_ID, FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                        "RUB", "ONCE", "ACTIVE", null, null, FUTURE_DATE, null));

        var result = scheduleService.getScheduleById(SCHEDULE_ID, OWNER_ID);

        assertThat(result).isNotNull();
        assertThat(result.id()).isEqualTo(SCHEDULE_ID);
        verify(operationRepository).findByIdAndOwnerUserId(SCHEDULE_ID, OWNER_ID);
    }

    @Test
    void getScheduleById_NotFound_ThrowsEntityNotFoundException() {
        when(operationRepository.findByIdAndOwnerUserId(SCHEDULE_ID, OWNER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> scheduleService.getScheduleById(SCHEDULE_ID, OWNER_ID))
                .isInstanceOf(jakarta.persistence.EntityNotFoundException.class)
                .hasMessageContaining("Schedule not found or access denied");

        verifyNoInteractions(scheduleMapper);
    }

    @Test
    void getScheduleById_WrongOwner_ThrowsEntityNotFoundException() {
        UUID otherOwner = UUID.randomUUID();
        when(operationRepository.findByIdAndOwnerUserId(SCHEDULE_ID, otherOwner))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> scheduleService.getScheduleById(SCHEDULE_ID, otherOwner))
                .isInstanceOf(jakarta.persistence.EntityNotFoundException.class);

        verify(operationRepository).findByIdAndOwnerUserId(SCHEDULE_ID, otherOwner);
    }

    // ==================== updateSchedule ====================

    @Test
    void updateSchedule_Success() {
        ScheduledOperation operation = ScheduledOperation.builder()
                .id(SCHEDULE_ID)
                .ownerUserId(OWNER_ID)
                .amountMinor(10000L)
                .currency("RUB")
                .status(ScheduleStatus.ACTIVE)
                .build();

        when(operationRepository.findByIdAndOwnerUserId(SCHEDULE_ID, OWNER_ID))
                .thenReturn(Optional.of(operation));
        when(operationRepository.save(operation)).thenReturn(operation);
        when(scheduleMapper.toDto(operation))
                .thenReturn(new com.fincore.schedulerservice.dto.ScheduleResponseDto(
                        SCHEDULE_ID, FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(200.00),
                        "RUB", "ONCE", "ACTIVE", null, null, FUTURE_DATE, null));

        var result = scheduleService.updateSchedule(SCHEDULE_ID, OWNER_ID,
                new com.fincore.schedulerservice.dto.ScheduleUpdateDto(BigDecimal.valueOf(200.00)));

        assertThat(result).isNotNull();
        assertThat(operation.getAmountMinor()).isEqualTo(20000L);
        verify(operationRepository).save(operation);
    }

    @Test
    void updateSchedule_NotActive_ThrowsValidationException() {
        ScheduledOperation operation = ScheduledOperation.builder()
                .id(SCHEDULE_ID)
                .ownerUserId(OWNER_ID)
                .status(ScheduleStatus.CANCELLED)
                .build();

        when(operationRepository.findByIdAndOwnerUserId(SCHEDULE_ID, OWNER_ID))
                .thenReturn(Optional.of(operation));

        assertThatThrownBy(() -> scheduleService.updateSchedule(SCHEDULE_ID, OWNER_ID,
                new com.fincore.schedulerservice.dto.ScheduleUpdateDto(BigDecimal.valueOf(200.00))))
                .isInstanceOf(ScheduleValidationException.class)
                .hasMessageContaining("Only active schedules can be updated");

        verify(operationRepository, never()).save(any());
    }

    @Test
    void updateSchedule_NotFound_ThrowsEntityNotFoundException() {
        when(operationRepository.findByIdAndOwnerUserId(SCHEDULE_ID, OWNER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> scheduleService.updateSchedule(SCHEDULE_ID, OWNER_ID,
                new com.fincore.schedulerservice.dto.ScheduleUpdateDto(BigDecimal.valueOf(200.00))))
                .isInstanceOf(jakarta.persistence.EntityNotFoundException.class);

        verify(operationRepository, never()).save(any());
    }

    @Test
    void updateSchedule_AmountNull_DoesNotChangeAmount() {
        ScheduledOperation operation = ScheduledOperation.builder()
                .id(SCHEDULE_ID)
                .ownerUserId(OWNER_ID)
                .amountMinor(10000L)
                .status(ScheduleStatus.ACTIVE)
                .build();

        when(operationRepository.findByIdAndOwnerUserId(SCHEDULE_ID, OWNER_ID))
                .thenReturn(Optional.of(operation));
        when(operationRepository.save(operation)).thenReturn(operation);
        when(scheduleMapper.toDto(operation))
                .thenReturn(new com.fincore.schedulerservice.dto.ScheduleResponseDto(
                        SCHEDULE_ID, FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                        "RUB", "ONCE", "ACTIVE", null, null, FUTURE_DATE, null));

        scheduleService.updateSchedule(SCHEDULE_ID, OWNER_ID,
                new com.fincore.schedulerservice.dto.ScheduleUpdateDto(null));

        assertThat(operation.getAmountMinor()).isEqualTo(10000L);
        verify(operationRepository).save(operation);
    }

    // ==================== cancelSchedule ====================

    @Test
    void cancelSchedule_Success() throws Exception {
        ScheduledOperation operation = ScheduledOperation.builder()
                .id(SCHEDULE_ID)
                .ownerUserId(OWNER_ID)
                .status(ScheduleStatus.ACTIVE)
                .build();

        when(operationRepository.findByIdAndOwnerUserId(SCHEDULE_ID, OWNER_ID))
                .thenReturn(Optional.of(operation));
        when(operationRepository.save(operation)).thenReturn(operation);

        scheduleService.cancelSchedule(SCHEDULE_ID, OWNER_ID);

        assertThat(operation.getStatus()).isEqualTo(ScheduleStatus.CANCELLED);
        assertThat(operation.getNextExecutionAt()).isNull();
        verify(operationRepository).save(operation);
        verify(quartzScheduler).deleteJob(new org.quartz.JobKey("job_" + SCHEDULE_ID, "transfer_group"));
    }

    @Test
    void cancelSchedule_NotFound_ThrowsEntityNotFoundException() throws Exception {
        when(operationRepository.findByIdAndOwnerUserId(SCHEDULE_ID, OWNER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> scheduleService.cancelSchedule(SCHEDULE_ID, OWNER_ID))
                .isInstanceOf(jakarta.persistence.EntityNotFoundException.class);

        verify(operationRepository, never()).save(any());
        verify(quartzScheduler, never()).deleteJob(any());
    }

    @Test
    void cancelSchedule_QuartzDeleteFails_StillCancels() throws Exception {
        ScheduledOperation operation = ScheduledOperation.builder()
                .id(SCHEDULE_ID)
                .ownerUserId(OWNER_ID)
                .status(ScheduleStatus.ACTIVE)
                .build();

        when(operationRepository.findByIdAndOwnerUserId(SCHEDULE_ID, OWNER_ID))
                .thenReturn(Optional.of(operation));
        when(operationRepository.save(operation)).thenReturn(operation);
        doThrow(new org.quartz.SchedulerException("Quartz down"))
                .when(quartzScheduler).deleteJob(any());

        // Should not throw; schedule still cancelled in DB
        scheduleService.cancelSchedule(SCHEDULE_ID, OWNER_ID);

        assertThat(operation.getStatus()).isEqualTo(ScheduleStatus.CANCELLED);
        verify(operationRepository).save(operation);
    }

    // ==================== getScheduleExecutions ====================

    @Test
    void getScheduleExecutions_Success() {
        var pageable = org.springframework.data.domain.PageRequest.of(0, 10);
        org.springframework.data.domain.Page<com.fincore.schedulerservice.entity.ScheduledExecution> page = org.springframework.data.domain.Page.empty();

        ScheduledOperation operation = ScheduledOperation.builder()
                .id(SCHEDULE_ID)
                .ownerUserId(OWNER_ID)
                .build();

        when(operationRepository.findByIdAndOwnerUserId(SCHEDULE_ID, OWNER_ID))
                .thenReturn(Optional.of(operation));
        when(executionRepository.findAllByScheduledOperationId(SCHEDULE_ID, pageable)).thenReturn(page);

        var result = scheduleService.getScheduleExecutions(SCHEDULE_ID, OWNER_ID, pageable);

        assertThat(result).isNotNull();
        verify(executionRepository).findAllByScheduledOperationId(SCHEDULE_ID, pageable);
    }

    @Test
    void getScheduleExecutions_NotFound_ThrowsEntityNotFoundException() {
        var pageable = org.springframework.data.domain.PageRequest.of(0, 10);

        when(operationRepository.findByIdAndOwnerUserId(SCHEDULE_ID, OWNER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> scheduleService.getScheduleExecutions(SCHEDULE_ID, OWNER_ID, pageable))
                .isInstanceOf(jakarta.persistence.EntityNotFoundException.class);

        verify(executionRepository, never()).findAllByScheduledOperationId(any(), any());
    }

    @Test
    void getScheduleExecutions_WrongOwner_ThrowsEntityNotFoundException() {
        var pageable = org.springframework.data.domain.PageRequest.of(0, 10);
        UUID otherOwner = UUID.randomUUID();

        when(operationRepository.findByIdAndOwnerUserId(SCHEDULE_ID, otherOwner))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> scheduleService.getScheduleExecutions(SCHEDULE_ID, otherOwner, pageable))
                .isInstanceOf(jakarta.persistence.EntityNotFoundException.class);

        verify(executionRepository, never()).findAllByScheduledOperationId(any(), any());
    }
}
