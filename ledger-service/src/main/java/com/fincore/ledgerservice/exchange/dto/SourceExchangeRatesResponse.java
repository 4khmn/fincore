package com.fincore.ledgerservice.exchange.dto;

import java.math.BigDecimal;
import java.util.Map;

public record SourceExchangeRatesResponse(
        long timestamp,
        String base,
        Map<String, BigDecimal> rates
) {}
