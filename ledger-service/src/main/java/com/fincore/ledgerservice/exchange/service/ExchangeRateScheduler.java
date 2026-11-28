package com.fincore.ledgerservice.exchange.service;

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
        log.info("Starting scheduled exchange rates update");
        exchangeRateService.updateRates();
    }
}