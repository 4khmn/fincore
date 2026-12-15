package com.fincore.gateway.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "ratelimit")
public class RateLimiterProperties {

    private static final Logger log = LoggerFactory.getLogger(RateLimiterProperties.class);

    private boolean enabled;
    private int capacity ;
    private String keyResolver;

    @PostConstruct
    public void logConfig() {
        log.info("RateLimiterProperties loaded: enabled={}, capacity={}, keyResolver={}",
                enabled, capacity, keyResolver);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getCapacity() {
        return capacity;
    }

    public void setCapacity(int capacity) {
        this.capacity = capacity;
    }

    public String getKeyResolver() {
        return keyResolver;
    }

    public void setKeyResolver(String keyResolver) {
        this.keyResolver = keyResolver;
    }
}
