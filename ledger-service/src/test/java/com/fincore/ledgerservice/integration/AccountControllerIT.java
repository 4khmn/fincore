package com.fincore.ledgerservice.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.ledgerservice.dto.AccountCreateDto;
import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.exchange.client.ExchangeRateClient;
import com.fincore.ledgerservice.exchange.dto.SourceExchangeRatesResponse;
import com.fincore.ledgerservice.exchange.service.ExchangeRateScheduler;
import com.fincore.ledgerservice.service.OutboxScheduler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class AccountControllerIT extends BaseIT {

    @MockitoBean
    private ExchangeRateClient exchangeRateClient;

    @MockitoBean
    private ExchangeRateScheduler exchangeRateScheduler;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        SourceExchangeRatesResponse response = new SourceExchangeRatesResponse(
                System.currentTimeMillis() / 1000,
                "USD",
                Map.of("RUB", new BigDecimal("90.00"), "EUR", new BigDecimal("0.92"))
        );
        when(exchangeRateClient.getLatestRates("USD")).thenReturn(response);
    }

    @Test
    @Sql("/sql/account/init_accounts.sql")
    void getAccountById_shouldReturnAccount() throws Exception {
        UUID accountId = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
        String userId = "123e4567-e89b-12d3-a456-426614174999";

        String expectedJson = Files.readString(Path.of("src/test/resources/json/account/account_response.json"));

        mockMvc.perform(get("/api/v1/accounts/{id}", accountId)
                        .with(jwt().jwt(jwt -> jwt.subject(userId))))
                .andExpect(status().isOk())
                .andExpect(content().json(expectedJson));
    }

    @Test
    void createAccount_shouldReturnCreatedAccount() throws Exception {
        String userId = UUID.randomUUID().toString();
        AccountCreateDto requestDto = new AccountCreateDto(Currency.RUB);

        mockMvc.perform(post("/api/v1/accounts")
                        .with(jwt().jwt(jwt -> jwt.subject(userId)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestDto)))
                .andExpect(status().isCreated())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON));
    }
}
