package com.fincore.ledgerservice.service;

import com.fincore.ledger.grpc.v1.AccountSnapshot;
import com.fincore.ledger.grpc.v1.CheckAccountsRequest;
import com.fincore.ledger.grpc.v1.CheckAccountsResponse;
import com.fincore.ledger.grpc.v1.ExecuteTransferRequest;
import com.fincore.ledger.grpc.v1.ExecuteTransferResponse;
import com.fincore.ledger.grpc.v1.LedgerGrpcServiceGrpc;
import com.fincore.ledgerservice.entity.Account;
import com.fincore.ledgerservice.entity.AccountBalance;
import com.fincore.ledgerservice.entity.LedgerEntry;
import com.fincore.ledgerservice.entity.LedgerTransaction;
import com.fincore.ledgerservice.entity.enums.AccountStatus;
import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.entity.enums.LedgerTransactionOperationType;
import com.fincore.ledgerservice.entity.enums.LedgerTransactionStatus;
import com.fincore.ledgerservice.repository.AccountBalanceRepository;
import com.fincore.ledgerservice.repository.AccountRepository;
import com.fincore.ledgerservice.repository.LedgerEntryRepository;
import com.fincore.ledgerservice.repository.LedgerTransactionRepository;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@GrpcService
@RequiredArgsConstructor
public class LedgerTransferGrpcService extends LedgerGrpcServiceGrpc.LedgerGrpcServiceImplBase {

    private final AccountRepository accountRepository;
    private final AccountBalanceRepository accountBalanceRepository;
    private final LedgerTransactionRepository ledgerTransactionRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    @Override
    @Transactional(readOnly = true)
    public void checkAccounts(
            CheckAccountsRequest request,
            StreamObserver<CheckAccountsResponse> responseObserver
    ) {
        UUID fromId = UUID.fromString(request.getFromAccountId());
        UUID toId = UUID.fromString(request.getToAccountId());

        CheckAccountsResponse response = CheckAccountsResponse.newBuilder()
                .setFromAccount(buildSnapshot(fromId))
                .setToAccount(buildSnapshot(toId))
                .build();

        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }

    @Override
    @Transactional
    public void executeTransfer(
            ExecuteTransferRequest request,
            StreamObserver<ExecuteTransferResponse> responseObserver
    ) {
        UUID operationId = UUID.fromString(request.getOperationId());
        UUID fromAccountId = UUID.fromString(request.getFromAccountId());
        UUID toAccountId = UUID.fromString(request.getToAccountId());
        long amountMinor = request.getAmountMinor();
        Currency currency = Currency.valueOf(request.getCurrency());

        if (fromAccountId.equals(toAccountId)) {
            sendResponse(responseObserver, false, "Cannot transfer to the same account");
            return;
        }

        Optional<LedgerTransaction> existingTx = ledgerTransactionRepository.findByOperationId(operationId);
        if (existingTx.isPresent()) {
            LedgerTransaction tx = existingTx.get();
            boolean ok = tx.getStatus() == LedgerTransactionStatus.COMPLETED;
            sendResponse(
                    responseObserver,
                    ok,
                    ok ? "" : "Previous transaction finished with status: " + tx.getStatus()
            );
            return;
        }

        if (amountMinor <= 0) {
            sendResponse(responseObserver, false, "Amount must be greater than zero");
            return;
        }

        UUID firstId = fromAccountId.compareTo(toAccountId) <= 0 ? fromAccountId : toAccountId;
        UUID secondId = fromAccountId.compareTo(toAccountId) <= 0 ? toAccountId : fromAccountId;

        AccountBalance firstBalance = accountBalanceRepository.findByAccountIdForUpdate(firstId).orElse(null);
        AccountBalance secondBalance = accountBalanceRepository.findByAccountIdForUpdate(secondId).orElse(null);

        if (firstBalance == null || secondBalance == null) {
            sendResponse(responseObserver, false, "Account balance not found");
            return;
        }

        AccountBalance fromBalance = fromAccountId.equals(firstId) ? firstBalance : secondBalance;
        AccountBalance toBalance = toAccountId.equals(firstId) ? firstBalance : secondBalance;

        Account fromAccount = fromBalance.getAccount();
        Account toAccount = toBalance.getAccount();

        if (fromAccount == null || toAccount == null) {
            sendResponse(responseObserver, false, "One or both accounts not found");
            return;
        }

        if (fromAccount.getStatus() != AccountStatus.ACTIVE || toAccount.getStatus() != AccountStatus.ACTIVE) {
            sendResponse(responseObserver, false, "One or both accounts are not active");
            return;
        }

        if (fromAccount.getCurrency() != currency || toAccount.getCurrency() != currency) {
            sendResponse(responseObserver, false, "Currency mismatch");
            return;
        }


        if (fromBalance.getBalanceMinor() < amountMinor) {
            sendResponse(responseObserver, false, "Insufficient funds");
            return;
        }

        LedgerTransaction transaction = new LedgerTransaction();
        transaction.setOperationId(operationId);
        transaction.setOperationType(LedgerTransactionOperationType.TRANSFER);
        transaction.setStatus(LedgerTransactionStatus.COMPLETED);
        transaction.setCreatedAt(LocalDateTime.now());
        transaction = ledgerTransactionRepository.save(transaction);

        LedgerEntry debitEntry = createLedgerEntry(transaction, fromAccount, -amountMinor, currency);
        LedgerEntry creditEntry = createLedgerEntry(transaction, toAccount, amountMinor, currency);

        ledgerEntryRepository.saveAll(List.of(debitEntry, creditEntry));

        LocalDateTime now = LocalDateTime.now();
        fromBalance.setBalanceMinor(Math.subtractExact(fromBalance.getBalanceMinor(), amountMinor));
        fromBalance.setUpdatedAt(now);

        toBalance.setBalanceMinor(Math.addExact(toBalance.getBalanceMinor(), amountMinor));
        toBalance.setUpdatedAt(now);

        accountBalanceRepository.saveAll(List.of(fromBalance, toBalance));

        sendResponse(responseObserver, true, "");
    }

    private AccountSnapshot buildSnapshot(UUID accountId) {
        return accountRepository.findById(accountId)
                .map(acc -> AccountSnapshot.newBuilder()
                        .setAccountId(acc.getId().toString())
                        .setOwnerUserId(acc.getOwnerUserId() != null ? acc.getOwnerUserId().toString() : "")
                        .setCurrency(acc.getCurrency().name())
                        .setExists(true)
                        .build())
                .orElseGet(() -> AccountSnapshot.newBuilder()
                        .setAccountId(accountId.toString())
                        .setExists(false)
                        .build());
    }

    private void sendResponse(
            StreamObserver<ExecuteTransferResponse> responseObserver,
            boolean success,
            String errorMessage
    ) {
        ExecuteTransferResponse response = ExecuteTransferResponse.newBuilder()
                .setSuccess(success)
                .setErrorMessage(errorMessage != null ? errorMessage : "")
                .build();
        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }

    private LedgerEntry createLedgerEntry(LedgerTransaction transaction, Account account, long amountMinor, Currency currency) {
        return LedgerEntry.builder()
                .transaction(transaction)
                .account(account)
                .amountMinor(amountMinor)
                .currency(currency)
                .createdAt(LocalDateTime.now())
                .build();
    }
}