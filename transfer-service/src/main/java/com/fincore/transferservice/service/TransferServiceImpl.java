package com.fincore.transferservice.service;

import com.fincore.ledger.grpc.v1.AccountSnapshot;
import com.fincore.ledger.grpc.v1.CheckAccountsResponse;
import com.fincore.ledger.grpc.v1.ExecuteTransferResponse;
import com.fincore.transferservice.client.LedgerGrpcClient;
import com.fincore.transferservice.dto.CreateTransferRequestDto;
import com.fincore.transferservice.dto.TransferResponseDto;
import com.fincore.transferservice.entity.IdempotencyRecord;
import com.fincore.transferservice.entity.Transfer;
import com.fincore.transferservice.entity.TransferStatusHistory;
import com.fincore.transferservice.entity.enums.TransferStatus;
import com.fincore.transferservice.exception.MissMatchIdempotencyKeyException;
import com.fincore.transferservice.mapper.TransferMapper;
import com.fincore.transferservice.repository.IdempotencyRecordRepository;
import com.fincore.transferservice.repository.TransferRepository;
import com.fincore.transferservice.repository.TransferStatusHistoryRepository;
import io.grpc.StatusRuntimeException;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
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
    private final TransferMapper mapper;
    private final LedgerGrpcClient ledgerGrpcClient;

    @Override
    @Transactional(readOnly = true)
    public TransferResponseDto getTransferById(UUID id, UUID currentUserId) {
        Transfer transfer = transferRepository.findById(id).orElseThrow(
                () -> new EntityNotFoundException("Transfer with id" + id + " not found.")
        );
        validateReadTransferAccess(transfer, currentUserId);
        return mapper.toMajorDto(transfer);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<TransferResponseDto> getCurrentUserTransfers(PageRequest pageRequest, UUID ownerId) {
        Page<Transfer> transfers = transferRepository.
                findAllBySenderUserIdOrReceiverUserId(ownerId, ownerId, pageRequest);
        return new PageImpl<>(
                mapper.toMinorDtos(transfers.getContent()), pageRequest, transfers.getTotalElements()
        );
    }

    @Override
    public TransferResponseDto createTransfer(CreateTransferRequestDto dto, UUID idempotencyKey, UUID ownerId) {
        validateCanCreateTransfer(dto, idempotencyKey);
        String requestHash = calculateRequestHash(dto);

        long amountMinor = toMinorUnits(dto.amount());
        Optional<IdempotencyRecord> existing =
                idempotencyRecordRepository.findByUserIdAndIdempotencyKey(ownerId, idempotencyKey);

        if (existing.isPresent()) {
            IdempotencyRecord record = existing.get();
            validateSameHash(record, requestHash);
            return mapper.toMajorDto(record.getTransfer());
        }

        CheckAccountsResponse accountsResponse = ledgerGrpcClient.checkAccounts(
                dto.fromAccountId(),
                dto.toAccountId()
        );

        AccountSnapshot fromAcc = accountsResponse.getFromAccount();
        AccountSnapshot toAcc = accountsResponse.getToAccount();

        if (!fromAcc.getExists() || !toAcc.getExists()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
        }

        if (!ownerId.toString().equals(fromAcc.getOwnerUserId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Sender does not own source account");
        }

        if (!fromAcc.getCurrency().equals(toAcc.getCurrency())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Account currencies do not match");
        }

        String currency = fromAcc.getCurrency();

        Transfer transfer = createPendingTransferWithIdempotency(
                ownerId, dto, amountMinor, currency, idempotencyKey, requestHash
        );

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
                return markCompleted(transfer);
            } else {
                markFailed(transfer, execResponse.getErrorMessage());
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        execResponse.getErrorMessage().isBlank()
                                ? "Transfer rejected by ledger"
                                : execResponse.getErrorMessage()
                );
            }
        } catch (StatusRuntimeException ex) {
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
        Transfer transfer = new Transfer();
        transfer.setSenderUserId(ownerId);
        transfer.setReceiverUserId(dto.receiverUserId());
        transfer.setFromAccountId(dto.fromAccountId());
        transfer.setToAccountId(dto.toAccountId());
        transfer.setAmountMinor(amountMinor);
        transfer.setCurrency(currency);
        transfer.setDescription(dto.description());
        transfer.setStatus(TransferStatus.PENDING);
        transfer.setCreatedAt(LocalDateTime.now());

        transfer = transferRepository.save(transfer);

        saveStatusHistory(transfer, TransferStatus.PENDING, "Transfer created");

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

    private void markProcessing(Transfer transfer) {
        transfer.setStatus(TransferStatus.PROCESSING);
        transfer.setUpdatedAt(LocalDateTime.now());
        transferRepository.save(transfer);

        saveStatusHistory(transfer, TransferStatus.PROCESSING, "Sending transfer to ledger");
    }

    private TransferResponseDto markCompleted(Transfer transfer) {
        transfer.setStatus(TransferStatus.COMPLETED);
        transfer.setUpdatedAt(LocalDateTime.now());
        Transfer saved = transferRepository.save(transfer);

        saveStatusHistory(saved, TransferStatus.COMPLETED, "Completed by ledger");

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
                && Objects.equals(transfer.getReceiverUserId(), currentUserId))) {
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
