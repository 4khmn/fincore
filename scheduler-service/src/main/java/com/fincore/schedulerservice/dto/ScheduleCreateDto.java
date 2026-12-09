package com.fincore.schedulerservice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ScheduleCreateDto(
        @NotNull UUID fromAccountId,
        @NotNull UUID toAccountId,
        @NotNull @DecimalMin(value = "0.01", inclusive = true) BigDecimal amount,
        @NotNull String scheduleType,
        @NotNull String currency,
        OffsetDateTime executeAt,
        String cronExpression,
        String timeZone
) {
}
