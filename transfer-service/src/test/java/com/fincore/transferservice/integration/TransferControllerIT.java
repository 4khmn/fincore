package com.fincore.transferservice.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.transferservice.dto.CreateTransferRequestDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class TransferControllerIT extends BaseIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @Sql("/sql/transfer/init_transfers.sql")
    void getTransferById_shouldReturnTransfer() throws Exception {
        UUID transferId = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
        String userId = "123e4567-e89b-12d3-a456-426614174999";

        String expectedJson = Files.readString(Path.of("src/test/resources/json/transfer/transfer_response.json"));

        mockMvc.perform(get("/api/v1/transfers/{id}", transferId)
                        .with(jwt().jwt(jwt -> jwt.subject(userId))))
                .andExpect(status().isOk())
                .andExpect(content().json(expectedJson));
    }

    @Test
    void createTransfer_shouldFail_whenSameAccount() throws Exception {
        UUID accountId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();

        CreateTransferRequestDto requestDto = new CreateTransferRequestDto(
                accountId, accountId, userId, BigDecimal.valueOf(100.00), "Same account test"
        );

        mockMvc.perform(post("/api/v1/transfers")
                        .with(jwt().jwt(jwt -> jwt.subject(userId.toString())))
                        .header("Idempotency-Key", idempotencyKey.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestDto)))
                .andExpect(status().isBadRequest());
    }
}
