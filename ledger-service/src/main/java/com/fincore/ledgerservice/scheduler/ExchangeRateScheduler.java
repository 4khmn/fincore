package com.fincore.ledgerservice.scheduler;

import com.fincore.ledgerservice.exchange.service.ExchangeRateService;
import com.fincore.ledgerservice.logging.TraceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class ExchangeRateScheduler {

    private final ExchangeRateService exchangeRateService;

    @Scheduled(cron = "0 5 * * * *")
    public void updateExchangeRates() {
        log.info("Starting scheduled exchange rates update, traceId: {}", TraceContext.getTraceId());
        exchangeRateService.updateRates();
        log.info("Scheduled exchange rates update completed successfully, traceId: {}", TraceContext.getTraceId());
    }
}