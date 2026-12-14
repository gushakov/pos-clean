package com.github.posclean.core.port.transaction;

public class TransactionOperationsError extends RuntimeException {

    public TransactionOperationsError(String message, Throwable cause) {
        super(message, cause);
    }

}
