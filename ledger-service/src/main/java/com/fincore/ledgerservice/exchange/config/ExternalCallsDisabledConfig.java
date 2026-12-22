package com.fincore.ledgerservice.exchange.config;

import com.fincore.ledgerservice.exchange.client.ExchangeRateClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Оставляет {@link ExchangeRateClient} в контексте, когда внешние вызовы отключены,
 * чтобы {@code ExchangeRateService} продолжал работать для операций с БД.
 * Любой реальный вызов внешнего API в этом режиме завершается ошибкой.
 */
@Configuration
@ConditionalOnProperty(name = "app.external-calls.enabled", havingValue = "false")
public class ExternalCallsDisabledConfig {

    @Bean
    public ExchangeRateClient exchangeRateClient() {
        return base -> {
            throw new IllegalStateException("External exchange rate API is disabled");
        };
    }
}
