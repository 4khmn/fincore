package com.fincore.transferservice.exception;

public class MissMatchIdempotencyKeyException extends RuntimeException {
    public MissMatchIdempotencyKeyException(String message) {
        super(message);
    }
}
