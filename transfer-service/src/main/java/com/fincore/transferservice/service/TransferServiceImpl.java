package com.fincore.transferservice.service;

import com.fincore.transferservice.dto.CreateTransferRequestDto;
import com.fincore.transferservice.dto.TransferResponseDto;
import com.fincore.transferservice.entity.IdempotencyRecord;
import com.fincore.transferservice.entity.Transfer;
import com.fincore.transferservice.mapper.TransferMapper;
import com.fincore.transferservice.repository.IdempotencyRecordRepository;
import com.fincore.transferservice.repository.TransferRepository;
import com.fincore.transferservice.repository.TransferStatusHistoryRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TransferServiceImpl implements TransferService {

    private final TransferRepository transferRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final TransferStatusHistoryRepository transferStatusHistoryRepository;
    private final TransferMapper mapper;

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
        Page<Transfer> transfers = transferRepository.findAllBySenderUserIdOrReceiverUserId(ownerId, pageRequest);
        return new PageImpl<>(
                mapper.toMinorDtos(transfers.getContent()), pageRequest, transfers.getTotalElements()
        );
    }

    @Override
    @Transactional
    public TransferResponseDto createTransfer(CreateTransferRequestDto dto, UUID idempotencyKey, UUID ownerId) {
        validateCanCreateTransfer(dto, idempotencyKey);

        String requestHash = calculateRequestHash(dto);

        Optional<IdempotencyRecord> existingRecord =
                idempotencyRecordRepository.findByUserIdAndIdempotencyKey(
                        ownerId,
                        idempotencyKey
                );

        if (existingRecord.isPresent()) {
            IdempotencyRecord record = existingRecord.get();

            if (!record.getRequestHash().equals(requestHash)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Idempotency key was already used with a different request"
                );
            }

            return mapper.toMajorDto(record.getTransfer());
        }

        return null;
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
        if (transfer == null || !Objects.equals(transfer.getSenderUserId(), currentUserId)
                && Objects.equals(transfer.getReceiverUserId(), currentUserId)) {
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
}
