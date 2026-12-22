package com.fincore.ledgerservice.exchange.service;

import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.exchange.dto.ExchangeRateSnapshot;
import com.fincore.ledgerservice.exchange.entity.ExchangeRate;
import com.fincore.ledgerservice.exchange.repository.ExchangeRateRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExchangeRateSnapshotProviderTest {

    @Mock
    private ExchangeRateRepository exchangeRateRepository;

    @InjectMocks
    private ExchangeRateSnapshotProvider snapshotProvider;

    @Test
    void getSnapshot_shouldMapUsdRatesAndTakeFetchedAtFromUsdRow() {
        Instant fetchedAt = Instant.parse("2026-11-29T10:15:30Z");
        ExchangeRate eur = rate(Currency.EUR, "0.92", fetchedAt);
        ExchangeRate rub = rate(Currency.RUB, "90.00", fetchedAt);
        ExchangeRate usd = rate(Currency.USD, "1.00", fetchedAt);

        when(exchangeRateRepository.findByBaseCurrency(Currency.USD))
                .thenReturn(List.of(eur, rub, usd));

        ExchangeRateSnapshot snapshot = snapshotProvider.getSnapshot();

        assertThat(snapshot.usdRates())
                .containsEntry(Currency.EUR, new BigDecimal("0.92"))
                .containsEntry(Currency.RUB, new BigDecimal("90.00"))
                .containsEntry(Currency.USD, new BigDecimal("1.00"));
        assertThat(snapshot.fetchedAt()).isEqualTo(fetchedAt);
    }

    private ExchangeRate rate(Currency quoteCurrency, String rate, Instant fetchedAt) {
        ExchangeRate exchangeRate = new ExchangeRate();
        exchangeRate.setBaseCurrency(Currency.USD);
        exchangeRate.setQuoteCurrency(quoteCurrency);
        exchangeRate.setRate(new BigDecimal(rate));
        exchangeRate.setFetchedAt(fetchedAt);
        return exchangeRate;
    }
}
