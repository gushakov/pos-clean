package com.github.posclean.infrastructure.adapter.transaction;

import com.github.posclean.core.port.transaction.TransactionOperationsError;
import com.github.posclean.core.port.transaction.TransactionOperationsOutputPort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class SpringTransactionAdapter implements TransactionOperationsOutputPort {

    private final TransactionTemplate transactionTemplate;

    public SpringTransactionAdapter(PlatformTransactionManager transactionManager) {
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /*
        Only the transaction machinery's own failures are wrapped. What the action throws
        is already an error of the port it came from: it rolls the transaction back and
        leaves as itself.
     */
    @Override
    public void doInTransaction(Runnable action) {
        try {
            transactionTemplate.executeWithoutResult(status -> action.run());
        } catch (TransactionException e) {
            throw new TransactionOperationsError("Cannot complete the transaction", e);
        }
    }

}
