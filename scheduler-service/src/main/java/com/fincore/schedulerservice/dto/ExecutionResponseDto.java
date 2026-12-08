package com.fincore.schedulerservice.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ExecutionResponseDto(
        UUID id,
        OffsetDateTime scheduledFor,
        String status,
        UUID transferId,
        OffsetDateTime executedAt
) {
}
