package com.fincore.ledgerservice;

import com.fincore.ledgerservice.exchange.client.ExchangeRateClient;
import com.fincore.ledgerservice.exchange.service.ExchangeRateWriter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

@SpringBootTest
class LedgerServiceApplicationTests {

    @MockBean
    private ExchangeRateClient exchangeRateClient;

    @MockBean
    private ExchangeRateWriter exchangeRateWriter;

    @Test
    void contextLoads() {
    }

}
