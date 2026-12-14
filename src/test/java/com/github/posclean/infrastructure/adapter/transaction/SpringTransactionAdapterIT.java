package com.github.posclean.infrastructure.adapter.transaction;

import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.user.UserId;
import com.github.posclean.core.port.ids.IdsOperationsOutputPort;
import com.github.posclean.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.posclean.core.port.transaction.TransactionOperationsOutputPort;
import com.github.posclean.infrastructure.AbstractPostgresIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The block is a real transaction: its writes are visible once the call returns, and
 * gone if the action throws. These tests commit, into the container the test run owns;
 * each uses a cashier of its own.
 */
@SpringBootTest
class SpringTransactionAdapterIT extends AbstractPostgresIT {

    @Autowired
    TransactionOperationsOutputPort txOps;

    @Autowired
    PersistenceGatewayOutputPort gatewayOps;

    @Autowired
    IdsOperationsOutputPort idsOps;

    @Test
    void writesOfTheBlockAreCommittedWhenTheCallReturns() {
        UserId cashier = new UserId("cashier-of-committed-block");
        Sale sale = newSaleOf(cashier);

        txOps.doInTransaction(() -> gatewayOps.saveNewSale(sale));

        assertThat(gatewayOps.findSalesOfCashier(cashier)).containsExactly(sale);
    }

    @Test
    void writesOfTheBlockAreRolledBackWhenTheActionThrowsAndTheErrorLeavesAsItself() {
        UserId cashier = new UserId("cashier-of-rolled-back-block");
        Sale sale = newSaleOf(cashier);
        IllegalStateException fault = new IllegalStateException("after the write");

        assertThatThrownBy(() -> txOps.doInTransaction(() -> {
            gatewayOps.saveNewSale(sale);
            throw fault;
        })).isSameAs(fault);

        assertThat(gatewayOps.findSalesOfCashier(cashier)).isEmpty();
    }

    private Sale newSaleOf(UserId cashierId) {
        return Sale.builder().id(idsOps.newSaleId()).cashierId(cashierId).build();
    }

}
