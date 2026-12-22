package com.fincore.transferservice.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.ledger.grpc.v1.AccountSnapshot;
import com.fincore.ledger.grpc.v1.CheckAccountsResponse;
import com.fincore.ledger.grpc.v1.ExecuteTransferResponse;
import com.fincore.transferservice.client.LedgerGrpcClient;
import com.fincore.transferservice.dto.ScheduledTransferCommandDto;
import com.fincore.transferservice.dto.TopUpEventDto;
import com.fincore.transferservice.entity.Operation;
import com.fincore.transferservice.entity.ScheduledTransferExecution;
import com.fincore.transferservice.entity.enums.OperationStatus;
import com.fincore.transferservice.entity.enums.OperationType;
import com.fincore.transferservice.entity.enums.TransferStatus;
import com.fincore.transferservice.repository.OperationRepository;
import com.fincore.transferservice.repository.ScheduledTransferExecutionRepository;
import com.fincore.transferservice.repository.TransferRepository;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TransferKafkaIT extends BaseIT {

    private static final String TOP_UP_TOPIC = "top-up-events";
    private static final String COMMAND_TOPIC = "scheduler.transfer.commands";
    private static final String RESULT_TOPIC = "transfer.scheduled.results";

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private ScheduledTransferExecutionRepository executionRepository;

    @Autowired
    private TransferRepository transferRepository;

    @MockitoBean
    private LedgerGrpcClient ledgerGrpcClient;

    @Test
    @Sql("/sql/cleanup.sql")
    void topUpEvent_shouldBeConsumedAndSavedAsOperation() throws Exception {
        UUID transactionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        TopUpEventDto event = new TopUpEventDto(
                transactionId,
                accountId,
                12_500L,
                "RUB",
                "COMPLETED",
                LocalDateTime.now().withNano(0)
        );

        sendKafkaMessage(TOP_UP_TOPIC, transactionId.toString(), objectMapper.writeValueAsString(event));

        await().atMost(30, TimeUnit.SECONDS).untilAsserted(() -> {
            assertThat(operationRepository.findByReferenceId(transactionId)).isPresent();
            Operation operation = operationRepository.findByReferenceId(transactionId).orElseThrow();
            assertThat(operation.getSenderAccountId()).isNull();
            assertThat(operation.getReceiverAccountId()).isEqualTo(accountId);
            assertThat(operation.getOperationType()).isEqualTo(OperationType.TOP_UP);
            assertThat(operation.getStatus()).isEqualTo(OperationStatus.COMPLETED);
            assertThat(operation.getAmountMinor()).isEqualTo(12_500L);
            assertThat(operation.getCurrency()).isEqualTo("RUB");
        });
    }

    @Test
    @Sql("/sql/cleanup.sql")
    void scheduledTransferCommand_shouldBeConsumedAndResultPublished() throws Exception {
        UUID fromAccountId = UUID.randomUUID();
        UUID toAccountId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID scheduleId = UUID.randomUUID();
        UUID executionId = UUID.randomUUID();
        String executionKey = scheduleId + ":" + System.currentTimeMillis();

        AccountSnapshot fromAccount = AccountSnapshot.newBuilder()
                .setAccountId(fromAccountId.toString())
                .setOwnerUserId(ownerId.toString())
                .setCurrency("RUB")
                .setExists(true)
                .build();
        AccountSnapshot toAccount = AccountSnapshot.newBuilder()
                .setAccountId(toAccountId.toString())
                .setOwnerUserId(ownerId.toString())
                .setCurrency("RUB")
                .setExists(true)
                .build();

        when(ledgerGrpcClient.checkAccounts(fromAccountId, toAccountId))
                .thenReturn(CheckAccountsResponse.newBuilder()
                        .setFromAccount(fromAccount)
                        .setToAccount(toAccount)
                        .build());
        when(ledgerGrpcClient.executeTransfer(any(), any(), any(), anyLong(), anyString()))
                .thenReturn(ExecuteTransferResponse.newBuilder().setSuccess(true).build());

        ScheduledTransferCommandDto command = new ScheduledTransferCommandDto(
                executionId,
                executionKey,
                scheduleId,
                fromAccountId,
                toAccountId,
                10_000L,
                "RUB"
        );

        String traceId = "transfer-trace-id";
        String spanId = "transfer-span-id";
        sendKafkaMessage(COMMAND_TOPIC, executionKey, objectMapper.writeValueAsString(command), traceId, spanId);

        await().atMost(30, TimeUnit.SECONDS).untilAsserted(() ->
                assertThat(executionRepository.findByExecutionKey(executionKey)).isPresent()
        );

        try (KafkaConsumer<String, String> consumer = createKafkaConsumer()) {
            consumer.subscribe(List.of(RESULT_TOPIC));
            ConsumerRecord<String, String> record = awaitKafkaRecord(consumer, executionKey);

            JsonNode result = objectMapper.readTree(record.value());
            assertThat(result.path("executionId").asText()).isEqualTo(executionId.toString());
            assertThat(result.path("executionKey").asText()).isEqualTo(executionKey);
            assertThat(result.path("scheduleId").asText()).isEqualTo(scheduleId.toString());
            assertThat(result.path("fromAccountId").asText()).isEqualTo(fromAccountId.toString());
            assertThat(result.path("toAccountId").asText()).isEqualTo(toAccountId.toString());
            assertThat(result.path("status").asText()).isEqualTo("COMPLETED");
            assertThat(result.path("transferId").asText()).isNotBlank();
            assertTraceHeaders(record, traceId, spanId);
        }

        ScheduledTransferExecution execution = executionRepository.findByExecutionKey(executionKey).orElseThrow();
        assertThat(execution.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(execution.getTransferId()).isNotNull();
        assertThat(transferRepository.findById(execution.getTransferId())).isPresent();
    }
}
