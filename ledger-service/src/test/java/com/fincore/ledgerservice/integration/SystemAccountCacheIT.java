package com.fincore.ledgerservice.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.ledgerservice.dto.SystemAccountMetadata;
import com.fincore.ledgerservice.entity.enums.AccountStatus;
import com.fincore.ledgerservice.entity.enums.AccountType;
import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.repository.AccountRepository;
import com.fincore.ledgerservice.system.service.SystemAccountMetadataProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verifyNoInteractions;

@SpringBootTest
class SystemAccountCacheIT extends BaseIT {

    private static final String CACHE_KEY = "fincore:ledger:system-accounts:RUB";

    @Autowired
    private SystemAccountMetadataProvider systemAccountMetadataProvider;

    @MockitoSpyBean
    private AccountRepository accountRepository;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        redisTemplate.delete(CACHE_KEY);
    }

    @AfterEach
    void tearDown() {
        redisTemplate.delete(CACHE_KEY);
    }

    @Test
    void getByCurrency_shouldCacheMetadataInRedis() throws Exception {
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isFalse();

        SystemAccountMetadata metadata = systemAccountMetadataProvider.getByCurrency(Currency.RUB);

        assertThat(metadata.id()).isNotNull();
        assertThat(metadata.accountType()).isEqualTo(AccountType.SYSTEM);
        assertThat(metadata.currency()).isEqualTo(Currency.RUB);
        assertThat(metadata.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(metadata.createdAt()).isNotNull();

        assertThat(redisTemplate.hasKey(CACHE_KEY)).isTrue();
        String cachedValue = redisTemplate.opsForValue().get(CACHE_KEY);
        JsonNode cachedMetadata = objectMapper.readTree(cachedValue);
        assertThat(cachedMetadata.path("id").asText()).isEqualTo(metadata.id().toString());
        assertThat(cachedMetadata.path("accountType").asText()).isEqualTo("SYSTEM");
        assertThat(cachedMetadata.path("currency").asText()).isEqualTo("RUB");
        assertThat(cachedMetadata.path("status").asText()).isEqualTo("ACTIVE");
        assertThat(cachedMetadata.path("createdAt").isTextual()).isTrue();

        Long ttlSeconds = redisTemplate.getExpire(CACHE_KEY, TimeUnit.SECONDS);
        assertThat(ttlSeconds).isPositive().isLessThanOrEqualTo(3600);
    }

    @Test
    void getByCurrency_shouldServeFromRedisWithoutQueryingDatabase() {
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isFalse();

        SystemAccountMetadata firstResult = systemAccountMetadataProvider.getByCurrency(Currency.RUB);
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isTrue();

        clearInvocations(accountRepository);

        SystemAccountMetadata secondResult = systemAccountMetadataProvider.getByCurrency(Currency.RUB);

        assertThat(secondResult).isEqualTo(firstResult);
        verifyNoInteractions(accountRepository);
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isTrue();
    }
}
