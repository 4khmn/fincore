package com.fincore.transferservice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ProfileTest {

    @Autowired
    private Environment environment;

    @Autowired
    private KafkaListenerEndpointRegistry kafkaListenerEndpointRegistry;

    @Test
    void testProfileIsActive() {
        assertThat(environment.acceptsProfiles(Profiles.of("test"))).isTrue();
    }

    @Test
    void testProfileDisablesKafkaListeners() {
        assertThat(environment.getProperty("spring.kafka.listener.auto-startup", Boolean.class)).isFalse();
        assertThat(kafkaListenerEndpointRegistry.getListenerContainers())
                .isNotEmpty()
                .allMatch(container -> !container.isRunning());
    }
}
