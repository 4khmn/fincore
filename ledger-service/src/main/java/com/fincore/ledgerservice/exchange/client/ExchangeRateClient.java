package com.fincore.ledgerservice.exchange.client;

import com.fincore.ledgerservice.exchange.dto.SourceExchangeRatesResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(
        name = "exchangeRateClient",
        url = "https://api.exchangerate.fun"
)
public interface ExchangeRateClient {

    @GetMapping("/latest")
    SourceExchangeRatesResponse getLatestRates(
            @RequestParam("base") String base
    );
}