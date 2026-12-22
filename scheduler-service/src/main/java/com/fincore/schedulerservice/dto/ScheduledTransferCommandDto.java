package com.fincore.schedulerservice.dto;

import java.util.UUID;

public record ScheduledTransferCommandDto(
        UUID executionId,
        String executionKey,
        UUID scheduleId,
        UUID fromAccountId,
        UUID toAccountId,
        long amountMinor,
        String currency
) {
}
