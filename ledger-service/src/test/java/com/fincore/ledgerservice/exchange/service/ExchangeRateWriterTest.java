package com.fincore.ledgerservice.exchange.service;


import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.exchange.dto.SourceExchangeRatesResponse;
import com.fincore.ledgerservice.exchange.entity.ExchangeRate;
import com.fincore.ledgerservice.exchange.repository.ExchangeRateRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExchangeRateWriterTest {

    @Mock
    private ExchangeRateRepository exchangeRateRepository;

    @InjectMocks
    private ExchangeRateWriter exchangeRateWriter;

    @Test
    void saveRates_shouldCreateNewRate_whenRateDoesNotExist() {
        long timestamp = 1_700_000_500L;
        SourceExchangeRatesResponse response = new SourceExchangeRatesResponse(
                timestamp, "USD", Map.of("EUR", new BigDecimal("0.9123456789"))
        );

        when(exchangeRateRepository.findByBaseCurrencyAndQuoteCurrency(Currency.USD, Currency.EUR))
                .thenReturn(Optional.empty());

        exchangeRateWriter.saveRates(response);

        ArgumentCaptor<ExchangeRate> captor = ArgumentCaptor.forClass(ExchangeRate.class);
        verify(exchangeRateRepository).save(captor.capture());

        ExchangeRate saved = captor.getValue();
        assertThat(saved.getBaseCurrency()).isEqualTo(Currency.USD);
        assertThat(saved.getQuoteCurrency()).isEqualTo(Currency.EUR);
        assertThat(saved.getRate()).isEqualByComparingTo("0.9123456789");
        assertThat(saved.getSourceUpdatedAt()).isEqualTo(Instant.ofEpochSecond(timestamp));
        assertThat(saved.getFetchedAt()).isNotNull();
    }

    @Test
    void saveRates_shouldUpdateExistingRate_whenSourceTimestampIsNewer() {
        Instant oldUpdatedAt = Instant.ofEpochSecond(1_700_000_000L);
        Instant newUpdatedAt = Instant.ofEpochSecond(1_700_001_000L);

        ExchangeRate existing = new ExchangeRate();
        existing.setId(UUID.randomUUID());
        existing.setBaseCurrency(Currency.USD);
        existing.setQuoteCurrency(Currency.RUB);
        existing.setRate(new BigDecimal("89.00"));
        existing.setSourceUpdatedAt(oldUpdatedAt);
        existing.setFetchedAt(oldUpdatedAt);

        SourceExchangeRatesResponse response = new SourceExchangeRatesResponse(
                newUpdatedAt.getEpochSecond(), "USD", Map.of("RUB", new BigDecimal("92.50"))
        );

        when(exchangeRateRepository.findByBaseCurrencyAndQuoteCurrency(Currency.USD, Currency.RUB))
                .thenReturn(Optional.of(existing));

        exchangeRateWriter.saveRates(response);

        assertThat(existing.getRate()).isEqualByComparingTo("92.50");
        assertThat(existing.getSourceUpdatedAt()).isEqualTo(newUpdatedAt);
        assertThat(existing.getFetchedAt()).isAfterOrEqualTo(oldUpdatedAt);
        verify(exchangeRateRepository).save(existing);
    }

    @Test
    void saveRates_shouldOnlyRefreshFetchedAt_whenSourceTimestampIsEqualOrOlder() {
        Instant existingUpdatedAt = Instant.ofEpochSecond(1_700_002_000L);
        Instant oldFetchedAt = Instant.parse("2020-01-01T00:00:00Z");

        ExchangeRate existing = new ExchangeRate();
        existing.setId(UUID.randomUUID());
        existing.setBaseCurrency(Currency.USD);
        existing.setQuoteCurrency(Currency.RUB);
        existing.setRate(new BigDecimal("90.00"));
        existing.setSourceUpdatedAt(existingUpdatedAt);
        existing.setFetchedAt(oldFetchedAt);

        SourceExchangeRatesResponse response = new SourceExchangeRatesResponse(
                existingUpdatedAt.getEpochSecond(), "USD", Map.of("RUB", new BigDecimal("99.99"))
        );

        when(exchangeRateRepository.findByBaseCurrencyAndQuoteCurrency(Currency.USD, Currency.RUB))
                .thenReturn(Optional.of(existing));

        exchangeRateWriter.saveRates(response);

        assertThat(existing.getRate()).isEqualByComparingTo("90.00");
        assertThat(existing.getSourceUpdatedAt()).isEqualTo(existingUpdatedAt);
        assertThat(existing.getFetchedAt()).isAfter(oldFetchedAt);
        verify(exchangeRateRepository, never()).save(any());
    }

    @Test
    void saveRates_shouldSkipUnknownCurrencyAndContinueProcessingValidOnes() {
        Map<String, BigDecimal> rates = new LinkedHashMap<>();
        rates.put("UNKNOWN_CURR", new BigDecimal("123.45"));
        rates.put("EUR", new BigDecimal("0.90"));

        SourceExchangeRatesResponse response = new SourceExchangeRatesResponse(
                1_700_000_500L, "USD", rates
        );

        when(exchangeRateRepository.findByBaseCurrencyAndQuoteCurrency(Currency.USD, Currency.EUR))
                .thenReturn(Optional.empty());

        exchangeRateWriter.saveRates(response);

        verify(exchangeRateRepository, times(1)).save(any(ExchangeRate.class));
    }

    @Test
    void saveRates_shouldThrowIllegalArgumentException_whenBaseCurrencyIsInvalid() {
        SourceExchangeRatesResponse response = new SourceExchangeRatesResponse(
                1_700_000_500L, "INVALID_BASE", Map.of("EUR", new BigDecimal("0.90"))
        );

        assertThatThrownBy(() -> exchangeRateWriter.saveRates(response))
                .isInstanceOf(IllegalArgumentException.class);
    }
}