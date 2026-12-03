package com.fincore.transferservice.controller.api;

import com.fincore.transferservice.dto.CreateTransferRequestDto;
import com.fincore.transferservice.dto.TransferMajorResponseDto;
import com.fincore.transferservice.dto.TransferMinorResponseDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

@Tag(name = "Transfer", description = "Управление переводами: создание, просмотр, прочее")
public interface TransferController {


    @Operation(
            summary = "Создать новый перевод",
            description = "Требуется авторизация. Перевод возможен только в рамках одной валюты.",
            security = @SecurityRequirement(name = "JWT")
    )
    @ApiResponse(responseCode = "201", description = "Перевод успешно создано")
    @ApiResponse(responseCode = "400", description = "некорректная сумма или параметры")
    @ApiResponse(responseCode = "404", description = "счёт не найден")
    @ApiResponse(responseCode = "409", description = "конфликт idempotency key или несовместимые валюты")
    @ApiResponse(responseCode = "422", description = "недостаточно средств или операция невозможна")
    ResponseEntity<TransferMajorResponseDto> createTransfer(CreateTransferRequestDto dto, UUID idempotencyKey, Jwt jwt);

    @Operation(
            summary = "Просмотр переводов текущего пользоватя (отправитель + получатель)",
            security = @SecurityRequirement(name = "JWT")
    )

    ResponseEntity<Page<TransferMinorResponseDto>> getCurrentUserTransfers(Pageable pageable, Jwt jwt);

    @Operation(
            summary = "Просмотр конкретного перевода по id",
            security = @SecurityRequirement(name = "JWT")
    )
    @ApiResponse(responseCode = "404", description = "Перевод не найжен")
    ResponseEntity<TransferMajorResponseDto> getTransferById(UUID id, Jwt jwt);


}
