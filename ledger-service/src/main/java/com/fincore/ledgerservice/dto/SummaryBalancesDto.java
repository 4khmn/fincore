package com.fincore.ledgerservice.dto;

import com.fincore.ledgerservice.entity.enums.Currency;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record SummaryBalancesDto(
        Currency currency,
        BigDecimal balance,
        LocalDateTime lastUpdate
) {
}
