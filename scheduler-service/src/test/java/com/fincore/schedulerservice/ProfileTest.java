package com.fincore.schedulerservice;

import com.fincore.schedulerservice.scheduler.SchedulingConfig;
import org.junit.jupiter.api.Test;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ProfileTest {

    @Autowired
    private Environment environment;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private Scheduler scheduler;

    @Autowired
    private KafkaListenerEndpointRegistry kafkaListenerEndpointRegistry;

    @Test
    void testProfileIsActive() {
        assertThat(environment.acceptsProfiles(Profiles.of("test"))).isTrue();
    }

    @Test
    void testProfileDisablesSchedulersAndKafkaListeners() throws SchedulerException {
        assertThat(environment.getProperty("app.scheduling.enabled", Boolean.class)).isFalse();
        assertThat(environment.getProperty("spring.quartz.auto-startup", Boolean.class)).isFalse();
        assertThat(environment.getProperty("spring.kafka.listener.auto-startup", Boolean.class)).isFalse();
        assertThat(scheduler.isStarted()).isFalse();
        assertThat(applicationContext.getBeansOfType(SchedulingConfig.class)).isEmpty();
        assertThat(kafkaListenerEndpointRegistry.getListenerContainers())
                .isNotEmpty()
                .allMatch(container -> !container.isRunning());
    }
}
