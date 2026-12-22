package com.fincore.ledgerservice;

import com.fincore.ledgerservice.scheduler.SchedulingConfig;
import com.fincore.ledgerservice.exchange.config.ExchangeRateConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ProfileTest {

    @Autowired
    private Environment environment;

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    void testProfileIsActive() {
        assertThat(environment.acceptsProfiles(Profiles.of("test"))).isTrue();
    }

    @Test
    void testProfileDisablesSchedulersAndExternalCalls() {
        assertThat(environment.getProperty("app.scheduling.enabled", Boolean.class)).isFalse();
        assertThat(environment.getProperty("app.external-calls.enabled", Boolean.class)).isFalse();
        assertThat(applicationContext.getBeansOfType(SchedulingConfig.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(ExchangeRateConfig.class)).isEmpty();
    }
}
