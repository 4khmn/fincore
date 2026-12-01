package com.fincore.transferservice.mapper;

import com.fincore.transferservice.dto.CreateTransferRequestDto;
import com.fincore.transferservice.dto.TransferResponseDto;
import com.fincore.transferservice.entity.Transfer;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Mapper(componentModel = "spring")
public interface TransferMapper {


    @Mapping(target = "amount", source = "amountMinor", qualifiedByName = "minorToMajor")
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "description", ignore = true)
    TransferResponseDto toMinorDto(Transfer transfer);

    @Mapping(target = "amount", source = "amountMinor", qualifiedByName = "minorToMajor")
    TransferResponseDto toMajorDto(Transfer transfer);


    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "senderUserId", ignore = true)
    @Mapping(target = "id", ignore = true)
    Transfer toEntity(CreateTransferRequestDto dto);


    default List<TransferResponseDto> toMinorDtos(List<Transfer> transfers) {
        if (transfers == null) {
            return Collections.emptyList();
        }
        return transfers.stream()
                .map(this::toMinorDto)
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
