package com.fincore.ledgerservice.service;

import com.fincore.ledger.grpc.v1.CheckAccountsRequest;
import com.fincore.ledger.grpc.v1.CheckAccountsResponse;
import com.fincore.ledger.grpc.v1.ExecuteTransferRequest;
import com.fincore.ledger.grpc.v1.ExecuteTransferResponse;
import com.fincore.ledger.grpc.v1.GetAccountsByOwnerRequest;
import com.fincore.ledger.grpc.v1.GetAccountsByOwnerResponse;
import com.fincore.ledgerservice.entity.Account;
import com.fincore.ledgerservice.entity.AccountBalance;
import com.fincore.ledgerservice.entity.enums.AccountStatus;
import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.repository.AccountBalanceRepository;
import com.fincore.ledgerservice.repository.AccountRepository;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LedgerTransferGrpcServiceTest {

    @Mock
    private AccountRepository accountRepository;
    @Mock
    private AccountBalanceRepository accountBalanceRepository;
    @Mock
    private LedgerTransactionService ledgerTransactionService;

    @InjectMocks
    private LedgerTransferGrpcService ledgerTransferGrpcService;

    @Test
    void checkAccounts_shouldReturnSnapshots() {
        UUID fromId = UUID.randomUUID();
        UUID toId = UUID.randomUUID();

        Account fromAcc = new Account();
        fromAcc.setId(fromId);
        fromAcc.setCurrency(Currency.RUB);
        fromAcc.setStatus(AccountStatus.ACTIVE);

        when(accountRepository.findById(fromId)).thenReturn(Optional.of(fromAcc));
        when(accountRepository.findById(toId)).thenReturn(Optional.empty());

        CheckAccountsRequest request = CheckAccountsRequest.newBuilder()
                .setFromAccountId(fromId.toString())
                .setToAccountId(toId.toString())
                .build();

        @SuppressWarnings("unchecked")
        StreamObserver<CheckAccountsResponse> responseObserver = mock(StreamObserver.class);

        ledgerTransferGrpcService.checkAccounts(request, responseObserver);

        verify(responseObserver).onNext(any(CheckAccountsResponse.class));
        verify(responseObserver).onCompleted();
    }

    @Test
    void getAccountsByOwner_shouldReturnAccountList() {
        UUID userId = UUID.randomUUID();
        Account acc = new Account();
        acc.setId(UUID.randomUUID());
        acc.setOwnerUserId(userId);
        acc.setCurrency(Currency.RUB);

        when(accountRepository.findByOwnerUserId(userId)).thenReturn(List.of(acc));

        GetAccountsByOwnerRequest request = GetAccountsByOwnerRequest.newBuilder()
                .setUserId(userId.toString())
                .build();

        @SuppressWarnings("unchecked")
        StreamObserver<GetAccountsByOwnerResponse> responseObserver = mock(StreamObserver.class);

        ledgerTransferGrpcService.getAccountsByOwner(request, responseObserver);

        verify(responseObserver).onNext(any(GetAccountsByOwnerResponse.class));
        verify(responseObserver).onCompleted();
    }

    @Test
    void executeTransfer_shouldReject_whenSameAccount() {
        UUID accId = UUID.randomUUID();
        UUID opId = UUID.randomUUID();

        ExecuteTransferRequest request = ExecuteTransferRequest.newBuilder()
                .setOperationId(opId.toString())
                .setFromAccountId(accId.toString())
                .setToAccountId(accId.toString())
                .setAmountMinor(100L)
                .setCurrency("RUB")
                .build();

        @SuppressWarnings("unchecked")
        StreamObserver<ExecuteTransferResponse> responseObserver = mock(StreamObserver.class);

        ledgerTransferGrpcService.executeTransfer(request, responseObserver);

        verify(responseObserver).onNext(argThat(res -> !res.getSuccess() && res.getErrorMessage().contains("same account")));
        verify(responseObserver).onCompleted();
    }
}
