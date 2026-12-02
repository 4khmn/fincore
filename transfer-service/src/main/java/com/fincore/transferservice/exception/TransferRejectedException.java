package com.fincore.transferservice.exception;

public class TransferRejectedException extends RuntimeException {
    public TransferRejectedException(String message) {
        super(message);
    }
}
