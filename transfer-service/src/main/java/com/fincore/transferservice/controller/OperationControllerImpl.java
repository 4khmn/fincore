package com.fincore.transferservice.controller;

import com.fincore.transferservice.controller.api.OperationController;
import com.fincore.transferservice.dto.OperationResponseDto;
import com.fincore.transferservice.service.OperationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@Slf4j
@RequestMapping("/api/v1/operations")
@RequiredArgsConstructor
public class OperationControllerImpl implements OperationController {

    private final OperationService operationService;

    @Override
    @GetMapping
    public ResponseEntity<Page<OperationResponseDto>> getUserOperations(
            Pageable pageable,
            @AuthenticationPrincipal Jwt jwt
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());
        log.info("GET /api/v1/operations - User (id): {} is fetching operations", userId);
        Page<OperationResponseDto> operations = operationService.getUserOperations(userId, pageable);
        log.info("GET /api/v1/operations - Successfully fetched {} operations for user: {}", operations.getTotalElements(), userId);
        return ResponseEntity.ok(operations);
    }
}
