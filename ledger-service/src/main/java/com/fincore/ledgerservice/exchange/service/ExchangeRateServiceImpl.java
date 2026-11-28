package com.fincore.ledgerservice.exchange.service;

import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.exchange.client.ExchangeRateClient;
import com.fincore.ledgerservice.exchange.dto.SourceExchangeRatesResponse;
import com.fincore.ledgerservice.exchange.entity.ExchangeRate;
import com.fincore.ledgerservice.exchange.repository.ExchangeRateRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

@Service
@Slf4j
@RequiredArgsConstructor
public class ExchangeRateServiceImpl implements ExchangeRateService {

    private final ExchangeRateClient exchangeRateClient;
    private final ExchangeRateRepository exchangeRateRepository;
    private final ExchangeRateWriter exchangeRateWriter;


    @Override
    public void updateRates() {
        SourceExchangeRatesResponse sourceResponse = exchangeRateClient.getLatestRates("USD");

        exchangeRateWriter.saveRates(sourceResponse);
    }

    @Override
    public void initializeRates() {
        updateRates();
    }

    @Override
    public BigDecimal getExchangeRate(Currency fromCurrency, Currency toCurrency) {
        if (fromCurrency.equals(toCurrency)) {
            return BigDecimal.ONE;
        }
        BigDecimal fromUSD = exchangeRateRepository.findByBaseCurrencyAndQuoteCurrency(Currency.USD, fromCurrency).orElseThrow(
                () -> new EntityNotFoundException("Currency " + fromCurrency + " not found")
        ).getRate();
        BigDecimal toUSD = exchangeRateRepository.findByBaseCurrencyAndQuoteCurrency(Currency.USD, toCurrency).orElseThrow(
                () -> new EntityNotFoundException("Currency " + toCurrency + " not found")
        ).getRate();
        return toUSD.divide(fromUSD, 10, RoundingMode.HALF_EVEN);
    }

    @Override
    @Transactional(readOnly = true)
    public LocalDateTime getLastUpdated() {
        return LocalDateTime.ofInstant(exchangeRateRepository.findByBaseCurrencyAndQuoteCurrency(Currency.USD, Currency.USD).orElseThrow(
                () -> new EntityNotFoundException("Currency USD not found"))
                .getFetchedAt(), ZoneOffset.UTC);
    }
}
