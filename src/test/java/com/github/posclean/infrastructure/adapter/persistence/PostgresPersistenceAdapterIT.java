package com.github.posclean.infrastructure.adapter.persistence;

import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.model.user.UserId;
import com.github.posclean.core.port.ids.IdsOperationsOutputPort;
import com.github.posclean.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.posclean.core.port.persistence.PersistenceOperationsError;
import com.github.posclean.infrastructure.AbstractPostgresIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The gateway against a real PostgreSQL, with the schema of the Flyway migrations. Each
 * test runs in a transaction which is rolled back.
 */
@SpringBootTest
@Transactional
class PostgresPersistenceAdapterIT extends AbstractPostgresIT {

    static final UserId CASHIER = new UserId("cashier-of-gateway-it");
    static final UserId OTHER_CASHIER = new UserId("other-cashier-of-gateway-it");

    @Autowired
    PersistenceGatewayOutputPort gatewayOps;

    @Autowired
    IdsOperationsOutputPort idsOps;

    @Test
    void newSaleIsSavedAndFoundAmongTheSalesOfItsCashier() {
        Sale sale = newSaleOf(CASHIER);

        gatewayOps.saveNewSale(sale);

        assertThat(gatewayOps.findSalesOfCashier(CASHIER))
                .singleElement()
                .satisfies(found -> {
                    assertThat(found.getId()).isEqualTo(sale.getId());
                    assertThat(found.getCashierId()).isEqualTo(CASHIER);
                });
    }

    @Test
    void savedSaleIsFoundByItsId() {
        Sale sale = newSaleOf(CASHIER);
        gatewayOps.saveNewSale(sale);

        assertThat(gatewayOps.findSale(sale.getId()))
                .hasValueSatisfying(found -> {
                    assertThat(found.getId()).isEqualTo(sale.getId());
                    assertThat(found.getCashierId()).isEqualTo(CASHIER);
                });
    }

    @Test
    void noSaleIsFoundByAnIdWhichWasNeverSaved() {
        assertThat(gatewayOps.findSale(new SaleId("NEVER9"))).isEmpty();
        // longer than the column: still a question with an answer, not a fault
        assertThat(gatewayOps.findSale(new SaleId("an-id-much-longer-than-the-column-of-the-table"))).isEmpty();
    }

    @Test
    void salesOfCashierAreTheirOwnOnlyInTheOrderOfTheirIds() {
        Sale later = saleOf("ZZZZZ9", CASHIER);
        Sale earlier = saleOf("222229", CASHIER);
        Sale ofOtherCashier = saleOf("MMMMM9", OTHER_CASHIER);
        gatewayOps.saveNewSale(later);
        gatewayOps.saveNewSale(earlier);
        gatewayOps.saveNewSale(ofOtherCashier);

        assertThat(gatewayOps.findSalesOfCashier(CASHIER))
                .containsExactly(earlier, later);
    }

    @Test
    void cashierWithoutSalesHasNone() {
        assertThat(gatewayOps.findSalesOfCashier(new UserId("cashier-without-sales"))).isEmpty();
    }

    @Test
    void savingTheSameSaleAsNewTwiceIsAFaultOfTheStore() {
        Sale sale = newSaleOf(CASHIER);
        gatewayOps.saveNewSale(sale);

        assertThatThrownBy(() -> gatewayOps.saveNewSale(sale))
                .isInstanceOf(PersistenceOperationsError.class);
    }

    private Sale newSaleOf(UserId cashierId) {
        return Sale.builder().id(idsOps.newSaleId()).cashierId(cashierId).build();
    }

    private Sale saleOf(String saleId, UserId cashierId) {
        return Sale.builder().id(new SaleId(saleId)).cashierId(cashierId).build();
    }

}
