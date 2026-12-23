package com.fincore.schedulerservice.client;

import com.fincore.ledger.grpc.v1.AccountSnapshot;
import com.fincore.ledger.grpc.v1.CheckAccountsRequest;
import com.fincore.ledger.grpc.v1.CheckAccountsResponse;
import com.fincore.ledger.grpc.v1.LedgerGrpcServiceGrpc;
import com.fincore.schedulerservice.exception.LedgerClientException;
import com.fincore.schedulerservice.logging.TraceContext;
import io.grpc.Metadata;
import io.grpc.stub.MetadataUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.client.inject.GrpcClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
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


    public void checkAccounts(UUID fromAccountId, UUID toAccountId, UUID ownerUserId, String currency) {
        log.info("Calling Ledger gRPC checkAccounts: fromAccountId={}, toAccountId={}, ownerUserId={}, currency={}",
                fromAccountId, toAccountId, ownerUserId, currency);
        CheckAccountsRequest request = CheckAccountsRequest.newBuilder()
                .setFromAccountId(fromAccountId.toString())
                .setToAccountId(toAccountId.toString())
                .build();

        CheckAccountsResponse response = withTrace()
                .withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                .checkAccounts(request);

        AccountSnapshot from = response.getFromAccount();
        AccountSnapshot to = response.getToAccount();

        if (!from.getExists()) {
            throw new LedgerClientException("From account not found: " + fromAccountId);
        }
        if (!to.getExists()) {
            throw new LedgerClientException("To account not found: " + toAccountId);
        }
        if (!from.getOwnerUserId().equals(ownerUserId.toString())) {
            throw new LedgerClientException("From account does not belong to the current user");
        }
        if (!from.getCurrency().equals(to.getCurrency())) {
            throw new LedgerClientException("Accounts have different currencies");
        }
        if (!from.getCurrency().equals(currency)) {
            throw new LedgerClientException("Currency mismatch: account currency is " + from.getCurrency() + ", requested " + currency);
        }
        if (!to.getCurrency().equals(currency)) {
            throw new LedgerClientException("Currency mismatch: account currency is " + to.getCurrency() + ", requested " + currency);
        }

        log.info("Accounts verified via gRPC: from={}, to={}, currency={}", fromAccountId, toAccountId, from.getCurrency());
    }
}
