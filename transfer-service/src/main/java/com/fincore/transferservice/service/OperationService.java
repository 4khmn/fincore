package com.fincore.transferservice.service;

import com.fincore.transferservice.dto.OperationResponseDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface OperationService {

    Page<OperationResponseDto> getUserOperations(UUID userId, Pageable pageable);
}
