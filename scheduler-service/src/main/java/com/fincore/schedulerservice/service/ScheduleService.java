package com.fincore.schedulerservice.service;

import com.fincore.schedulerservice.dto.*;
import com.fincore.schedulerservice.entity.enums.ScheduleStatus;
import com.fincore.schedulerservice.entity.enums.ScheduleType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface ScheduleService {
    ScheduleShortResponseDto createSchedule(ScheduleCreateDto dto, UUID ownerId);
    Page<ScheduleShortResponseDto> getAllSchedulesByUser(UUID ownerId, ScheduleStatus status, ScheduleType scheduleType, Pageable pageable);
    ScheduleResponseDto getScheduleById(UUID scheduleId, UUID ownerId);
    ScheduleResponseDto updateSchedule(UUID scheduleId, UUID ownerId, ScheduleUpdateDto dto);
    void cancelSchedule(UUID scheduleId, UUID ownerId);
    Page<ExecutionResponseDto> getScheduleExecutions(UUID scheduleId, UUID ownerId, Pageable pageable);
}
