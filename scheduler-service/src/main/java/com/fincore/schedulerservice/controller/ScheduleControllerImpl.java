package com.fincore.schedulerservice.controller;

import com.fincore.schedulerservice.controller.api.ScheduleController;
import com.fincore.schedulerservice.dto.*;
import com.fincore.schedulerservice.entity.enums.ScheduleStatus;
import com.fincore.schedulerservice.entity.enums.ScheduleType;
import com.fincore.schedulerservice.service.ScheduleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@Slf4j
@RequiredArgsConstructor
@RequestMapping("/api/v1/schedules")
public class ScheduleControllerImpl implements ScheduleController {

    private final ScheduleService scheduleService;

    @Override
    @PostMapping
    public ResponseEntity<ScheduleShortResponseDto> createSchedule(
            @Valid @RequestBody ScheduleCreateDto dto,
            @AuthenticationPrincipal Jwt jwt
    ) {
        UUID ownerId = UUID.fromString(jwt.getSubject());
        log.info("POST /api/v1/schedules - Request to create schedule for user: {}", ownerId);
        ScheduleShortResponseDto response = scheduleService.createSchedule(dto, ownerId);
        log.info("POST /api/v1/schedules - Schedule: {} was successfully created", response.id());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Override
    @GetMapping
    public ResponseEntity<Page<ScheduleShortResponseDto>> getAllSchedulesByUser(
            @RequestParam(name = "status", required = false) ScheduleStatus status,
            @RequestParam(name = "scheduleType", required = false) ScheduleType scheduleType,
            Pageable pageable,
            @AuthenticationPrincipal Jwt jwt
    ) {
        UUID ownerId = UUID.fromString(jwt.getSubject());
        log.info("GET /api/v1/schedules - Fetching schedules for user: {}, status: {}, type: {}", ownerId, status, scheduleType);
        Page<ScheduleShortResponseDto> response = scheduleService.getAllSchedulesByUser(ownerId, status, scheduleType, pageable);
        log.info("GET /api/v1/schedules - Successfully received schedules for user: {}", ownerId);
        return ResponseEntity.ok(response);
    }

    @Override
    @GetMapping("/{scheduleId}")
    public ResponseEntity<ScheduleResponseDto> getScheduleById(
            @PathVariable(name = "scheduleId") UUID scheduleId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        UUID ownerId = UUID.fromString(jwt.getSubject());
        log.info("GET /api/v1/schedules/{} - Getting schedule by id for user: {}", scheduleId, ownerId);
        ScheduleResponseDto response = scheduleService.getScheduleById(scheduleId, ownerId);
        log.info("GET /api/v1/schedules/{} - Schedule was successfully received", scheduleId);
        return ResponseEntity.ok(response);
    }

    @Override
    @PatchMapping("/{scheduleId}")
    public ResponseEntity<ScheduleResponseDto> updateSchedule(
            @PathVariable(name = "scheduleId") UUID scheduleId,
            @Valid @RequestBody ScheduleUpdateDto dto,
            @AuthenticationPrincipal Jwt jwt
    ) {
        UUID ownerId = UUID.fromString(jwt.getSubject());
        log.info("PATCH /api/v1/schedules/{} - Update request from user: {}", scheduleId, ownerId);
        ScheduleResponseDto response = scheduleService.updateSchedule(scheduleId, ownerId, dto);
        log.info("PATCH /api/v1/schedules/{} - Schedule was successfully updated", scheduleId);
        return ResponseEntity.ok(response);
    }

    @Override
    @DeleteMapping("/{scheduleId}")
    public ResponseEntity<Void> cancelSchedule(
            @PathVariable(name = "scheduleId") UUID scheduleId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        UUID ownerId = UUID.fromString(jwt.getSubject());
        log.info("DELETE /api/v1/schedules/{} - Cancel request from user: {}", scheduleId, ownerId);
        scheduleService.cancelSchedule(scheduleId, ownerId);
        log.info("DELETE /api/v1/schedules/{} - Schedule was successfully cancelled", scheduleId);
        return ResponseEntity.noContent().build();
    }

    @Override
    @GetMapping("/{scheduleId}/executions")
    public ResponseEntity<Page<ExecutionResponseDto>> getScheduleExecutions(
            @PathVariable(name = "scheduleId") UUID scheduleId,
            Pageable pageable,
            @AuthenticationPrincipal Jwt jwt
    ) {
        UUID ownerId = UUID.fromString(jwt.getSubject());
        log.info("GET /api/v1/schedules/{}/executions - Fetching executions for user: {}", scheduleId, ownerId);
        Page<ExecutionResponseDto> response = scheduleService.getScheduleExecutions(scheduleId, ownerId, pageable);
        log.info("GET /api/v1/schedules/{}/executions - Executions were successfully received", scheduleId);
        return ResponseEntity.ok(response);
    }
}
