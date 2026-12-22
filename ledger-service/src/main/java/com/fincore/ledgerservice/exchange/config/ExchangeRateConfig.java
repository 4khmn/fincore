package com.fincore.ledgerservice.exchange.config;

import com.fincore.ledgerservice.exchange.client.ExchangeRateClient;
import com.fincore.ledgerservice.exchange.service.ExchangeRateService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@EnableFeignClients(clients = ExchangeRateClient.class)
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.external-calls.enabled", havingValue = "true", matchIfMissing = true)
public class ExchangeRateConfig {

    private final ExchangeRateService exchangeRateService;

    @Bean
    public CommandLineRunner initializeExchangeRates() {
        return args -> exchangeRateService.initializeRates();
    }
}