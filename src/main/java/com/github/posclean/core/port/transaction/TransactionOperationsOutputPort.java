package com.github.posclean.core.port.transaction;

/**
 * Explicit transaction demarcation: an interaction which writes puts its write set, and
 * nothing else, in one block.
 *
 * <p>The port offers no hook. A call returns once the transaction has committed, and a
 * transaction which rolls back leaves the call by throwing, so whatever must follow the
 * commit is simply the next statement of the caller.
 */
public interface TransactionOperationsOutputPort {

    /**
     * @throws TransactionOperationsError if the transaction cannot be started or committed
     */
    void doInTransaction(Runnable action);

}
