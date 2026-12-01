package com.fincore.transferservice.controller.api;

import com.fincore.transferservice.dto.CreateTransferRequestDto;
import com.fincore.transferservice.dto.TransferResponseDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

public interface TransferController {


    ResponseEntity<TransferResponseDto> createTransfer(CreateTransferRequestDto dto, UUID idempotencyKey, Jwt jwt);

    ResponseEntity<Page<TransferResponseDto>> getCurrentUserTransfers(Pageable pageable, Jwt jwt);

    ResponseEntity<TransferResponseDto> getTransferById(UUID id, Jwt jwt);


}
