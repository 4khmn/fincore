package com.fincore.schedulerservice.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ScheduleResponseDto(
        UUID id,
        UUID fromAccountId,
        UUID toAccountId,
        BigDecimal amount,
        String currency,
        String scheduleType,
        String status,
        String cronExpression,
        String timeZone,
        OffsetDateTime nextExecutionAt,
        OffsetDateTime createdAt
) {
}
