package com.fincore.transferservice.dto;

import com.fincore.transferservice.entity.enums.Currency;
import com.fincore.transferservice.entity.enums.TransferStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record TransferMajorResponseDto(
    UUID id,
    UUID fromAccountId,
    UUID toAccountId,
    BigDecimal amount,
    Currency currency,
    TransferStatus status,
    String description,
    LocalDateTime createdAt,
    LocalDateTime updatedAt
) {
}
