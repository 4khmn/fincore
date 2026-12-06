package com.fincore.transferservice.service;

import com.fincore.ledger.grpc.v1.AccountSnapshot;
import com.fincore.ledger.grpc.v1.CheckAccountsResponse;
import com.fincore.ledger.grpc.v1.ExecuteTransferResponse;
import com.fincore.transferservice.client.LedgerGrpcClient;
import com.fincore.transferservice.dto.CreateTransferRequestDto;
import com.fincore.transferservice.dto.TransferMajorResponseDto;
import com.fincore.transferservice.entity.IdempotencyRecord;
import com.fincore.transferservice.entity.Operation;
import com.fincore.transferservice.entity.Transfer;
import com.fincore.transferservice.entity.TransferStatusHistory;
import com.fincore.transferservice.entity.enums.Currency;
import com.fincore.transferservice.entity.enums.TransferStatus;
import com.fincore.transferservice.exception.CurrencyMismatchException;
import com.fincore.transferservice.exception.MissMatchIdempotencyKeyException;
import com.fincore.transferservice.exception.TransferRejectedException;
import com.fincore.transferservice.mapper.TransferMapper;
import com.fincore.transferservice.repository.IdempotencyRecordRepository;
import com.fincore.transferservice.repository.OperationRepository;
import com.fincore.transferservice.repository.TransferRepository;
import com.fincore.transferservice.repository.TransferStatusHistoryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransferServiceImplTest {

    @Mock
    private TransferRepository transferRepository;
    @Mock
    private IdempotencyRecordRepository idempotencyRecordRepository;
    @Mock
    private TransferStatusHistoryRepository transferStatusHistoryRepository;
    @Mock
    private OperationRepository operationRepository;
    @Mock
    private TransferMapper mapper;
    @Mock
    private LedgerGrpcClient ledgerGrpcClient;

    @InjectMocks
    private TransferServiceImpl transferService;

    @Test
    void createTransfer_Success() {
        UUID ownerId = UUID.randomUUID();
        UUID fromAccId = UUID.randomUUID();
        UUID toAccId = UUID.randomUUID();
        UUID receiverUserId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();

        CreateTransferRequestDto requestDto = new CreateTransferRequestDto(
                fromAccId, toAccId, receiverUserId, BigDecimal.valueOf(100.00), "Test transfer"
        );

        when(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(ownerId, idempotencyKey))
                .thenReturn(Optional.empty());

        CheckAccountsResponse checkResponse = CheckAccountsResponse.newBuilder()
                .setFromAccount(AccountSnapshot.newBuilder()
                        .setExists(true)
                        .setOwnerUserId(ownerId.toString())
                        .setCurrency("RUB")
                        .build())
                .setToAccount(AccountSnapshot.newBuilder()
                        .setExists(true)
                        .setCurrency("RUB")
                        .build())
                .build();

        when(ledgerGrpcClient.checkAccounts(fromAccId, toAccId)).thenReturn(checkResponse);

        Transfer transfer = new Transfer();
        transfer.setId(UUID.randomUUID());
        transfer.setFromAccountId(fromAccId);
        transfer.setToAccountId(toAccId);
        transfer.setAmountMinor(10000L);
        transfer.setCurrency("RUB");
        transfer.setStatus(TransferStatus.PENDING);

        when(mapper.toEntity(requestDto)).thenReturn(transfer);
        when(transferRepository.save(any(Transfer.class))).thenReturn(transfer);

        ExecuteTransferResponse executeResponse = ExecuteTransferResponse.newBuilder()
                .setSuccess(true)
                .build();
        when(ledgerGrpcClient.executeTransfer(any(), eq(fromAccId), eq(toAccId), eq(10000L), eq("RUB")))
                .thenReturn(executeResponse);

        TransferMajorResponseDto expectedResponse = new TransferMajorResponseDto(
                transfer.getId(), fromAccId, toAccId, BigDecimal.valueOf(100.00),
                Currency.RUB, TransferStatus.COMPLETED, "Test transfer", null, null
        );
        when(mapper.toMajorDto(any(Transfer.class))).thenReturn(expectedResponse);

        TransferMajorResponseDto result = transferService.createTransfer(requestDto, idempotencyKey, ownerId);

        assertThat(result).isNotNull();
        assertThat(result.status()).isEqualTo(TransferStatus.COMPLETED);

        // Строгая проверка вызовов зависимостей: проверяем, что статус менялся, история писалась, операции сохранялись
        verify(ledgerGrpcClient).checkAccounts(fromAccId, toAccId);
        verify(transferRepository, times(3)).save(transfer); // PENDING -> PROCESSING -> COMPLETED
        verify(transferStatusHistoryRepository, times(3)).save(any(TransferStatusHistory.class));
        verify(operationRepository).save(any(Operation.class));
        verify(idempotencyRecordRepository).save(any(IdempotencyRecord.class));
        verify(ledgerGrpcClient).executeTransfer(any(), eq(fromAccId), eq(toAccId), eq(10000L), eq("RUB"));
    }

    @Test
    void createTransfer_SameAccount_ThrowsException() {
        UUID ownerId = UUID.randomUUID();
        UUID accId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();

        CreateTransferRequestDto requestDto = new CreateTransferRequestDto(
                accId, accId, UUID.randomUUID(), BigDecimal.valueOf(100.00), "Same account"
        );

        assertThatThrownBy(() -> transferService.createTransfer(requestDto, idempotencyKey, ownerId))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Cannot transfer to the same account");

        verifyNoInteractions(transferRepository, ledgerGrpcClient, idempotencyRecordRepository);
    }

    @Test
    void createTransfer_CurrencyMismatch_ThrowsException() {
        UUID ownerId = UUID.randomUUID();
        UUID fromAccId = UUID.randomUUID();
        UUID toAccId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();

        CreateTransferRequestDto requestDto = new CreateTransferRequestDto(
                fromAccId, toAccId, UUID.randomUUID(), BigDecimal.valueOf(100.00), "Different currencies"
        );

        when(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(ownerId, idempotencyKey))
                .thenReturn(Optional.empty());

        CheckAccountsResponse checkResponse = CheckAccountsResponse.newBuilder()
                .setFromAccount(AccountSnapshot.newBuilder()
                        .setExists(true)
                        .setOwnerUserId(ownerId.toString())
                        .setCurrency("RUB")
                        .build())
                .setToAccount(AccountSnapshot.newBuilder()
                        .setExists(true)
                        .setCurrency("USD")
                        .build())
                .build();

        when(ledgerGrpcClient.checkAccounts(fromAccId, toAccId)).thenReturn(checkResponse);

        assertThatThrownBy(() -> transferService.createTransfer(requestDto, idempotencyKey, ownerId))
                .isInstanceOf(CurrencyMismatchException.class)
                .hasMessageContaining("Account currencies do not match");

        verify(ledgerGrpcClient).checkAccounts(fromAccId, toAccId);
        verifyNoInteractions(transferRepository);
    }

    @Test
    void createTransfer_NotOwner_ThrowsException() {
        UUID ownerId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        UUID fromAccId = UUID.randomUUID();
        UUID toAccId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();

        CreateTransferRequestDto requestDto = new CreateTransferRequestDto(
                fromAccId, toAccId, UUID.randomUUID(), BigDecimal.valueOf(100.00), "Not owner"
        );

        when(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(ownerId, idempotencyKey))
                .thenReturn(Optional.empty());

        CheckAccountsResponse checkResponse = CheckAccountsResponse.newBuilder()
                .setFromAccount(AccountSnapshot.newBuilder()
                        .setExists(true)
                        .setOwnerUserId(otherUserId.toString())
                        .setCurrency("RUB")
                        .build())
                .setToAccount(AccountSnapshot.newBuilder()
                        .setExists(true)
                        .setCurrency("RUB")
                        .build())
                .build();

        when(ledgerGrpcClient.checkAccounts(fromAccId, toAccId)).thenReturn(checkResponse);

        assertThatThrownBy(() -> transferService.createTransfer(requestDto, idempotencyKey, ownerId))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Sender does not own source account");

        verify(ledgerGrpcClient).checkAccounts(fromAccId, toAccId);
        verifyNoInteractions(transferRepository);
    }

    @Test
    void createTransfer_LedgerRejected_ThrowsExceptionAndSetsFailedStatus() {
        UUID ownerId = UUID.randomUUID();
        UUID fromAccId = UUID.randomUUID();
        UUID toAccId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();

        CreateTransferRequestDto requestDto = new CreateTransferRequestDto(
                fromAccId, toAccId, UUID.randomUUID(), BigDecimal.valueOf(100.00), "Insufficient funds"
        );

        when(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(ownerId, idempotencyKey))
                .thenReturn(Optional.empty());

        CheckAccountsResponse checkResponse = CheckAccountsResponse.newBuilder()
                .setFromAccount(AccountSnapshot.newBuilder()
                        .setExists(true)
                        .setOwnerUserId(ownerId.toString())
                        .setCurrency("RUB")
                        .build())
                .setToAccount(AccountSnapshot.newBuilder()
                        .setExists(true)
                        .setCurrency("RUB")
                        .build())
                .build();

        when(ledgerGrpcClient.checkAccounts(fromAccId, toAccId)).thenReturn(checkResponse);

        Transfer transfer = new Transfer();
        transfer.setId(UUID.randomUUID());
        transfer.setFromAccountId(fromAccId);
        transfer.setToAccountId(toAccId);
        transfer.setAmountMinor(10000L);
        transfer.setCurrency("RUB");
        transfer.setStatus(TransferStatus.PENDING);

        when(mapper.toEntity(requestDto)).thenReturn(transfer);
        when(transferRepository.save(any(Transfer.class))).thenReturn(transfer);

        ExecuteTransferResponse executeResponse = ExecuteTransferResponse.newBuilder()
                .setSuccess(false)
                .setErrorMessage("Insufficient funds")
                .build();
        when(ledgerGrpcClient.executeTransfer(any(), eq(fromAccId), eq(toAccId), eq(10000L), eq("RUB")))
                .thenReturn(executeResponse);

        assertThatThrownBy(() -> transferService.createTransfer(requestDto, idempotencyKey, ownerId))
                .isInstanceOf(TransferRejectedException.class)
                .hasMessageContaining("Insufficient funds");

        // Проверяем, что статус трансфера корректно перешел в FAILED и записалась история
        assertThat(transfer.getStatus()).isEqualTo(TransferStatus.FAILED);
        verify(transferRepository, times(3)).save(transfer); // PENDING -> PROCESSING -> FAILED
        verify(transferStatusHistoryRepository, times(3)).save(any(TransferStatusHistory.class));
        verify(operationRepository).save(any(Operation.class));
    }

    @Test
    void createTransfer_IdempotencyKeyConflict_ThrowsException() {
        UUID ownerId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();
        CreateTransferRequestDto requestDto = new CreateTransferRequestDto(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), BigDecimal.valueOf(50.00), "Idempotency test"
        );

        IdempotencyRecord existingRecord = new IdempotencyRecord();
        existingRecord.setIdempotencyKey(idempotencyKey);
        existingRecord.setRequestHash("different_hash");

        when(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(ownerId, idempotencyKey))
                .thenReturn(Optional.of(existingRecord));

        assertThatThrownBy(() -> transferService.createTransfer(requestDto, idempotencyKey, ownerId))
                .isInstanceOf(MissMatchIdempotencyKeyException.class);

        verifyNoInteractions(ledgerGrpcClient, transferRepository);
    }
}
