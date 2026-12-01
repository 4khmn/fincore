package com.fincore.transferservice.service;

import com.fincore.transferservice.dto.CreateTransferRequestDto;
import com.fincore.transferservice.dto.TransferResponseDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.UUID;

public interface TransferService {

    TransferResponseDto getTransferById(UUID id, UUID ownerId);

    Page<TransferResponseDto> getCurrentUserTransfers(PageRequest pageRequest, UUID ownerId);

    TransferResponseDto createTransfer(CreateTransferRequestDto dto, UUID idempotencyKey, UUID ownerId);
}
