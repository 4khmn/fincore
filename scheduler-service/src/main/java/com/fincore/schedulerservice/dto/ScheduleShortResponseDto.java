package com.fincore.schedulerservice.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ScheduleShortResponseDto(
        UUID id,
        String scheduleType,
        String status,
        BigDecimal amount,
        String currency,
        OffsetDateTime nextExecutionAt,
        OffsetDateTime createdAt
) {
}
