package com.fincore.transferservice.integration;

import com.fincore.ledger.grpc.v1.AccountSnapshot;
import com.fincore.ledger.grpc.v1.CheckAccountsResponse;
import com.fincore.ledger.grpc.v1.ExecuteTransferResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.transferservice.client.LedgerGrpcClient;
import com.fincore.transferservice.dto.CreateTransferRequestDto;
import com.fincore.transferservice.repository.OperationRepository;
import com.fincore.transferservice.repository.TransferRepository;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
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

    @Autowired
    private TransferRepository transferRepository;

    @Autowired
    private OperationRepository operationRepository;

    @MockitoBean
    private LedgerGrpcClient ledgerGrpcClient;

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
    @Sql("/sql/cleanup.sql")
    void createTransfer_shouldReturnCreatedTransfer() throws Exception {
        UUID fromAccountId = UUID.fromString("123e4567-e89b-12d3-a456-426614174111");
        UUID toAccountId = UUID.fromString("123e4567-e89b-12d3-a456-426614174222");
        UUID userId = UUID.fromString("123e4567-e89b-12d3-a456-426614174999");
        UUID idempotencyKey = UUID.randomUUID();

        AccountSnapshot fromAcc = AccountSnapshot.newBuilder()
                .setAccountId(fromAccountId.toString())
                .setOwnerUserId(userId.toString())
                .setCurrency("RUB")
                .setExists(true)
                .build();
        AccountSnapshot toAcc = AccountSnapshot.newBuilder()
                .setAccountId(toAccountId.toString())
                .setOwnerUserId(userId.toString())
                .setCurrency("RUB")
                .setExists(true)
                .build();

        when(ledgerGrpcClient.checkAccounts(fromAccountId, toAccountId))
                .thenReturn(CheckAccountsResponse.newBuilder()
                        .setFromAccount(fromAcc)
                        .setToAccount(toAcc)
                        .build());
        when(ledgerGrpcClient.executeTransfer(any(), any(), any(), anyLong(), anyString()))
                .thenReturn(ExecuteTransferResponse.newBuilder().setSuccess(true).build());

        CreateTransferRequestDto requestDto = new CreateTransferRequestDto(
                fromAccountId, toAccountId, userId, BigDecimal.valueOf(100.00), "Test transfer"
        );

        String expectedJson = Files.readString(Path.of("src/test/resources/json/transfer/transfer_created_response.json"));

        String responseBody = mockMvc.perform(post("/api/v1/transfers")
                        .with(jwt().jwt(jwt -> jwt.subject(userId.toString())))
                        .header("Idempotency-Key", idempotencyKey.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestDto)))
                .andExpect(status().isCreated())
                .andExpect(content().json(expectedJson, false))
                .andReturn().getResponse().getContentAsString();

        UUID createdId = UUID.fromString(objectMapper.readTree(responseBody).get("id").asText());

        assertThat(transferRepository.findById(createdId)).isPresent();
        assertThat(operationRepository.findByReferenceId(createdId)).isPresent();
    }

    @Test
    @Sql("/sql/cleanup.sql")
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

        assertThat(transferRepository.findAll()).isEmpty();
    }
}
