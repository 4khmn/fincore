package com.fincore.transferservice.client;

import com.fincore.ledger.grpc.v1.CheckAccountsRequest;
import com.fincore.ledger.grpc.v1.CheckAccountsResponse;
import com.fincore.ledger.grpc.v1.ExecuteTransferRequest;
import com.fincore.ledger.grpc.v1.ExecuteTransferResponse;
import com.fincore.ledger.grpc.v1.GetAccountsByOwnerRequest;
import com.fincore.ledger.grpc.v1.GetAccountsByOwnerResponse;
import com.fincore.ledger.grpc.v1.LedgerGrpcServiceGrpc;
import com.fincore.transferservice.logging.TraceContext;
import io.grpc.Metadata;
import io.grpc.stub.MetadataUtils;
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

    private static final Metadata.Key<String> TRACE_ID_KEY = Metadata.Key.of("x-trace-id", Metadata.ASCII_STRING_MARSHALLER);
    private static final Metadata.Key<String> SPAN_ID_KEY = Metadata.Key.of("x-span-id", Metadata.ASCII_STRING_MARSHALLER);


    private LedgerGrpcServiceGrpc.LedgerGrpcServiceBlockingStub withTrace() {
        Metadata metadata = new Metadata();
        String traceId = TraceContext.getTraceId();
        if (traceId != null) {
            metadata.put(TRACE_ID_KEY, traceId);
        }
        String spanId = TraceContext.getSpanId();
        if (spanId != null) {
            metadata.put(SPAN_ID_KEY, spanId);
        }
        return blockingStub.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(metadata));
    }

    public CheckAccountsResponse checkAccounts(UUID fromAccountId, UUID toAccountId) {
        CheckAccountsRequest request = CheckAccountsRequest.newBuilder()
                .setFromAccountId(fromAccountId.toString())
                .setToAccountId(toAccountId.toString())
                .build();

        return withTrace()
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

        return withTrace()
                .withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                .executeTransfer(request);
    }

    public List<UUID> getAccountsByOwner(UUID userId) {
        GetAccountsByOwnerRequest request = GetAccountsByOwnerRequest.newBuilder()
                .setUserId(userId.toString())
                .build();

        GetAccountsByOwnerResponse response = withTrace()
                .withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                .getAccountsByOwner(request);

        return response.getAccountsList().stream()
                .map(account -> UUID.fromString(account.getAccountId()))
                .collect(Collectors.toList());
    }
}
