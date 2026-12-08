package com.fincore.transferservice.integration;

import com.fincore.transferservice.client.LedgerGrpcClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class OperationControllerIT extends BaseIT {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LedgerGrpcClient ledgerGrpcClient;

    @Test
    @Sql("/sql/operation/init_operations.sql")
    void getUserOperations_shouldReturnPage() throws Exception {
        String userId = "123e4567-e89b-12d3-a456-426614174999";
        UUID accountId = UUID.fromString("123e4567-e89b-12d3-a456-426614174111");

        when(ledgerGrpcClient.getAccountsByOwner(UUID.fromString(userId)))
                .thenReturn(List.of(accountId));

        String expectedJson = Files.readString(Path.of("src/test/resources/json/operation/operations_page_response.json"));

        mockMvc.perform(get("/api/v1/operations")
                        .with(jwt().jwt(jwt -> jwt.subject(userId))))
                .andExpect(status().isOk())
                .andExpect(content().json(expectedJson));
    }
}
