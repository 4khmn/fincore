package com.fincore.schedulerservice.mapper;

import com.fincore.schedulerservice.dto.ExecutionResponseDto;
import com.fincore.schedulerservice.entity.ScheduledExecution;
import org.mapstruct.Mapper;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Mapper(componentModel = "spring")
public interface ExecutionMapper {

    ExecutionResponseDto toDto(ScheduledExecution execution);

    default List<ExecutionResponseDto> toDtos(List<ScheduledExecution> executions) {
        if (executions == null) {
            return Collections.emptyList();
        }
        return executions.stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }
}
