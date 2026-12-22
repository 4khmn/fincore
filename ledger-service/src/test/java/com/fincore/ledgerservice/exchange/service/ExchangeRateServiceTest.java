package com.fincore.ledgerservice.exchange.service;

import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.exchange.client.ExchangeRateClient;
import com.fincore.ledgerservice.exchange.dto.ExchangeRateSnapshot;
import com.fincore.ledgerservice.exchange.dto.SourceExchangeRatesResponse;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExchangeRateServiceTest {

    @Mock
    private ExchangeRateClient exchangeRateClient;
    @Mock
    private ExchangeRateWriter exchangeRateWriter;
    @Mock
    private ExchangeRateSnapshotProvider snapshotProvider;

    @InjectMocks
    private ExchangeRateServiceImpl exchangeRateService;

    @Test
    void updateRates_shouldFetchFromClientAndWriteRates() {
        SourceExchangeRatesResponse response = new SourceExchangeRatesResponse(
                1_700_000_000L, "USD", Map.of("EUR", new BigDecimal("0.92"))
        );
        when(exchangeRateClient.getLatestRates("USD")).thenReturn(response);

        exchangeRateService.updateRates();

        verify(exchangeRateClient).getLatestRates("USD");
        verify(exchangeRateWriter).saveRates(response);
    }

    @Test
    void initializeRates_shouldDelegateToUpdateRates() {
        SourceExchangeRatesResponse response = new SourceExchangeRatesResponse(
                1_700_000_000L, "USD", Map.of("RUB", new BigDecimal("90.00"))
        );
        when(exchangeRateClient.getLatestRates("USD")).thenReturn(response);

        exchangeRateService.initializeRates();

        verify(exchangeRateClient).getLatestRates("USD");
        verify(exchangeRateWriter).saveRates(response);
    }

    @Test
    void getExchangeRate_shouldReturnOne_whenCurrenciesAreEqual() {
        BigDecimal rate = exchangeRateService.getExchangeRate(Currency.EUR, Currency.EUR);

        assertThat(rate).isEqualTo(BigDecimal.ONE);
        verifyNoInteractions(snapshotProvider);
    }

    @Test
    void getExchangeRate_shouldCrossCalculateViaUsd_withHalfEvenRounding() {
        ExchangeRateSnapshot snapshot = new ExchangeRateSnapshot(
                Map.of(
                        Currency.RUB, new BigDecimal("100.00"),
                        Currency.EUR, new BigDecimal("92.345")
                ),
                Instant.parse("2026-11-29T10:15:30Z")
        );
        when(snapshotProvider.getSnapshot()).thenReturn(snapshot);

        BigDecimal result = exchangeRateService.getExchangeRate(Currency.RUB, Currency.EUR);

        BigDecimal expected = new BigDecimal("92.345")
                .divide(new BigDecimal("100.00"), 10, RoundingMode.HALF_EVEN);
        assertThat(result).isEqualByComparingTo(expected);
        assertThat(result.scale()).isEqualTo(10);
    }

    @Test
    void getExchangeRate_shouldThrowEntityNotFoundException_whenFromCurrencyMissing() {
        ExchangeRateSnapshot snapshot = new ExchangeRateSnapshot(
                Map.of(Currency.EUR, new BigDecimal("92.345")),
                Instant.parse("2026-11-29T10:15:30Z")
        );
        when(snapshotProvider.getSnapshot()).thenReturn(snapshot);

        assertThatThrownBy(() -> exchangeRateService.getExchangeRate(Currency.RUB, Currency.EUR))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("RUB");
    }

    @Test
    void getExchangeRate_shouldThrowEntityNotFoundException_whenToCurrencyMissing() {
        ExchangeRateSnapshot snapshot = new ExchangeRateSnapshot(
                Map.of(Currency.RUB, new BigDecimal("100.00")),
                Instant.parse("2026-11-29T10:15:30Z")
        );
        when(snapshotProvider.getSnapshot()).thenReturn(snapshot);

        assertThatThrownBy(() -> exchangeRateService.getExchangeRate(Currency.RUB, Currency.EUR))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("EUR");
    }

    @Test
    void getLastUpdated_shouldReturnUtcLocalDateTimeFromSnapshot() {
        Instant fetchedAt = Instant.parse("2026-11-29T10:15:30Z");
        ExchangeRateSnapshot snapshot = new ExchangeRateSnapshot(
                Map.of(Currency.USD, BigDecimal.ONE),
                fetchedAt
        );
        when(snapshotProvider.getSnapshot()).thenReturn(snapshot);

        LocalDateTime result = exchangeRateService.getLastUpdated();

        assertThat(result).isEqualTo(LocalDateTime.ofInstant(fetchedAt, ZoneOffset.UTC));
    }

    @Test
    void getLastUpdated_shouldThrowEntityNotFoundException_whenUsdRateMissing() {
        ExchangeRateSnapshot snapshot = new ExchangeRateSnapshot(
                Map.of(Currency.EUR, new BigDecimal("92.345")),
                null
        );
        when(snapshotProvider.getSnapshot()).thenReturn(snapshot);

        assertThatThrownBy(() -> exchangeRateService.getLastUpdated())
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("USD");
    }
}
