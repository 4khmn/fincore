package com.fincore.ledgerservice.exchange.service;

import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.exchange.dto.SourceExchangeRatesResponse;
import com.fincore.ledgerservice.exchange.entity.ExchangeRate;
import com.fincore.ledgerservice.exchange.repository.ExchangeRateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

@Service
@Slf4j
@RequiredArgsConstructor
public class ExchangeRateWriter {

    private final ExchangeRateRepository exchangeRateRepository;

    @Transactional
    public void saveRates(SourceExchangeRatesResponse sourceResponse) {
        log.info("Saving exchange rates for base currency: {}, count: {}",
                sourceResponse.base(), sourceResponse.rates().size());

        Instant sourceUpdatedAt = Instant.ofEpochSecond(sourceResponse.timestamp());

        Currency baseCurrency = Currency.valueOf(sourceResponse.base());
        sourceResponse.rates().forEach((currencyCode, rate) -> {

            try {
                Currency quoteCurrency = Currency.valueOf(currencyCode);
                Optional<ExchangeRate> existingRate = exchangeRateRepository
                        .findByBaseCurrencyAndQuoteCurrency(baseCurrency, quoteCurrency);

                if (existingRate.isPresent()
                        && !sourceUpdatedAt.isAfter(existingRate.get().getSourceUpdatedAt())) {
                    existingRate.get().setFetchedAt(Instant.now());
                    return;
                }

                ExchangeRate exchangeRate = existingRate.orElseGet(ExchangeRate::new);

                exchangeRate.setBaseCurrency(baseCurrency);
                exchangeRate.setQuoteCurrency(quoteCurrency);
                exchangeRate.setRate(rate);
                exchangeRate.setSourceUpdatedAt(sourceUpdatedAt);
                exchangeRate.setFetchedAt(Instant.now());

                exchangeRateRepository.save(exchangeRate);
            } catch (IllegalArgumentException ex) {
                log.error("ExchangeRate not found: {}", ex.getMessage());
            }

        });
    }
}