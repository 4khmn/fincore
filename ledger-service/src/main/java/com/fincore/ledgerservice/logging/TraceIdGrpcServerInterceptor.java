package com.fincore.ledgerservice.logging;

import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import net.devh.boot.grpc.server.interceptor.GrpcGlobalServerInterceptor;
import org.springframework.stereotype.Component;

/**
 * Глобальный gRPC-серверный интерцептор.
 * Читает x-trace-id / x-span-id из входящих метаданных и кладёт в MDC на время выполнения вызова,
 * очищая MDC после завершения (onComplete / onCancel).
 */
@GrpcGlobalServerInterceptor
@Component
public class TraceIdGrpcServerInterceptor implements ServerInterceptor {

    private static final Metadata.Key<String> TRACE_ID_KEY = Metadata.Key.of("x-trace-id", Metadata.ASCII_STRING_MARSHALLER);
    private static final Metadata.Key<String> SPAN_ID_KEY = Metadata.Key.of("x-span-id", Metadata.ASCII_STRING_MARSHALLER);

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call,
            Metadata headers,
            ServerCallHandler<ReqT, RespT> next) {
        String traceId = headers.get(TRACE_ID_KEY);
        if (traceId != null) {
            TraceContext.putTraceId(traceId);
        }
        String spanId = headers.get(SPAN_ID_KEY);
        if (spanId != null) {
            TraceContext.putSpanId(spanId);
        }
        TraceContext.ensureTraceId();
        TraceContext.ensureSpanId();

        ServerCall.Listener<ReqT> listener = next.startCall(call, headers);
        return new ServerCall.Listener<ReqT>() {
            @Override
            public void onCancel() {
                TraceContext.clear();
                listener.onCancel();
            }

            @Override
            public void onComplete() {
                TraceContext.clear();
                listener.onComplete();
            }

            @Override
            public void onHalfClose() {
                listener.onHalfClose();
            }

            @Override
            public void onMessage(ReqT message) {
                listener.onMessage(message);
            }

            @Override
            public void onReady() {
                listener.onReady();
            }
        };
    }
}
