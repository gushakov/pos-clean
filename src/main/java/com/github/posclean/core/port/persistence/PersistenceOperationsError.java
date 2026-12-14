package com.github.posclean.core.port.persistence;

public class PersistenceOperationsError extends RuntimeException {

    public PersistenceOperationsError(String message, Throwable cause) {
        super(message, cause);
    }

}
