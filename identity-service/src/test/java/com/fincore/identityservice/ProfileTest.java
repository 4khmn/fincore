package com.fincore.identityservice;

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

    @Test
    void testProfileIsActive() {
        assertThat(environment.acceptsProfiles(Profiles.of("test"))).isTrue();
    }
}
