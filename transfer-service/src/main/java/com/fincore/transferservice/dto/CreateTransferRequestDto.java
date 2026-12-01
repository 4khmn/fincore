package com.fincore.transferservice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record CreateTransferRequestDto(
        @NotNull
        UUID fromAccountId,
        @NotNull
        UUID toAccountId,
        @NotNull
        UUID receiverUserId,
        @NotNull
        @DecimalMin(value = "0.01")
        @Digits(integer = 15, fraction = 2)
        BigDecimal amount,
        @Size(max = 500)
        String description
){
}
