package com.fincore.transferservice.service;

import com.fincore.transferservice.client.LedgerGrpcClient;
import com.fincore.transferservice.dto.OperationResponseDto;
import com.fincore.transferservice.mapper.OperationMapper;
import com.fincore.transferservice.repository.OperationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class OperationServiceImpl implements OperationService {

    private final OperationRepository operationRepository;
    private final LedgerGrpcClient ledgerGrpcClient;
    private final OperationMapper operationMapper;

    @Override
    @Transactional(readOnly = true)
    public Page<OperationResponseDto> getUserOperations(UUID userId, Pageable pageable) {
        log.info("Fetching operations for user: {}", userId);
        List<UUID> accountIds = ledgerGrpcClient.getAccountsByOwner(userId);
        log.info("Fetched {} account(s) for user: {}", accountIds.size(), userId);

        if (accountIds.isEmpty()) {
            return Page.empty(pageable);
        }

        Page<OperationResponseDto> operations = operationRepository
                .findBySenderAccountIdInOrReceiverAccountIdIn(accountIds, accountIds, pageable)
                .map(operationMapper::toDto);
        log.info("Successfully fetched {} operation(s) for user: {}", operations.getTotalElements(), userId);
        return operations;
    }
}
