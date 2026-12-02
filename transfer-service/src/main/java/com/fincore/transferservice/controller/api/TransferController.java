package com.fincore.transferservice.controller.api;

import com.fincore.transferservice.dto.CreateTransferRequestDto;
import com.fincore.transferservice.dto.TransferMajorResponseDto;
import com.fincore.transferservice.dto.TransferMinorResponseDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

public interface TransferController {


    ResponseEntity<TransferMajorResponseDto> createTransfer(CreateTransferRequestDto dto, UUID idempotencyKey, Jwt jwt);

    ResponseEntity<Page<TransferMinorResponseDto>> getCurrentUserTransfers(Pageable pageable, Jwt jwt);

    ResponseEntity<TransferMajorResponseDto> getTransferById(UUID id, Jwt jwt);


}
