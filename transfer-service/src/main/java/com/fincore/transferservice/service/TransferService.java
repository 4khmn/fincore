package com.fincore.transferservice.service;

import com.fincore.transferservice.dto.CreateTransferRequestDto;
import com.fincore.transferservice.dto.TransferMajorResponseDto;
import com.fincore.transferservice.dto.TransferMinorResponseDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface TransferService {

    TransferMajorResponseDto getTransferById(UUID id, UUID ownerId);

    Page<TransferMinorResponseDto> getCurrentUserTransfers(Pageable pageRequest, UUID ownerId);

    TransferMajorResponseDto createTransfer(CreateTransferRequestDto dto, UUID idempotencyKey, UUID ownerId);
}
