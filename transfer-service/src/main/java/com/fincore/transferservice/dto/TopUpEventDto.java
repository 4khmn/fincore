package com.fincore.transferservice.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record TopUpEventDto(
        UUID transactionId,
        UUID accountId,
        long amountMinor,
        String currency,
        String status,
        LocalDateTime createdAt
) {}
