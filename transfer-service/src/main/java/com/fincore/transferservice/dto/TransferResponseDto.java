package com.fincore.transferservice.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fincore.transferservice.entity.enums.Currency;
import com.fincore.transferservice.entity.enums.TransferStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record TransferResponseDto(
    UUID id,
    UUID fromAccountId,
    UUID toAccountId,
    BigDecimal amount,
    Currency currency,
    TransferStatus status,
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String description,
    LocalDateTime createdAt,
    @JsonInclude(JsonInclude.Include.NON_NULL)
    LocalDateTime updatedAt
) {
}
