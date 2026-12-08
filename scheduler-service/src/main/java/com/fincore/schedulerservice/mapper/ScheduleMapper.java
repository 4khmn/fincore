package com.fincore.schedulerservice.mapper;

import com.fincore.schedulerservice.dto.ScheduleCreateDto;
import com.fincore.schedulerservice.dto.ScheduleResponseDto;
import com.fincore.schedulerservice.dto.ScheduleShortResponseDto;
import com.fincore.schedulerservice.entity.ScheduledOperation;
import com.fincore.schedulerservice.entity.enums.ScheduleStatus;
import com.fincore.schedulerservice.entity.enums.ScheduleType;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Mapper(componentModel = "spring")
public interface ScheduleMapper {

    @Mapping(target = "amount", source = "amountMinor", qualifiedByName = "minorToMajor")
    ScheduleResponseDto toDto(ScheduledOperation operation);

    @Mapping(target = "amount", source = "amountMinor", qualifiedByName = "minorToMajor")
    ScheduleShortResponseDto toShortDto(ScheduledOperation operation);

    @Mapping(target = "id", expression = "java(java.util.UUID.randomUUID())")
    @Mapping(target = "ownerUserId", source = "ownerId")
    @Mapping(target = "amountMinor", source = "dto.amount", qualifiedByName = "majorToMinor")
    @Mapping(target = "currency", constant = "RUB")
    @Mapping(target = "scheduleType", expression = "java(parseScheduleType(dto.scheduleType()))")
    @Mapping(target = "status", expression = "java(com.fincore.schedulerservice.entity.enums.ScheduleStatus.ACTIVE)")
    @Mapping(target = "timeZone", expression = "java(dto.timeZone() != null ? dto.timeZone() : \"UTC\")")
    @Mapping(target = "nextExecutionAt", expression = "java(calculateNextExecution(parseScheduleType(dto.scheduleType()), dto.executeAt(), dto.cronExpression()))")
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    ScheduledOperation toEntity(ScheduleCreateDto dto, UUID ownerId);

    default List<ScheduleShortResponseDto> toShortDtos(List<ScheduledOperation> operations) {
        if (operations == null) {
            return Collections.emptyList();
        }
        return operations.stream()
                .map(this::toShortDto)
                .collect(Collectors.toList());
    }

    @Named("minorToMajor")
    static BigDecimal minorToMajor(Long minor) {
        if (minor == null) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(minor, 2);
    }

    @Named("majorToMinor")
    static Long majorToMinor(BigDecimal major) {
        if (major == null) {
            return 0L;
        }
        return major.multiply(BigDecimal.valueOf(100)).longValue();
    }

    default ScheduleType parseScheduleType(String typeStr) {
        if (typeStr == null) {
            return null;
        }
        return ScheduleType.valueOf(typeStr);
    }

    default OffsetDateTime calculateNextExecution(ScheduleType type, OffsetDateTime executeAt, String cronExpression) {
        if (type == ScheduleType.ONCE) {
            return executeAt;
        }
        return OffsetDateTime.now().plusHours(1);
    }
}
