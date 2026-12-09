package com.fincore.schedulerservice.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ScheduledTransferResultDto(
        UUID executionId,
        String executionKey,
        UUID scheduleId,
        UUID fromAccountId,
        UUID toAccountId,
        BigDecimal amount,
        String currency,
        String status, // COMPLETED or FAILED
        String reason,
        UUID transferId,
        OffsetDateTime processedAt
) {
}
