package com.fincore.ledgerservice.service;

import com.fincore.ledger.grpc.v1.AccountSnapshot;
import com.fincore.ledger.grpc.v1.CheckAccountsRequest;
import com.fincore.ledger.grpc.v1.CheckAccountsResponse;
import com.fincore.ledger.grpc.v1.ExecuteTransferRequest;
import com.fincore.ledger.grpc.v1.ExecuteTransferResponse;
import com.fincore.ledger.grpc.v1.GetAccountsByOwnerRequest;
import com.fincore.ledger.grpc.v1.GetAccountsByOwnerResponse;
import com.fincore.ledger.grpc.v1.LedgerGrpcServiceGrpc;
import com.fincore.ledgerservice.dto.LedgerAccountRef;
import com.fincore.ledgerservice.entity.Account;
import com.fincore.ledgerservice.entity.AccountBalance;
import com.fincore.ledgerservice.entity.enums.AccountStatus;
import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.entity.enums.LedgerTransactionOperationType;
import com.fincore.ledgerservice.entity.enums.LedgerTransactionStatus;
import com.fincore.ledgerservice.repository.AccountBalanceRepository;
import com.fincore.ledgerservice.repository.AccountRepository;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@GrpcService
@RequiredArgsConstructor
public class LedgerTransferGrpcService extends LedgerGrpcServiceGrpc.LedgerGrpcServiceImplBase {

    private final AccountRepository accountRepository;
    private final AccountBalanceRepository accountBalanceRepository;
    private final LedgerTransactionService ledgerTransactionService;

    @Override
    @Transactional(readOnly = true)
    public void checkAccounts(
            CheckAccountsRequest request,
            StreamObserver<CheckAccountsResponse> responseObserver
    ) {
        log.info("gRPC checkAccounts request");
        UUID fromId = UUID.fromString(request.getFromAccountId());
        UUID toId = UUID.fromString(request.getToAccountId());

        CheckAccountsResponse response = CheckAccountsResponse.newBuilder()
                .setFromAccount(buildSnapshot(fromId))
                .setToAccount(buildSnapshot(toId))
                .build();

        responseObserver.onNext(response);
        responseObserver.onCompleted();
        log.info("gRPC checkAccounts completed for fromAccountId={}, toAccountId={}", fromId, toId);
    }

    @Override
    @Transactional(readOnly = true)
    public void getAccountsByOwner(
            GetAccountsByOwnerRequest request,
            StreamObserver<GetAccountsByOwnerResponse> responseObserver
    ) {
        log.info("gRPC getAccountsByOwner request for userId={}", request.getUserId());
        UUID userId = UUID.fromString(request.getUserId());

        List<Account> accounts = accountRepository.findByOwnerUserId(userId);

        List<AccountSnapshot> snapshots = accounts.stream()
                .map(acc -> AccountSnapshot.newBuilder()
                        .setAccountId(acc.getId().toString())
                        .setOwnerUserId(acc.getOwnerUserId() != null ? acc.getOwnerUserId().toString() : "")
                        .setCurrency(acc.getCurrency().name())
                        .setExists(true)
                        .build())
                .collect(Collectors.toList());

        GetAccountsByOwnerResponse response = GetAccountsByOwnerResponse.newBuilder()
                .addAllAccounts(snapshots)
                .build();

        responseObserver.onNext(response);
        responseObserver.onCompleted();
        log.info("gRPC getAccountsByOwner completed for userId={}, accounts={}", userId, snapshots.size());
    }

    @Override
    @Transactional
    public void executeTransfer(
            ExecuteTransferRequest request,
            StreamObserver<ExecuteTransferResponse> responseObserver
    ) {
        log.info("gRPC executeTransfer request, operationId={}", request.getOperationId());
        UUID operationId = UUID.fromString(request.getOperationId());
        UUID fromAccountId = UUID.fromString(request.getFromAccountId());
        UUID toAccountId = UUID.fromString(request.getToAccountId());
        long amountMinor = request.getAmountMinor();
        Currency currency = Currency.valueOf(request.getCurrency());

        try {
            validateTransferRequestData(fromAccountId, toAccountId, amountMinor);

            Optional<Boolean> alreadyProcessed = checkExistingTransaction(operationId);
            if (alreadyProcessed.isPresent()) {
                log.info("gRPC executeTransfer found already processed transaction, operationId={}, success={}",
                        operationId, alreadyProcessed.get());
                sendResponse(responseObserver, alreadyProcessed.get(), "");
                return;
            }

            LockedBalances balances = lockBalancesInOrder(fromAccountId, toAccountId);
            Account fromAccount = balances.fromBalance().getAccount();
            Account toAccount = balances.toBalance().getAccount();

            validateTransferPreconditions(fromAccount, toAccount, balances.fromBalance(), amountMinor, currency);

            persistTransferAndUpdateBalances(
                    operationId,
                    fromAccount,
                    toAccount,
                    balances.fromBalance(),
                    balances.toBalance(),
                    amountMinor
            );

            sendResponse(responseObserver, true, "");
            log.info("gRPC executeTransfer completed successfully, operationId={}", operationId);
        } catch (LedgerExecutionException ex) {
            log.warn("Transfer rejected for operationId={}: {}", operationId, ex.getMessage());
            sendResponse(responseObserver, false, ex.getMessage());
        }
    }

