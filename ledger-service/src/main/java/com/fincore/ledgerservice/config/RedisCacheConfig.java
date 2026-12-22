package com.fincore.ledgerservice.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.ledgerservice.cache.CacheNames;
import com.fincore.ledgerservice.dto.SystemAccountMetadata;
import com.fincore.ledgerservice.exchange.dto.ExchangeRateSnapshot;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;

import java.time.Duration;

@Configuration
@EnableCaching
public class RedisCacheConfig {

    private static final String KEY_PREFIX = "fincore:ledger:";

    @Bean
    public RedisCacheManager redisCacheManager(
            RedisConnectionFactory connectionFactory,
            ObjectMapper objectMapper,
            @Value("${app.cache.exchange-rates-ttl}") Duration exchangeRatesTtl,
            @Value("${app.cache.system-accounts-ttl}") Duration systemAccountsTtl
    ) {
        RedisCacheConfiguration baseConfiguration = RedisCacheConfiguration.defaultCacheConfig()
                .computePrefixWith(cacheName -> KEY_PREFIX + cacheName + ":")
                .disableCachingNullValues();

        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(baseConfiguration)
                .withCacheConfiguration(
                        CacheNames.EXCHANGE_RATES,
                        cacheConfiguration(baseConfiguration, objectMapper, ExchangeRateSnapshot.class, exchangeRatesTtl)
                )
                .withCacheConfiguration(
                        CacheNames.SYSTEM_ACCOUNTS,
                        cacheConfiguration(baseConfiguration, objectMapper, SystemAccountMetadata.class, systemAccountsTtl)
                )
                .build();
    }

    private <T> RedisCacheConfiguration cacheConfiguration(
            RedisCacheConfiguration baseConfiguration,
            ObjectMapper objectMapper,
            Class<T> valueType,
            Duration ttl
    ) {
        var serializer = new Jackson2JsonRedisSerializer<>(objectMapper, valueType);
        return baseConfiguration
                .entryTtl(ttl)
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(serializer));
    }
}
