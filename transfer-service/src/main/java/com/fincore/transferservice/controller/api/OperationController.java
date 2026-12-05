package com.fincore.transferservice.controller.api;

import com.fincore.transferservice.dto.OperationResponseDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;

@Tag(name = "Operation", description = "Управление операциями: просмотр истории операций")
public interface OperationController {

    @Operation(
            summary = "Получить список операций текущего пользователя",
            description = "Требуется авторизация. Поддерживает пагинацию.",
            security = @SecurityRequirement(name = "JWT")
    )
    @ApiResponse(responseCode = "200", description = "Список операций успешно получен")
    @ApiResponse(responseCode = "401", description = "Пользователь не аутентифицирован")
    ResponseEntity<Page<OperationResponseDto>> getUserOperations(Pageable pageable, Jwt jwt);

}
