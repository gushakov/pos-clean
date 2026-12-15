package com.github.posclean.core.port.concurrency;

/**
 * A write was refused because what it was computed from is no longer what is stored:
 * another write of the same aggregate got there first.
 *
 * <p>It is no fault of the store, so it is no {@code PersistenceOperationsError}, and it
 * lives in a package of its own: the gateway raises it, but the conflict belongs to the
 * aggregate which carries the version.
 */
public class OptimisticLockingError extends RuntimeException {

    public OptimisticLockingError(String message, Throwable cause) {
        super(message, cause);
    }

}
