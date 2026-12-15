package com.github.posclean.infrastructure.adapter.persistence;

import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.money.Money;
import com.github.posclean.core.model.sale.Quantity;
import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.model.sale.SaleLine;
import com.github.posclean.core.model.user.UserId;
import com.github.posclean.core.port.concurrency.OptimisticLockingError;
import com.github.posclean.core.port.ids.IdsOperationsOutputPort;
import com.github.posclean.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.posclean.core.port.persistence.PersistenceOperationsError;
import com.github.posclean.infrastructure.AbstractPostgresIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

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

    static final SaleLine TOFU_TWICE = line("1001", "Tofu, 400 g", "2.50", 2);
    static final SaleLine APPLES = line("1005", "Apples, 1 kg", "2.99", 1);

    @Autowired
    PersistenceGatewayOutputPort gatewayOps;

    @Autowired
    IdsOperationsOutputPort idsOps;

    @Test
    void newSaleIsSavedAndFoundAmongTheSalesOfItsCashier() {
        Sale sale = newSaleOf(CASHIER);

        gatewayOps.saveSale(sale);

        assertThat(gatewayOps.findSalesOfCashier(CASHIER))
                .singleElement()
                .satisfies(found -> {
                    assertThat(found.getId()).isEqualTo(sale.getId());
                    assertThat(found.getCashierId()).isEqualTo(CASHIER);
                });
    }

    @Test
    void savedSaleIsFoundByItsIdWithoutLinesAndWithVersion() {
        Sale sale = newSaleOf(CASHIER);
        gatewayOps.saveSale(sale);

        assertThat(gatewayOps.findSale(sale.getId()))
                .hasValueSatisfying(found -> {
                    assertThat(found.getId()).isEqualTo(sale.getId());
                    assertThat(found.getCashierId()).isEqualTo(CASHIER);
                    assertThat(found.getLines()).isEmpty();
                    // what tells a loaded sale from one which was never saved
                    assertThat(found.getVersion()).isNotNull();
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
        gatewayOps.saveSale(later);
        gatewayOps.saveSale(earlier);
        gatewayOps.saveSale(ofOtherCashier);

        assertThat(gatewayOps.findSalesOfCashier(CASHIER))
                .containsExactly(earlier, later);
    }

    @Test
    void cashierWithoutSalesHasNone() {
        assertThat(gatewayOps.findSalesOfCashier(new UserId("cashier-without-sales"))).isEmpty();
    }

    /*
        A sale which was never saved is always added, never matched to a stored one: an
        id which is taken fails on the primary key and leaves the other sale as it is.
     */
    @Test
    void savingNewSaleWithAnIdWhichIsTakenIsAFaultOfTheStoreAndOverwritesNothing() {
        Sale sale = newSaleOf(CASHIER);
        gatewayOps.saveSale(sale);
        Sale otherSaleWithSameId = Sale.builder().id(sale.getId()).cashierId(OTHER_CASHIER).build();

        assertThatThrownBy(() -> gatewayOps.saveSale(otherSaleWithSameId))
                .isInstanceOf(PersistenceOperationsError.class);
    }

    // lines

    @Test
    void linesAreSavedWithTheirSaleAndLoadedInTheOrderOfTheirEntry() {
        Sale sale = newSaleOf(CASHIER);
        gatewayOps.saveSale(sale);
        Sale loaded = load(sale.getId());

        gatewayOps.saveSale(loaded.recordLine(TOFU_TWICE).recordLine(APPLES).recordLine(TOFU_TWICE));

        Sale found = load(sale.getId());
        assertThat(found.getLines()).containsExactly(TOFU_TWICE, APPLES, TOFU_TWICE);
        assertThat(found.total()).isEqualTo(money("12.99"));
    }

    @Test
    void lineAddedToLoadedSaleIsSavedAfterThoseItHasAlready() {
        Sale sale = newSaleOf(CASHIER);
        gatewayOps.saveSale(sale);
        gatewayOps.saveSale(load(sale.getId()).recordLine(TOFU_TWICE));

        gatewayOps.saveSale(load(sale.getId()).recordLine(APPLES));

        assertThat(load(sale.getId()).getLines()).containsExactly(TOFU_TWICE, APPLES);
    }

    @Test
    void eachSaveOfLoadedSaleGivesItAnotherVersion() {
        Sale sale = newSaleOf(CASHIER);
        gatewayOps.saveSale(sale);
        Sale loaded = load(sale.getId());

        gatewayOps.saveSale(loaded.recordLine(TOFU_TWICE));

        assertThat(load(sale.getId()).getVersion()).isNotEqualTo(loaded.getVersion());
    }

    /*
        Two entries computed from the same stored state: the second save would rewrite
        the lines of the sale without the line of the first. The version is what detects
        it, and the conflict is no fault of the store.
     */
    @Test
    void secondOfTwoSavesMadeFromTheSameLoadedSaleIsRefusedAndKeepsNothing() {
        Sale sale = newSaleOf(CASHIER);
        gatewayOps.saveSale(sale);
        Sale loadedByOne = load(sale.getId());
        Sale loadedByOther = load(sale.getId());
        gatewayOps.saveSale(loadedByOne.recordLine(TOFU_TWICE));

        assertThatThrownBy(() -> gatewayOps.saveSale(loadedByOther.recordLine(APPLES)))
                .isInstanceOf(OptimisticLockingError.class)
                .isNotInstanceOf(PersistenceOperationsError.class);

        assertThat(load(sale.getId()).getLines()).containsExactly(TOFU_TWICE);
    }

    private Sale load(SaleId saleId) {
        return gatewayOps.findSale(saleId).orElseThrow();
    }

    private Sale newSaleOf(UserId cashierId) {
        return Sale.builder().id(idsOps.newSaleId()).cashierId(cashierId).build();
    }

    private Sale saleOf(String saleId, UserId cashierId) {
        return Sale.builder().id(new SaleId(saleId)).cashierId(cashierId).build();
    }

    private static SaleLine line(String itemId, String description, String unitPrice, int quantity) {
        return SaleLine.builder()
                .itemId(new ItemId(itemId))
                .description(description)
                .unitPrice(money(unitPrice))
                .quantity(new Quantity(quantity))
                .build();
    }

    private static Money money(String amount) {
        return new Money(new BigDecimal(amount));
    }

}
