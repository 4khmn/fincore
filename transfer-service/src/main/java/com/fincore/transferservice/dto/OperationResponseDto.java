package com.fincore.transferservice.dto;

import com.fincore.transferservice.entity.enums.Currency;
import com.fincore.transferservice.entity.enums.OperationStatus;
import com.fincore.transferservice.entity.enums.OperationType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record OperationResponseDto(
        UUID id,
        UUID senderAccountId,
        UUID receiverAccountId,
        OperationType operationType,
        OperationStatus status,
        BigDecimal amount,
        Currency currency,
        UUID referenceId,
        OffsetDateTime createdAt
) {
}
