package com.fincore.ledgerservice.exchange.dto;

import com.fincore.ledgerservice.entity.enums.Currency;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

public record ExchangeRateSnapshot(
        Map<Currency, BigDecimal> usdRates,
        Instant fetchedAt
) {
    public ExchangeRateSnapshot {
        usdRates = Map.copyOf(usdRates);
    }
}
