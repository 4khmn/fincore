package com.fincore.gateway;

import com.fincore.gateway.config.RateLimiterProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ProfileTest {

    @Autowired
    private Environment environment;

    @Autowired
    private RateLimiterProperties rateLimiterProperties;

    @Test
    void testProfileIsActive() {
        assertThat(environment.acceptsProfiles(Profiles.of("test"))).isTrue();
    }

    @Test
    void testProfileDisablesRateLimiter() {
        assertThat(environment.getProperty("ratelimit.enabled", Boolean.class)).isFalse();
        assertThat(rateLimiterProperties.isEnabled()).isFalse();
    }
}
