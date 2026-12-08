package com.fincore.transferservice.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.transferservice.dto.TopUpEventDto;
import com.fincore.transferservice.entity.Operation;
import com.fincore.transferservice.repository.OperationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class TransferServiceIntegrationTest extends BaseIT {

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testKafkaTopUpConsumerIntegration() throws Exception {
        UUID transactionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        TopUpEventDto eventDto = new TopUpEventDto(
                transactionId,
                accountId,
                5000L,
                "RUB",
                "COMPLETED",
                LocalDateTime.now()
        );

        String messageJson = objectMapper.writeValueAsString(eventDto);

        kafkaTemplate.send("top-up-events", messageJson).get(5, TimeUnit.SECONDS);

        await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> {
            Optional<Operation> operationOpt = operationRepository.findByReferenceId(transactionId);
            assertThat(operationOpt).isPresent();
            Operation operation = operationOpt.get();
            assertThat(operation.getReceiverAccountId()).isEqualTo(accountId);
            assertThat(operation.getAmountMinor()).isEqualTo(5000L);
            assertThat(operation.getCurrency()).isEqualTo("RUB");
        });
    }
}
