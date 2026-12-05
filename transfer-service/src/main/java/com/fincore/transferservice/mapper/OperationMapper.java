package com.fincore.transferservice.mapper;

import com.fincore.transferservice.dto.OperationResponseDto;
import com.fincore.transferservice.entity.Operation;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Mapper(componentModel = "spring")
public interface OperationMapper {

    @Mapping(target = "amount", source = "amountMinor", qualifiedByName = "minorToMajor")
    OperationResponseDto toDto(Operation operation);

    default List<OperationResponseDto> toDtos(List<Operation> operations) {
        if (operations == null) {
            return Collections.emptyList();
        }
        return operations.stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Named("minorToMajor")
    static BigDecimal minorToMajor(Long minor) {
        if (minor == null) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(minor, 2);
    }
}
