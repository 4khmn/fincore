package com.fincore.transferservice.controller;

import com.fincore.transferservice.controller.api.TransferController;
import com.fincore.transferservice.dto.CreateTransferRequestDto;
import com.fincore.transferservice.dto.TransferResponseDto;
import com.fincore.transferservice.service.TransferService;
import io.swagger.v3.oas.annotations.headers.Header;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@Slf4j
@RequestMapping("/api/v1/transfers")
@RequiredArgsConstructor
public class TransferControllerImpl implements TransferController {

    private final TransferService transferService;

    @Override
    @PostMapping
    public ResponseEntity<TransferResponseDto> createTransfer(
            @Valid @RequestBody  CreateTransferRequestDto dto,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @AuthenticationPrincipal Jwt jwt
    ) {
        UUID ownerId = UUID.fromString(jwt.getSubject());
        log.info("POST /api/v1/transfers - User (id): {} created new transfer", ownerId);
        return null;
    }

    @Override
    @GetMapping
    public ResponseEntity<Page<TransferResponseDto>> getCurrentUserTransfers(Pageable pageable,
                                                                             @AuthenticationPrincipal Jwt jwt) {
        UUID ownerId = UUID.fromString(jwt.getSubject());
        log.info("GET /api/v1/transfers - Fetching all transfers for user (id): {} ", ownerId);
        return null;
    }

    @Override
    @GetMapping("/{id}")
    public ResponseEntity<TransferResponseDto> getTransferById(@PathVariable(name = "id") UUID id,
                                                               @AuthenticationPrincipal Jwt jwt) {
        UUID ownerId = UUID.fromString(jwt.getSubject());
        log.info("GET /api/v1/transfers/{} - User: {} is fetching transfer with id: {}", id, ownerId, id);
        return null;
    }
}
