package com.fincore.ledgerservice;

import com.fincore.ledgerservice.exchange.client.ExchangeRateClient;
import com.fincore.ledgerservice.exchange.service.ExchangeRateWriter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class LedgerServiceApplicationTests {

    @MockitoBean
    private ExchangeRateClient exchangeRateClient;

    @MockitoBean
    private ExchangeRateWriter exchangeRateWriter;

    @Test
    void contextLoads() {
    }

}
