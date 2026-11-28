package com.fincore.ledgerservice.exchange.service;

import com.fincore.ledgerservice.entity.enums.Currency;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface ExchangeRateService {

    void updateRates();

    void initializeRates();

    BigDecimal getExchangeRate(Currency from, Currency to);

    LocalDateTime getLastUpdated();
}
