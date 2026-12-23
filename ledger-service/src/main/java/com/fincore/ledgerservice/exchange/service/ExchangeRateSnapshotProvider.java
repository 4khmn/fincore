package com.fincore.ledgerservice.exchange.service;

import com.fincore.ledgerservice.cache.CacheNames;
import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.exchange.dto.ExchangeRateSnapshot;
import com.fincore.ledgerservice.exchange.entity.ExchangeRate;
import com.fincore.ledgerservice.exchange.repository.ExchangeRateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class ExchangeRateSnapshotProvider {

    private final ExchangeRateRepository exchangeRateRepository;

    @Cacheable(
            cacheNames = CacheNames.EXCHANGE_RATES,
            key = "'snapshot'",
            unless = "#result.usdRates().isEmpty()"
    )
    public ExchangeRateSnapshot getSnapshot() {
        List<ExchangeRate> rates = exchangeRateRepository.findByBaseCurrency(Currency.USD);

        Map<Currency, BigDecimal> usdRates = rates.stream()
                .collect(Collectors.toMap(ExchangeRate::getQuoteCurrency, ExchangeRate::getRate));

        Instant fetchedAt = rates.stream()
                .filter(rate -> rate.getQuoteCurrency() == Currency.USD)
                .map(ExchangeRate::getFetchedAt)
                .findFirst()
                .orElse(null);

        log.info("Loaded exchange rate snapshot from database: rates={}, fetchedAt={}", usdRates.size(), fetchedAt);
        return new ExchangeRateSnapshot(usdRates, fetchedAt);
    }
}
