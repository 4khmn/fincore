package com.fincore.transferservice.client;

import com.fincore.ledger.grpc.v1.CheckAccountsRequest;
import com.fincore.ledger.grpc.v1.CheckAccountsResponse;
import com.fincore.ledger.grpc.v1.ExecuteTransferRequest;
import com.fincore.ledger.grpc.v1.ExecuteTransferResponse;
import com.fincore.ledger.grpc.v1.GetAccountsByOwnerRequest;
import com.fincore.ledger.grpc.v1.GetAccountsByOwnerResponse;
import com.fincore.ledger.grpc.v1.LedgerGrpcServiceGrpc;
import net.devh.boot.grpc.client.inject.GrpcClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Component
public class LedgerGrpcClient {

    @GrpcClient("ledger-service")
    private LedgerGrpcServiceGrpc.LedgerGrpcServiceBlockingStub blockingStub;

    @Value("${ledger.grpc.deadline-ms:2000}")
    private long deadlineMs;

    public CheckAccountsResponse checkAccounts(UUID fromAccountId, UUID toAccountId) {
        CheckAccountsRequest request = CheckAccountsRequest.newBuilder()
                .setFromAccountId(fromAccountId.toString())
                .setToAccountId(toAccountId.toString())
                .build();

        return blockingStub
                .withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                .checkAccounts(request);
    }

    public ExecuteTransferResponse executeTransfer(
            UUID operationId,
            UUID fromAccountId,
            UUID toAccountId,
            long amountMinor,
            String currency
    ) {
        ExecuteTransferRequest request = ExecuteTransferRequest.newBuilder()
                .setOperationId(operationId.toString())
                .setFromAccountId(fromAccountId.toString())
                .setToAccountId(toAccountId.toString())
                .setAmountMinor(amountMinor)
                .setCurrency(currency)
                .build();

        return blockingStub
                .withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                .executeTransfer(request);
    }

    public List<UUID> getAccountsByOwner(UUID userId) {
        GetAccountsByOwnerRequest request = GetAccountsByOwnerRequest.newBuilder()
                .setUserId(userId.toString())
                .build();

        GetAccountsByOwnerResponse response = blockingStub
                .withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                .getAccountsByOwner(request);

        return response.getAccountsList().stream()
                .map(account -> UUID.fromString(account.getAccountId()))
                .collect(Collectors.toList());
    }
}
