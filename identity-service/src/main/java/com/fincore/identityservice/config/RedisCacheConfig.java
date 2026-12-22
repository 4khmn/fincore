package com.fincore.identityservice.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.identityservice.cache.CacheNames;
import com.fincore.identityservice.dto.profile.ProfileMajorResponseDto;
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

    private static final String KEY_PREFIX = "fincore:identity:";

    @Bean
    public RedisCacheManager redisCacheManager(
            RedisConnectionFactory connectionFactory,
            ObjectMapper objectMapper,
            @Value("${app.cache.profiles-ttl}") Duration profilesTtl
    ) {
        RedisCacheConfiguration baseConfiguration = RedisCacheConfiguration.defaultCacheConfig()
                .computePrefixWith(cacheName -> KEY_PREFIX + cacheName + ":")
                .disableCachingNullValues();

        var profileSerializer = new Jackson2JsonRedisSerializer<>(objectMapper, ProfileMajorResponseDto.class);
        RedisCacheConfiguration profilesConfiguration = baseConfiguration
                .entryTtl(profilesTtl)
                .serializeValuesWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(profileSerializer)
                );

        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(baseConfiguration)
                .withCacheConfiguration(CacheNames.PROFILES, profilesConfiguration)
                .build();
    }
}
