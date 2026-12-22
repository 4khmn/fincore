package com.fincore.ledgerservice.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.ledgerservice.cache.CacheNames;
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
            @Value("${app.cache.exchange-rates-ttl}") Duration exchangeRatesTtl
    ) {
        RedisCacheConfiguration baseConfiguration = RedisCacheConfiguration.defaultCacheConfig()
                .computePrefixWith(cacheName -> KEY_PREFIX + cacheName + ":")
                .disableCachingNullValues();

        var snapshotSerializer = new Jackson2JsonRedisSerializer<>(objectMapper, ExchangeRateSnapshot.class);

        RedisCacheConfiguration exchangeRatesConfiguration = baseConfiguration
                .entryTtl(exchangeRatesTtl)
                .serializeValuesWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(snapshotSerializer)
                );

        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(baseConfiguration)
                .withCacheConfiguration(CacheNames.EXCHANGE_RATES, exchangeRatesConfiguration)
                .build();
    }
}
