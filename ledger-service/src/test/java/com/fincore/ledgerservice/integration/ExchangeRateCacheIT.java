package com.fincore.ledgerservice.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.exchange.client.ExchangeRateClient;
import com.fincore.ledgerservice.exchange.dto.SourceExchangeRatesResponse;
import com.fincore.ledgerservice.exchange.entity.ExchangeRate;
import com.fincore.ledgerservice.exchange.repository.ExchangeRateRepository;
import com.fincore.ledgerservice.exchange.service.ExchangeRateService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest
class ExchangeRateCacheIT extends BaseIT {

    private static final String CACHE_KEY = "fincore:ledger:exchange-rates:snapshot";
    private static final Instant SOURCE_UPDATED_AT = Instant.parse("2026-12-22T19:00:00Z");

    @Autowired
    private ExchangeRateService exchangeRateService;

    @MockitoSpyBean
    private ExchangeRateRepository exchangeRateRepository;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ExchangeRateClient exchangeRateClient;

    @BeforeEach
    void setUp() {
        redisTemplate.delete(CACHE_KEY);
        exchangeRateRepository.deleteAll();
        exchangeRateRepository.saveAll(List.of(
                exchangeRate(Currency.USD, "1.0000000000"),
                exchangeRate(Currency.EUR, "0.9342880000"),
                exchangeRate(Currency.RUB, "82.6734290000")
        ));
    }

    @AfterEach
    void tearDown() {
        redisTemplate.delete(CACHE_KEY);
        exchangeRateRepository.deleteAll();
    }

    @Test
    void getExchangeRate_shouldCacheSnapshotInRedis() throws Exception {
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isFalse();
        BigDecimal result = exchangeRateService.getExchangeRate(Currency.RUB, Currency.EUR);

        BigDecimal expected = new BigDecimal("0.9342880000")
                .divide(new BigDecimal("82.6734290000"), 10, RoundingMode.HALF_EVEN);
        assertThat(result).isEqualByComparingTo(expected);

        assertThat(redisTemplate.hasKey(CACHE_KEY)).isTrue();
        String cachedValue = redisTemplate.opsForValue().get(CACHE_KEY);
        JsonNode snapshot = objectMapper.readTree(cachedValue);
        assertThat(snapshot.path("usdRates").path("USD").decimalValue()).isEqualByComparingTo("1.0000000000");
        assertThat(snapshot.path("usdRates").path("EUR").decimalValue()).isEqualByComparingTo("0.9342880000");
        assertThat(snapshot.path("usdRates").path("RUB").decimalValue()).isEqualByComparingTo("82.6734290000");
        assertThat(snapshot.path("fetchedAt").isTextual()).isTrue();

        Long ttlSeconds = redisTemplate.getExpire(CACHE_KEY, TimeUnit.SECONDS);
        assertThat(ttlSeconds).isPositive().isLessThanOrEqualTo(3600);
    }

    @Test
    void getExchangeRate_shouldServeFromRedisWithoutQueryingDatabase() {
        BigDecimal expected = new BigDecimal("0.9342880000")
                .divide(new BigDecimal("82.6734290000"), 10, RoundingMode.HALF_EVEN);
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isFalse();
        BigDecimal firstResult = exchangeRateService.getExchangeRate(Currency.RUB, Currency.EUR);
        assertThat(firstResult).isEqualByComparingTo(expected);
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isTrue();

        exchangeRateRepository.deleteAll();
        clearInvocations(exchangeRateRepository);

        BigDecimal secondResult = exchangeRateService.getExchangeRate(Currency.RUB, Currency.EUR);

        assertThat(secondResult).isEqualByComparingTo(expected);
        verifyNoInteractions(exchangeRateRepository);
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isTrue();
    }

    @Test
    void updateRates_shouldEvictSnapshotFromRedis() {
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isFalse();
        exchangeRateService.getExchangeRate(Currency.RUB, Currency.EUR);
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isTrue();

        when(exchangeRateClient.getLatestRates("USD")).thenReturn(new SourceExchangeRatesResponse(
                SOURCE_UPDATED_AT.plusSeconds(3600).getEpochSecond(),
                "USD",
                Map.of(
                        "USD", BigDecimal.ONE,
                        "EUR", new BigDecimal("0.9500000000"),
                        "RUB", new BigDecimal("90.0000000000")
                )
        ));

        exchangeRateService.updateRates();

        assertThat(redisTemplate.hasKey(CACHE_KEY)).isFalse();
        ExchangeRate updatedRate = exchangeRateRepository
                .findByBaseCurrencyAndQuoteCurrency(Currency.USD, Currency.EUR)
                .orElseThrow();
        assertThat(updatedRate.getRate()).isEqualByComparingTo("0.9500000000");
    }

    private ExchangeRate exchangeRate(Currency quoteCurrency, String rate) {
        ExchangeRate exchangeRate = new ExchangeRate();
        exchangeRate.setBaseCurrency(Currency.USD);
        exchangeRate.setQuoteCurrency(quoteCurrency);
        exchangeRate.setRate(new BigDecimal(rate));
        exchangeRate.setSourceUpdatedAt(SOURCE_UPDATED_AT);
        exchangeRate.setFetchedAt(SOURCE_UPDATED_AT);
        return exchangeRate;
    }
}
