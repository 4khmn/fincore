package com.fincore.identityservice.controller.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;

@Tag(name = "Avatar", description = "Работа с аватаром пользователя")
public interface AvatarController {

    @Operation(
            summary = "Получить файл аватара",
            description = "Отдаёт изображение аватара из локального хранилища по имени файла.",
            security = @SecurityRequirement(name = "JWT")
    )
    @ApiResponse(responseCode = "200", description = "Файл аватара")
    @ApiResponse(responseCode = "404", description = "Аватар не найден")
    ResponseEntity<Resource> getAvatar(String filename);
}
