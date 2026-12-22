package com.fincore.ledgerservice.scheduler;

import com.fincore.ledgerservice.exchange.service.ExchangeRateService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ExchangeRateSchedulerTest {

    @Mock
    private ExchangeRateService exchangeRateService;

    @InjectMocks
    private ExchangeRateScheduler exchangeRateScheduler;

    @Test
    void updateExchangeRates_ShouldInvokeService() {

        exchangeRateScheduler.updateExchangeRates();

        verify(exchangeRateService).updateRates();
    }
}
