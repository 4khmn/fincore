package com.fincore.ledgerservice.exchange.service;

import com.fincore.ledgerservice.cache.CacheNames;
import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.exchange.client.ExchangeRateClient;
import com.fincore.ledgerservice.exchange.dto.ExchangeRateSnapshot;
import com.fincore.ledgerservice.exchange.dto.SourceExchangeRatesResponse;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Service
@Slf4j
@RequiredArgsConstructor
public class ExchangeRateServiceImpl implements ExchangeRateService {

    private final ExchangeRateClient exchangeRateClient;
    private final ExchangeRateWriter exchangeRateWriter;
    private final ExchangeRateSnapshotProvider snapshotProvider;

    @Override
    @CacheEvict(cacheNames = CacheNames.EXCHANGE_RATES, key = "'snapshot'")
    public void updateRates() {
        log.info("Updating exchange rates from external provider, base: USD");
        SourceExchangeRatesResponse sourceResponse = exchangeRateClient.getLatestRates("USD");
        log.info("Received exchange rates from external provider: base={}, timestamp={}, count={}",
                sourceResponse.base(), sourceResponse.timestamp(), sourceResponse.rates().size());

        exchangeRateWriter.saveRates(sourceResponse);
        log.info("Exchange rates update completed successfully, count={}", sourceResponse.rates().size());
    }

    @Override
    @CacheEvict(cacheNames = CacheNames.EXCHANGE_RATES, key = "'snapshot'")
    public void initializeRates() {
        log.info("Initializing exchange rates");
        updateRates();
    }

    @Override
    public BigDecimal getExchangeRate(Currency fromCurrency, Currency toCurrency) {
        if (fromCurrency.equals(toCurrency)) {
            return BigDecimal.ONE;
        }
        ExchangeRateSnapshot snapshot = snapshotProvider.getSnapshot();
        BigDecimal fromUSD = usdRate(snapshot, fromCurrency);
        BigDecimal toUSD = usdRate(snapshot, toCurrency);
        return toUSD.divide(fromUSD, 10, RoundingMode.HALF_EVEN);
    }

    @Override
    public LocalDateTime getLastUpdated() {
        Instant fetchedAt = snapshotProvider.getSnapshot().fetchedAt();
        if (fetchedAt == null) {
            throw new EntityNotFoundException("Currency USD not found");
        }
        return LocalDateTime.ofInstant(fetchedAt, ZoneOffset.UTC);
    }

    private BigDecimal usdRate(ExchangeRateSnapshot snapshot, Currency currency) {
        BigDecimal rate = snapshot.usdRates().get(currency);
        if (rate == null) {
            throw new EntityNotFoundException("Currency " + currency + " not found");
        }
        return rate;
    }
}
