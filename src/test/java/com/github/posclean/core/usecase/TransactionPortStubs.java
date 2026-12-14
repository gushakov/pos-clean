package com.github.posclean.core.usecase;

import com.github.posclean.core.port.transaction.TransactionOperationsOutputPort;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;

/**
 * Makes a mocked transaction port behave as its adapter does, without a transaction: the
 * action runs inline and whatever it throws propagates. What an interaction does after
 * its block is then observed directly by the test.
 */
public final class TransactionPortStubs {

    private TransactionPortStubs() {
    }

    public static void runActionsInline(TransactionOperationsOutputPort txOps) {
        lenient().doAnswer(invocation -> {
            invocation.<Runnable>getArgument(0).run();
            return null;
        }).when(txOps).doInTransaction(any(Runnable.class));
    }

}
