package com.fincore.schedulerservice.controller.api;

import com.fincore.schedulerservice.dto.*;
import com.fincore.schedulerservice.entity.enums.ScheduleStatus;
import com.fincore.schedulerservice.entity.enums.ScheduleType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.UUID;

@Tag(name = "Schedules", description = "Управление запланированными переводами: создание, просмотр, отмена и история")
public interface ScheduleController {

    @Operation(
            summary = "Создать запланированный перевод",
            description = "Требуется авторизация. Создание разового (ONCE) или регулярного (RECURRING) перевода.",
            security = @SecurityRequirement(name = "JWT")
    )
    @ApiResponse(responseCode = "400", description = "Ошибка валидации входных данных")
    @ApiResponse(responseCode = "201", description = "Расписание успешно создано")
    ResponseEntity<ScheduleShortResponseDto> createSchedule(@Valid @RequestBody ScheduleCreateDto dto, Jwt jwt);

    @Operation(
            summary = "Просмотреть все расписания пользователя",
            description = "Требуется авторизация. Поддерживает пагинацию и фильтрацию по статусу и типу.",
            security = @SecurityRequirement(name = "JWT")
    )
    ResponseEntity<Page<ScheduleShortResponseDto>> getAllSchedulesByUser(
            @RequestParam(name = "status", required = false) ScheduleStatus status,
            @RequestParam(name = "scheduleType", required = false) ScheduleType scheduleType,
            Pageable pageable,
            Jwt jwt
    );

    @Operation(
            summary = "Просмотреть расписание по id",
            description = "Требуется авторизация. Доступно только владельцу.",
            security = @SecurityRequirement(name = "JWT")
    )
    @ApiResponse(responseCode = "404", description = "Расписание не найдено")
    @ApiResponse(responseCode = "200")
    ResponseEntity<ScheduleResponseDto> getScheduleById(@PathVariable(name = "scheduleId") UUID scheduleId, Jwt jwt);

    @Operation(
            summary = "Изменить расписание",
            description = "Требуется авторизация. Изменение параметров активного расписания.",
            security = @SecurityRequirement(name = "JWT")
    )
    @ApiResponse(responseCode = "400", description = "Ошибка валидации входных данных")
    @ApiResponse(responseCode = "404", description = "Расписание не найдено")
    @ApiResponse(responseCode = "200", description = "Расписание успешно изменено")
    ResponseEntity<ScheduleResponseDto> updateSchedule(
            @PathVariable(name = "scheduleId") UUID scheduleId,
            @Valid @RequestBody ScheduleUpdateDto dto,
            Jwt jwt
    );

    @Operation(
            summary = "Отменить расписание",
            description = "Требуется авторизация. Переводит расписание в статус CANCELLED.",
            security = @SecurityRequirement(name = "JWT")
    )
    @ApiResponse(responseCode = "404", description = "Расписание не найдено")
    @ApiResponse(responseCode = "204", description = "Расписание успешно отменено")
    ResponseEntity<Void> cancelSchedule(@PathVariable(name = "scheduleId") UUID scheduleId, Jwt jwt);

    @Operation(
            summary = "Просмотреть историю выполнений расписания",
            description = "Требуется авторизация. Получение списка запусков конкретного расписания.",
            security = @SecurityRequirement(name = "JWT")
    )
    @ApiResponse(responseCode = "404", description = "Расписание не найдено")
    @ApiResponse(responseCode = "200")
    ResponseEntity<Page<ExecutionResponseDto>> getScheduleExecutions(
            @PathVariable(name = "scheduleId") UUID scheduleId,
            Pageable pageable,
            Jwt jwt
    );
}