    private void validateTransferRequestData(UUID fromAccountId,
                                             UUID toAccountId,
                                             long amountMinor) {
        if (fromAccountId.equals(toAccountId)) {
            throw new LedgerExecutionException("Cannot transfer to the same account");
        }

        if (amountMinor <= 0) {
            throw new LedgerExecutionException("Amount must be greater than zero");
        }
    }

    private Optional<Boolean> checkExistingTransaction(UUID operationId) {
        return ledgerTransactionService.findByOperationId(operationId)
                .map(tx -> {
                    if (tx.getStatus() == LedgerTransactionStatus.COMPLETED) {
                        return true;
                    }
                    throw new LedgerExecutionException(
                            "Previous transaction finished with status: " + tx.getStatus()
                    );
                });
    }

    private LockedBalances lockBalancesInOrder(UUID fromAccountId, UUID toAccountId) {
        UUID firstId = fromAccountId.compareTo(toAccountId) <= 0 ? fromAccountId : toAccountId;
        UUID secondId = fromAccountId.compareTo(toAccountId) <= 0 ? toAccountId : fromAccountId;

        AccountBalance firstBalance = accountBalanceRepository.findByAccountIdForUpdate(firstId).orElse(null);
        AccountBalance secondBalance = accountBalanceRepository.findByAccountIdForUpdate(secondId).orElse(null);

        if (firstBalance == null || secondBalance == null) {
            throw new LedgerExecutionException("Account balance not found");
        }

        AccountBalance fromBalance = fromAccountId.equals(firstId) ? firstBalance : secondBalance;
        AccountBalance toBalance = toAccountId.equals(firstId) ? firstBalance : secondBalance;

        return new LockedBalances(fromBalance, toBalance);
    }

    private void validateTransferPreconditions(
            Account fromAccount,
            Account toAccount,
            AccountBalance fromBalance,
            long amountMinor,
            Currency currency
    ) {
        if (fromAccount == null || toAccount == null) {
            throw new LedgerExecutionException("One or both accounts not found");
        }

        if (fromAccount.getStatus() != AccountStatus.ACTIVE || toAccount.getStatus() != AccountStatus.ACTIVE) {
            throw new LedgerExecutionException("One or both accounts are not active");
        }

        if (fromAccount.getCurrency() != currency || toAccount.getCurrency() != currency) {
            throw new LedgerExecutionException("Currency mismatch");
        }

        if (fromBalance.getBalanceMinor() < amountMinor) {
            throw new LedgerExecutionException("Insufficient funds");
        }
    }

    private void persistTransferAndUpdateBalances(
            UUID operationId,
            Account fromAccount,
            Account toAccount,
            AccountBalance fromBalance,
            AccountBalance toBalance,
            long amountMinor
    ) {
        ledgerTransactionService.createAndSaveLedgerTransactionAndEntries(
                operationId,
                LedgerTransactionOperationType.TRANSFER,
                LedgerAccountRef.from(fromAccount),
                LedgerAccountRef.from(toAccount),
                amountMinor
        );

        LocalDateTime now = LocalDateTime.now();
        fromBalance.setBalanceMinor(Math.subtractExact(fromBalance.getBalanceMinor(), amountMinor));
        fromBalance.setUpdatedAt(now);

        toBalance.setBalanceMinor(Math.addExact(toBalance.getBalanceMinor(), amountMinor));
        toBalance.setUpdatedAt(now);

        accountBalanceRepository.saveAll(List.of(fromBalance, toBalance));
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


    private record LockedBalances(AccountBalance fromBalance, AccountBalance toBalance) {
    }

    private static final class LedgerExecutionException extends RuntimeException {
        private LedgerExecutionException(String message) {
            super(message);
        }
    }
}
