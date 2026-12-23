package com.fincore.transferservice.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.ledger.grpc.v1.AccountSnapshot;
import com.fincore.ledger.grpc.v1.CheckAccountsResponse;
import com.fincore.transferservice.client.LedgerGrpcClient;
import com.fincore.transferservice.dto.CreateTransferRequestDto;
import com.fincore.transferservice.dto.ScheduledTransferCommandDto;
import com.fincore.transferservice.dto.TransferMajorResponseDto;
import com.fincore.transferservice.entity.ScheduledTransferExecution;
import com.fincore.transferservice.entity.enums.TransferStatus;
import com.fincore.transferservice.logging.TraceContext;
import com.fincore.transferservice.repository.ScheduledTransferExecutionRepository;
import com.fincore.transferservice.service.TransferService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledTransferConsumer {

    private final TransferService transferService;
    private final LedgerGrpcClient ledgerGrpcClient;
    private final ScheduledTransferExecutionRepository executionRepository;
    private final ScheduledTransferResultPublisher resultPublisher;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = "scheduler.transfer.commands", groupId = "transfer-service-group")
    @Transactional
    public void consumeScheduledTransfer(ConsumerRecord<String, String> record) {
        String message = record.value();
        log.info("Received Kafka message from topic: {}, partition: {}, offset: {}, key: {}, traceId: {}, payload: {}",
                record.topic(), record.partition(), record.offset(), record.key(), TraceContext.getTraceId(), message);
        try {
            ScheduledTransferCommandDto command = parseCommand(message);

            // Идемпотентность по executionKey: если такой запуск уже обрабатывался, не повторяем перевод
            if (executionRepository.existsByExecutionKey(command.executionKey())) {
                log.info("Execution with key {} already processed, skipping duplicate", command.executionKey());
                return;
            }

            // Проверяем счета через Ledger gRPC: получаем владельцев и валюты
            CheckAccountsResponse accounts = ledgerGrpcClient.checkAccounts(
                    command.fromAccountId(),
                    command.toAccountId()
            );

            AccountSnapshot fromAcc = accounts.getFromAccount();
            AccountSnapshot toAcc = accounts.getToAccount();

            if (!fromAcc.getExists()) {
                throw new IllegalArgumentException("From account not found: " + command.fromAccountId());
            }
            if (!toAcc.getExists()) {
                throw new IllegalArgumentException("To account not found: " + command.toAccountId());
            }

            UUID ownerUserId = UUID.fromString(fromAcc.getOwnerUserId());
            UUID receiverUserId = UUID.fromString(toAcc.getOwnerUserId());

            // Конвертируем amountMinor в BigDecimal для CreateTransferRequestDto
            BigDecimal amount = BigDecimal.valueOf(command.amountMinor(), 2);

            CreateTransferRequestDto requestDto = new CreateTransferRequestDto(
                    command.fromAccountId(),
                    command.toAccountId(),
                    receiverUserId,
                    amount,
                    "Scheduled transfer execution: " + command.executionId()
            );

            // executionKey превращаем в детерминированный UUID для ключа идемпотентности перевода
            UUID idempotencyKey = UUID.nameUUIDFromBytes(command.executionKey().getBytes());

            TransferMajorResponseDto result = transferService.createTransfer(
                    requestDto,
                    idempotencyKey,
                    ownerUserId
            );

            // Фиксируем выполнение запланированного перевода
            ScheduledTransferExecution execution = ScheduledTransferExecution.builder()
                    .executionKey(command.executionKey())
                    .transferId(result.id())
                    .status(result.status() == TransferStatus.COMPLETED
                            ? TransferStatus.COMPLETED : TransferStatus.FAILED)
                    .createdAt(LocalDateTime.now())
                    .build();
            executionRepository.save(execution);

            // Публикуем событие результата обратно в Scheduler Service
            resultPublisher.publishResult(
                    command.executionId(),
                    command.executionKey(),
                    command.scheduleId(),
                    command.fromAccountId(),
                    command.toAccountId(),
                    result.amount(),
                    result.currency().name(),
                    result.status().name(),
                    null,
                    result.id()
            );

            log.info("Successfully processed scheduled transfer command for executionKey: {}, traceId: {}",
                    command.executionKey(), TraceContext.getTraceId());
        } catch (Exception e) {
            log.error("Failed to process scheduled transfer command: {}", message, e);
            // Пытаемся опубликовать событие о неудаче, чтобы Scheduler мог обновить статус
            try {
                ScheduledTransferCommandDto command = parseCommand(message);
                resultPublisher.publishResult(
                        command.executionId(),
                        command.executionKey(),
                        command.scheduleId(),
                        command.fromAccountId(),
                        command.toAccountId(),
                        BigDecimal.valueOf(command.amountMinor(), 2),
                        command.currency(),
                        TransferStatus.FAILED.name(),
                        e.getMessage(),
                        null
                );
            } catch (Exception ex) {
                log.error("Failed to parse command for failure notification", ex);
            }
        } finally {
            log.info("Finished processing Kafka message from topic: {}, key: {}, traceId: {}",
                    record.topic(), record.key(), TraceContext.getTraceId());
        }
    }

    private ScheduledTransferCommandDto parseCommand(String raw) {
        try {
            return objectMapper.readValue(raw, ScheduledTransferCommandDto.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to parse scheduled transfer command: " + e.getMessage(), e);
        }
    }
}
