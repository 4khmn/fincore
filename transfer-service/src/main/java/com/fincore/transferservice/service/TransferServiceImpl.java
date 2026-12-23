package com.fincore.transferservice.service;

import com.fincore.ledger.grpc.v1.AccountSnapshot;
import com.fincore.ledger.grpc.v1.CheckAccountsResponse;
import com.fincore.ledger.grpc.v1.ExecuteTransferResponse;
import com.fincore.transferservice.client.LedgerGrpcClient;
import com.fincore.transferservice.dto.CreateTransferRequestDto;
import com.fincore.transferservice.dto.TransferMajorResponseDto;
import com.fincore.transferservice.entity.IdempotencyRecord;
import com.fincore.transferservice.entity.Operation;
import com.fincore.transferservice.entity.Transfer;
import com.fincore.transferservice.entity.TransferStatusHistory;
import com.fincore.transferservice.entity.enums.OperationStatus;
import com.fincore.transferservice.entity.enums.OperationType;
import com.fincore.transferservice.entity.enums.TransferStatus;
import com.fincore.transferservice.exception.CurrencyMismatchException;
import com.fincore.transferservice.exception.MissMatchIdempotencyKeyException;
import com.fincore.transferservice.exception.TransferRejectedException;
import com.fincore.transferservice.mapper.TransferMapper;
import com.fincore.transferservice.repository.IdempotencyRecordRepository;
import com.fincore.transferservice.repository.OperationRepository;
import com.fincore.transferservice.repository.TransferRepository;
import com.fincore.transferservice.repository.TransferStatusHistoryRepository;
import io.grpc.StatusRuntimeException;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class TransferServiceImpl implements TransferService {

    private final TransferRepository transferRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final TransferStatusHistoryRepository transferStatusHistoryRepository;
    private final OperationRepository operationRepository;
    private final TransferMapper mapper;
    private final LedgerGrpcClient ledgerGrpcClient;

    @Override
    @Transactional(readOnly = true)
    public TransferMajorResponseDto getTransferById(UUID id, UUID currentUserId) {
        log.info("Fetching transfer: {} for user: {}", id, currentUserId);
        Transfer transfer = transferRepository.findById(id).orElseThrow(
                () -> new EntityNotFoundException("Transfer with id" + id + " not found.")
        );
        validateReadTransferAccess(transfer, currentUserId);
        log.info("Successfully fetched transfer: {} for user: {}", id, currentUserId);
        return mapper.toMajorDto(transfer);
    }

    @Override
    public TransferMajorResponseDto createTransfer(CreateTransferRequestDto dto, UUID idempotencyKey, UUID ownerId) {
        log.info("Creating transfer for user: {}, fromAccountId: {}, toAccountId: {}, idempotencyKey: {}",
                ownerId, dto.fromAccountId(), dto.toAccountId(), idempotencyKey);
        validateCanCreateTransfer(dto, idempotencyKey);
        String requestHash = calculateRequestHash(dto);
        long amountMinor = toMinorUnits(dto.amount());

        Optional<TransferMajorResponseDto> existingResponse = findExistingTransfer(ownerId, idempotencyKey, requestHash);
        if (existingResponse.isPresent()) {
            log.info("Returning existing transfer: {} for idempotencyKey: {}",
                    existingResponse.get().id(), idempotencyKey);
            return existingResponse.get();
        }

        String currency = verifyAndResolveCurrency(dto, ownerId);

        try {
            Transfer transfer = createPendingTransferWithIdempotency(
                    ownerId, dto, amountMinor, currency, idempotencyKey, requestHash
            );
            TransferMajorResponseDto result = executeTransferInLedger(transfer, dto, amountMinor, currency);
            log.info("Transfer: {} processed for user: {}, status: {}",
                    result.id(), ownerId, result.status());
            return result;
        } catch (DataIntegrityViolationException ex) {
            log.warn("Concurrent transfer creation detected for idempotencyKey: {}, returning existing transfer",
                    idempotencyKey);
            return findExistingTransfer(ownerId, idempotencyKey, requestHash)
                    .orElseThrow(() -> ex);
        }
    }

    private Optional<TransferMajorResponseDto> findExistingTransfer(
            UUID ownerId,
            UUID idempotencyKey,
            String requestHash
    ) {
        return idempotencyRecordRepository.findByUserIdAndIdempotencyKey(ownerId, idempotencyKey)
                .map(record -> {
                    validateSameHash(record, requestHash);
                    return mapper.toMajorDto(record.getTransfer());
                });
    }

    private String verifyAndResolveCurrency(CreateTransferRequestDto dto, UUID ownerId) {
        CheckAccountsResponse accountsResponse = ledgerGrpcClient.checkAccounts(
                dto.fromAccountId(),
                dto.toAccountId()
        );

        AccountSnapshot fromAcc = accountsResponse.getFromAccount();
        AccountSnapshot toAcc = accountsResponse.getToAccount();

        if (!fromAcc.getExists() || !toAcc.getExists()) {
            throw new EntityNotFoundException("One or both accounts not found");
        }

        if (!ownerId.toString().equals(fromAcc.getOwnerUserId())) {
            throw new AccessDeniedException("Sender does not own source account");
        }

        if (!fromAcc.getCurrency().equals(toAcc.getCurrency())) {
            throw new CurrencyMismatchException("Account currencies do not match");
        }

        return fromAcc.getCurrency();
    }

    private TransferMajorResponseDto executeTransferInLedger(
            Transfer transfer,
            CreateTransferRequestDto dto,
            long amountMinor,
            String currency
    ) {
        markProcessing(transfer);

        try {
            ExecuteTransferResponse execResponse = ledgerGrpcClient.executeTransfer(
                    transfer.getId(),
                    dto.fromAccountId(),
                    dto.toAccountId(),
                    amountMinor,
                    currency
            );

            if (execResponse.getSuccess()) {
                log.info("Ledger completed transfer: {}", transfer.getId());
                return markCompleted(transfer);
            }

            String errorMessage = execResponse.getErrorMessage().isBlank()
                    ? "Transfer rejected by ledger"
                    : execResponse.getErrorMessage();
            log.warn("Ledger rejected transfer: {}, reason: {}", transfer.getId(), errorMessage);
            markFailed(transfer, errorMessage);
            throw new TransferRejectedException(errorMessage);
        } catch (StatusRuntimeException ex) {
            log.warn("gRPC error while executing transfer {}: {}", transfer.getId(), ex.getMessage());
            return mapper.toMajorDto(transfer);
        }
    }

    private Transfer createPendingTransferWithIdempotency(
            UUID ownerId,
            CreateTransferRequestDto dto,
            long amountMinor,
            String currency,
            UUID idempotencyKey,
            String requestHash
    ) {
        Transfer transfer = mapper.toEntity(dto);
        transfer.setSenderUserId(ownerId);
        transfer.setAmountMinor(amountMinor);
        transfer.setCurrency(currency);
        transfer.setStatus(TransferStatus.PENDING);
        transfer.setCreatedAt(LocalDateTime.now());

        transfer = transferRepository.save(transfer);

        saveStatusHistory(transfer, TransferStatus.PENDING, "Transfer created");
        saveOperationRecord(transfer);

        IdempotencyRecord record = IdempotencyRecord.builder()
                .userId(ownerId)
                .idempotencyKey(idempotencyKey)
                .requestHash(requestHash)
                .transfer(transfer)
                .createdAt(LocalDateTime.now())
                .build();

        idempotencyRecordRepository.save(record);

        return transfer;
    }

    private void saveOperationRecord(Transfer transfer) {
        Operation operation = Operation.builder()
                .id(UUID.randomUUID())
                .senderAccountId(transfer.getFromAccountId())
                .receiverAccountId(transfer.getToAccountId())
                .operationType(OperationType.TRANSFER)
                .status(OperationStatus.PENDING)
                .amountMinor(transfer.getAmountMinor())
                .currency(transfer.getCurrency())
                .referenceId(transfer.getId())
                .createdAt(OffsetDateTime.of(transfer.getCreatedAt(), ZoneOffset.UTC))
                .build();

        operationRepository.save(operation);
    }

    private void markProcessing(Transfer transfer) {
        transfer.setStatus(TransferStatus.PROCESSING);
        transfer.setUpdatedAt(LocalDateTime.now());
        transferRepository.save(transfer);

        saveStatusHistory(transfer, TransferStatus.PROCESSING, "Sending transfer to ledger");
        updateOperationStatus(transfer.getId(), OperationStatus.PROCESSING);
    }

    private TransferMajorResponseDto markCompleted(Transfer transfer) {
        transfer.setStatus(TransferStatus.COMPLETED);
        transfer.setUpdatedAt(LocalDateTime.now());
        Transfer saved = transferRepository.save(transfer);

        saveStatusHistory(saved, TransferStatus.COMPLETED, "Completed by ledger");
        updateOperationStatus(transfer.getId(), OperationStatus.COMPLETED);

        return mapper.toMajorDto(saved);
    }

    private void markFailed(Transfer transfer, String reason) {
        transfer.setStatus(TransferStatus.FAILED);
        transfer.setUpdatedAt(LocalDateTime.now());
        transferRepository.save(transfer);

        String safeReason = (reason == null || reason.isBlank())
                ? "Rejected by ledger"
                : reason;
        saveStatusHistory(transfer, TransferStatus.FAILED, safeReason);
        updateOperationStatus(transfer.getId(), OperationStatus.FAILED);
    }

    private void updateOperationStatus(UUID transferId, OperationStatus status) {
        operationRepository.findByReferenceId(transferId).ifPresent(operation -> {
            operation.setStatus(status);
            operationRepository.save(operation);
        });
    }

    private void saveStatusHistory(
            Transfer transfer,
            TransferStatus toStatus,
            String reason
    ) {
        TransferStatusHistory history = new TransferStatusHistory();
        history.setTransfer(transfer);
        history.setStatus(toStatus);
        history.setReason(reason);
        history.setChangedAt(LocalDateTime.now());
        transferStatusHistoryRepository.save(history);
    }

    private void validateSameHash(IdempotencyRecord record, String requestHash) {
        if (!record.getRequestHash().equals(requestHash)) {
            log.error("Idempotency key: {} already used with another request", record.getIdempotencyKey());
            throw new MissMatchIdempotencyKeyException(
                    "Idempotency key already used with another request"
            );
        }
    }

    private void validateCanCreateTransfer(CreateTransferRequestDto dto, UUID idempotencyKey) {
        if (dto == null || idempotencyKey == null) {
            throw new IllegalArgumentException("Required data is missing");
        }

        if (dto.fromAccountId().equals(dto.toAccountId())) {
            throw new IllegalArgumentException("Cannot transfer to the same account");
        }
    }

    private void validateReadTransferAccess(Transfer transfer, UUID currentUserId) {
        if (transfer == null || (!Objects.equals(transfer.getSenderUserId(), currentUserId)
                && !Objects.equals(transfer.getReceiverUserId(), currentUserId))) {
            throw new AccessDeniedException("You are not allowed to perform this action.");
        }
    }


    private String calculateRequestHash(CreateTransferRequestDto dto) {
        try {
            String request = String.join("|",
                    dto.fromAccountId().toString(),
                    dto.toAccountId().toString(),
                    dto.receiverUserId().toString(),
                    dto.amount().stripTrailingZeros().toPlainString(),
                    Objects.toString(dto.description(), "")
            );

            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(request.getBytes(StandardCharsets.UTF_8));

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", e);
        }
    }

    private long toMinorUnits(BigDecimal amount) {
        long minor = amount.movePointRight(2).longValueExact();
        if (minor <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }
        return minor;
    }
}
