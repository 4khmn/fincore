package com.fincore.ledgerservice.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.ledgerservice.dto.AccountCreateDto;
import com.fincore.ledgerservice.dto.AccountResponseDto;
import com.fincore.ledgerservice.dto.TopUpRequestDto;
import com.fincore.ledgerservice.dto.TopUpResponseDto;
import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.logging.TraceContext;
import com.fincore.ledgerservice.repository.OutboxEventRepository;
import com.fincore.ledgerservice.scheduler.OutboxScheduler;
import com.fincore.ledgerservice.service.AccountService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class OutboxKafkaIT extends BaseIT {

    private static final String TOP_UP_TOPIC = "top-up-events";

    @Autowired
    private AccountService accountService;

    @Autowired
    private OutboxScheduler outboxScheduler;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void topUpOutboxEvent_shouldBePublishedToKafka() throws Exception {
        UUID ownerId = UUID.randomUUID();
        AccountResponseDto account = accountService.createAccount(new AccountCreateDto(Currency.RUB), ownerId);

        String traceId = "ledger-trace-id";
        String spanId = "ledger-span-id";
        TopUpResponseDto topUp;
        TraceContext.putTraceId(traceId);
        TraceContext.putSpanId(spanId);
        try {
            topUp = accountService.topUp(
                    account.id(),
                    ownerId,
                    new TopUpRequestDto("100.00"),
                    UUID.randomUUID()
            );
        } finally {
            TraceContext.clear();
        }

        TraceContext.putTraceId("scheduler-trace-id");
        TraceContext.putSpanId("scheduler-span-id");
        try {
            outboxScheduler.processOutboxEvents();
        } finally {
            TraceContext.clear();
        }

        try (KafkaConsumer<String, String> consumer = createKafkaConsumer()) {
            consumer.subscribe(List.of(TOP_UP_TOPIC));
            ConsumerRecord<String, String> record = awaitKafkaRecord(consumer, account.id().toString());

            JsonNode payload = objectMapper.readTree(record.value());
            assertThat(payload.path("transactionId").asText()).isEqualTo(topUp.transactionId().toString());
            assertThat(payload.path("accountId").asText()).isEqualTo(account.id().toString());
            assertThat(payload.path("amountMinor").asLong()).isEqualTo(10_000L);
            assertThat(payload.path("currency").asText()).isEqualTo("RUB");
            assertThat(payload.path("status").asText()).isEqualTo("COMPLETED");
            assertTraceHeaders(record, traceId, spanId);
        }

        assertThat(outboxEventRepository.findByProcessedFalse(PageRequest.of(0, 50))).isEmpty();
    }
}
