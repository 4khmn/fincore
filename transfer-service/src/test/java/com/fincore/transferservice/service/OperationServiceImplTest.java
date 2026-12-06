package com.fincore.transferservice.service;

import com.fincore.transferservice.client.LedgerGrpcClient;
import com.fincore.transferservice.dto.OperationResponseDto;
import com.fincore.transferservice.entity.Operation;
import com.fincore.transferservice.entity.enums.Currency;
import com.fincore.transferservice.entity.enums.OperationStatus;
import com.fincore.transferservice.entity.enums.OperationType;
import com.fincore.transferservice.mapper.OperationMapper;
import com.fincore.transferservice.repository.OperationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OperationServiceImplTest {

    @Mock
    private OperationRepository operationRepository;

    @Mock
    private LedgerGrpcClient ledgerGrpcClient;

    @Mock
    private OperationMapper operationMapper;

    @InjectMocks
    private OperationServiceImpl operationService;

    @Test
    void getUserOperations_Success() {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Pageable pageable = PageRequest.of(0, 10);

        when(ledgerGrpcClient.getAccountsByOwner(userId)).thenReturn(List.of(accountId));

        Operation operation = Operation.builder()
                .id(UUID.randomUUID())
                .senderAccountId(accountId)
                .receiverAccountId(UUID.randomUUID())
                .operationType(OperationType.TRANSFER)
                .status(OperationStatus.COMPLETED)
                .amountMinor(1000L)
                .currency("RUB")
                .referenceId(UUID.randomUUID())
                .createdAt(OffsetDateTime.now())
                .build();

        Page<Operation> operationPage = new PageImpl<>(List.of(operation), pageable, 1);
        when(operationRepository.findBySenderAccountIdInOrReceiverAccountIdIn(any(), any(), eq(pageable)))
                .thenReturn(operationPage);

        OperationResponseDto responseDto = new OperationResponseDto(
                operation.getId(),
                operation.getSenderAccountId(),
                operation.getReceiverAccountId(),
                operation.getOperationType(),
                operation.getStatus(),
                BigDecimal.TEN,
                Currency.RUB,
                operation.getReferenceId(),
                operation.getCreatedAt()
        );
        when(operationMapper.toDto(operation)).thenReturn(responseDto);

        Page<OperationResponseDto> result = operationService.getUserOperations(userId, pageable);

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().get(0).id()).isEqualTo(operation.getId());

        verify(ledgerGrpcClient, times(1)).getAccountsByOwner(userId);
        verify(operationRepository, times(1)).findBySenderAccountIdInOrReceiverAccountIdIn(any(), any(), eq(pageable));
        verify(operationMapper, times(1)).toDto(operation);
    }

    @Test
    void getUserOperations_EmptyAccounts() {
        UUID userId = UUID.randomUUID();
        Pageable pageable = PageRequest.of(0, 10);

        when(ledgerGrpcClient.getAccountsByOwner(userId)).thenReturn(Collections.emptyList());

        Page<OperationResponseDto> result = operationService.getUserOperations(userId, pageable);

        assertThat(result).isNotNull();
        assertThat(result).isEmpty();

        verify(ledgerGrpcClient, times(1)).getAccountsByOwner(userId);
        verifyNoInteractions(operationRepository);
        verifyNoInteractions(operationMapper);
    }
}
