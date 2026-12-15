package com.github.posclean.core.usecase.checkout;

import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.money.Money;
import com.github.posclean.core.model.sale.Quantity;
import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.model.sale.SaleLine;
import com.github.posclean.core.model.user.UserId;
import com.github.posclean.core.port.catalog.CatalogItem;
import com.github.posclean.core.port.catalog.CatalogOperationsOutputPort;
import com.github.posclean.core.port.concurrency.OptimisticLockingError;
import com.github.posclean.core.port.ids.IdsOperationsOutputPort;
import com.github.posclean.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.posclean.core.port.persistence.PersistenceOperationsError;
import com.github.posclean.core.port.security.InsufficientPrivilegesError;
import com.github.posclean.core.port.security.SaleBelongsToAnotherCashierError;
import com.github.posclean.core.port.security.SecurityOperationsOutputPort;
import com.github.posclean.core.port.transaction.TransactionOperationsError;
import com.github.posclean.core.port.transaction.TransactionOperationsOutputPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.github.posclean.core.usecase.TransactionPortStubs.runActionsInline;
import static com.github.posclean.core.usecase.checkout.ProcessSaleOption.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProcessSaleUseCaseTest {

    static final UserId CASHIER = new UserId("cashier");
    static final SaleId SALE_ID = new SaleId("7K3QWD");
    static final ItemId TOFU_ID = new ItemId("1001");
    static final CatalogItem TOFU = new CatalogItem(TOFU_ID, "Tofu, 400 g", money("2.50"));

    @Mock
    ProcessSalePresenterOutputPort presenter;

    @Mock
    SecurityOperationsOutputPort securityOps;

    @Mock
    PersistenceGatewayOutputPort gatewayOps;

    @Mock
    CatalogOperationsOutputPort catalogOps;

    @Mock
    IdsOperationsOutputPort idsOps;

    @Mock
    TransactionOperationsOutputPort txOps;

    @InjectMocks
    ProcessSaleUseCase useCase;

    @BeforeEach
    void setUp() {
        runActionsInline(txOps);
    }

    // cashierVisitsCheckout

    @Test
    void cashierVisitsCheckout_presentsSalesOfCashierWithOptionsToStartNewSaleAndToRecoverOne() {
        Sale oneSale = Sale.builder().id(new SaleId("7K3QWD")).cashierId(CASHIER).build();
        Sale otherSale = Sale.builder().id(new SaleId("B9XM2P")).cashierId(CASHIER).build();
        when(securityOps.userUniqueId()).thenReturn(CASHIER);
        when(gatewayOps.findSalesOfCashier(CASHIER)).thenReturn(List.of(oneSale, otherSale));

        useCase.cashierVisitsCheckout();

        verify(presenter).presentCheckout(List.of(oneSale, otherSale), Set.of(START_NEW_SALE, REQUEST_RECOVERY));
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierVisitsCheckout_noSaleToRecover_presentsOnlyOptionToStartNewSale() {
        when(securityOps.userUniqueId()).thenReturn(CASHIER);
        when(gatewayOps.findSalesOfCashier(CASHIER)).thenReturn(List.of());

        useCase.cashierVisitsCheckout();

        verify(presenter).presentCheckout(List.of(), Set.of(START_NEW_SALE));
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierVisitsCheckout_userIsNotCashier_presentsRefusalAndLoadsNothing() {
        userIsNotCashier();

        useCase.cashierVisitsCheckout();

        verify(presenter).presentErrorIfUserIsNotCashier();
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(gatewayOps);
    }

    @Test
    void cashierVisitsCheckout_storeFails_presentsOnlyTheError() {
        PersistenceOperationsError fault = new PersistenceOperationsError("store is down", null);
        when(securityOps.userUniqueId()).thenReturn(CASHIER);
        when(gatewayOps.findSalesOfCashier(CASHIER)).thenThrow(fault);

        useCase.cashierVisitsCheckout();

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

    // cashierStartsNewSale

    @Test
    void cashierStartsNewSale_savesSaleOfCashierInTransactionThenPresentsIt() {
        when(securityOps.userUniqueId()).thenReturn(CASHIER);
        when(idsOps.newSaleId()).thenReturn(SALE_ID);

        useCase.cashierStartsNewSale();

        Sale saved = savedSale();
        assertThat(saved.getId()).isEqualTo(SALE_ID);
        assertThat(saved.getCashierId()).isEqualTo(CASHIER);
        assertThat(saved.getLines()).isEmpty();
        // never saved before: the store adds it
        assertThat(saved.getVersion()).isNull();

        // the write commits before the outcome is presented, and the started sale
        // offers the entry of an item
        InOrder order = inOrder(txOps, presenter);
        order.verify(txOps).doInTransaction(any(Runnable.class));
        order.verify(presenter).presentSuccessfulStartOfNewSale(saved, Set.of(ENTER_ITEM));
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierStartsNewSale_userIsNotCashier_presentsRefusalAndSavesNothing() {
        userIsNotCashier();

        useCase.cashierStartsNewSale();

        verify(presenter).presentErrorIfUserIsNotCashier();
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(idsOps, txOps, gatewayOps);
    }

    @Test
    void cashierStartsNewSale_faultInsideTransaction_presentsOnlyTheError() {
        PersistenceOperationsError fault = new PersistenceOperationsError("cannot save", null);
        when(securityOps.userUniqueId()).thenReturn(CASHIER);
        when(idsOps.newSaleId()).thenReturn(SALE_ID);
        doThrow(fault).when(gatewayOps).saveSale(any(Sale.class));

        useCase.cashierStartsNewSale();

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierStartsNewSale_transactionDoesNotCommit_presentsOnlyTheError() {
        TransactionOperationsError fault = new TransactionOperationsError("cannot commit", null);
        when(securityOps.userUniqueId()).thenReturn(CASHIER);
        when(idsOps.newSaleId()).thenReturn(SALE_ID);
        doThrow(fault).when(txOps).doInTransaction(any(Runnable.class));

        useCase.cashierStartsNewSale();

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

    // cashierRequestsRecovery

    @Test
    void cashierRequestsRecovery_presentsSaleOfCashierWithOptionToEnterItem() {
        Sale sale = saleOf(CASHIER);
        when(gatewayOps.findSale(SALE_ID)).thenReturn(Optional.of(sale));

        useCase.cashierRequestsRecovery("7K3QWD");

        // the sale is presented only once its ownership has been asserted
        InOrder order = inOrder(securityOps, presenter);
        order.verify(securityOps).assertThatUserIsCashierOfSale(sale);
        order.verify(presenter).presentSuccessfulRecovery(sale, Set.of(ENTER_ITEM));
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierRequestsRecovery_userIsNotCashier_presentsRefusalAndLoadsNothing() {
        userIsNotCashier();

        useCase.cashierRequestsRecovery("7K3QWD");

        verify(presenter).presentErrorIfUserIsNotCashier();
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(gatewayOps);
    }

    @Test
    void cashierRequestsRecovery_whatIsNotAnId_presentsSaleNotFoundAndLoadsNothing() {
        useCase.cashierRequestsRecovery(" ");

        verify(presenter).presentErrorIfSaleIsNotFound(" ");
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(gatewayOps);
    }

    @Test
    void cashierRequestsRecovery_noSaleWithThatId_presentsSaleNotFound() {
        when(gatewayOps.findSale(SALE_ID)).thenReturn(Optional.empty());

        useCase.cashierRequestsRecovery("7K3QWD");

        verify(presenter).presentErrorIfSaleIsNotFound("7K3QWD");
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierRequestsRecovery_saleOfAnotherCashier_presentsRefusalWithoutTheSale() {
        Sale saleOfAnotherCashier = saleOf(new UserId("another-cashier"));
        when(gatewayOps.findSale(SALE_ID)).thenReturn(Optional.of(saleOfAnotherCashier));
        doThrow(new SaleBelongsToAnotherCashierError(SALE_ID))
                .when(securityOps).assertThatUserIsCashierOfSale(saleOfAnotherCashier);

        useCase.cashierRequestsRecovery("7K3QWD");

        verify(presenter).presentErrorIfSaleBelongsToAnotherCashier(SALE_ID);
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierRequestsRecovery_storeFails_presentsOnlyTheError() {
        PersistenceOperationsError fault = new PersistenceOperationsError("store is down", null);
        when(gatewayOps.findSale(SALE_ID)).thenThrow(fault);

        useCase.cashierRequestsRecovery("7K3QWD");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

    // cashierEntersItem

    @Test
    void cashierEntersItem_recordsLineWithWhatTheCatalogSaysThenPresentsTheSale() {
        Sale sale = saleOf(CASHIER);
        when(gatewayOps.findSale(SALE_ID)).thenReturn(Optional.of(sale));
        when(catalogOps.findItem(TOFU_ID)).thenReturn(Optional.of(TOFU));

        useCase.cashierEntersItem("7K3QWD", "1001", "1");

        Sale saved = savedSale();
        assertThat(saved).isEqualTo(sale);
        // saved in the state it was loaded in: the store checks that nothing was written since
        assertThat(saved.getVersion()).isEqualTo(sale.getVersion());
        assertThat(saved.getLines()).containsExactly(SaleLine.builder()
                .itemId(TOFU_ID)
                .description("Tofu, 400 g")
                .unitPrice(money("2.50"))
                .quantity(new Quantity(1))
                .build());
        assertThat(saved.total()).isEqualTo(money("2.50"));

        // ownership is asserted before anything is written, and the write commits
        // before the outcome is presented
        InOrder order = inOrder(securityOps, txOps, presenter);
        order.verify(securityOps).assertThatUserIsCashierOfSale(sale);
        order.verify(txOps).doInTransaction(any(Runnable.class));
        order.verify(presenter).presentSuccessfulEntryOfItem(saved, Set.of(ENTER_ITEM));
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierEntersItem_withQuantity_recordsOneLineOfThatQuantity() {
        when(gatewayOps.findSale(SALE_ID)).thenReturn(Optional.of(saleOf(CASHIER)));
        when(catalogOps.findItem(TOFU_ID)).thenReturn(Optional.of(TOFU));

        useCase.cashierEntersItem("7K3QWD", "1001", "3");

        Sale saved = savedSale();
        assertThat(saved.getLines()).singleElement()
                .satisfies(line -> assertThat(line.getQuantity()).isEqualTo(new Quantity(3)));
        assertThat(saved.total()).isEqualTo(money("7.50"));
    }

    @Test
    void cashierEntersItem_sameItemAgain_addsLineAfterThoseOfTheSale() {
        SaleLine alreadyThere = SaleLine.builder().itemId(TOFU_ID).description("Tofu, 400 g")
                .unitPrice(money("2.50")).quantity(new Quantity(1)).build();
        Sale sale = saleOf(CASHIER).recordLine(alreadyThere);
        when(gatewayOps.findSale(SALE_ID)).thenReturn(Optional.of(sale));
        when(catalogOps.findItem(TOFU_ID)).thenReturn(Optional.of(TOFU));

        useCase.cashierEntersItem("7K3QWD", "1001", "1");

        // one line per entry: the same item is not merged into the line it has already
        assertThat(savedSale().getLines()).containsExactly(alreadyThere, alreadyThere);
    }

    @Test
    void cashierEntersItem_userIsNotCashier_presentsRefusalAndLoadsNothing() {
        userIsNotCashier();

        useCase.cashierEntersItem("7K3QWD", "1001", "1");

        verify(presenter).presentErrorIfUserIsNotCashier();
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(gatewayOps, catalogOps, txOps);
    }

    @Test
    void cashierEntersItem_whatIsNotAnIdOfSale_presentsSaleNotFoundAndLoadsNothing() {
        useCase.cashierEntersItem(" ", "1001", "1");

        verify(presenter).presentErrorIfSaleIsNotFound(" ");
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(gatewayOps, catalogOps, txOps);
    }

    @Test
    void cashierEntersItem_noSaleWithThatId_presentsSaleNotFoundAndSavesNothing() {
        when(gatewayOps.findSale(SALE_ID)).thenReturn(Optional.empty());

        useCase.cashierEntersItem("7K3QWD", "1001", "1");

        verify(presenter).presentErrorIfSaleIsNotFound("7K3QWD");
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(catalogOps, txOps);
    }

    @Test
    void cashierEntersItem_saleOfAnotherCashier_presentsRefusalWithoutTheSaleAndSavesNothing() {
        Sale saleOfAnotherCashier = saleOf(new UserId("another-cashier"));
        when(gatewayOps.findSale(SALE_ID)).thenReturn(Optional.of(saleOfAnotherCashier));
        doThrow(new SaleBelongsToAnotherCashierError(SALE_ID))
                .when(securityOps).assertThatUserIsCashierOfSale(saleOfAnotherCashier);

        useCase.cashierEntersItem("7K3QWD", "1001", "1");

        verify(presenter).presentErrorIfSaleBelongsToAnotherCashier(SALE_ID);
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(catalogOps, txOps);
        verify(gatewayOps, never()).saveSale(any(Sale.class));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "<missing>", value = {
            "<missing>, 1",
            "'', 1",
            "'  ', 1",
            "1001, <missing>",
            "1001, ''",
            "1001, 0",
            "1001, -1",
            "1001, 1.5",
            "1001, two"})
    void cashierEntersItem_whatIsNoItemIdWithQuantity_presentsMalformedEntryAndLooksNothingUp(
            String itemIdArg, String quantityArg) {
        Sale sale = saleOf(CASHIER);
        when(gatewayOps.findSale(SALE_ID)).thenReturn(Optional.of(sale));

        useCase.cashierEntersItem("7K3QWD", itemIdArg, quantityArg);

        // the Cashier stays on the sale, with what was typed and the same step to take
        verify(presenter).presentErrorIfItemEntryIsMalformed(sale, itemIdArg, quantityArg, Set.of(ENTER_ITEM));
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(catalogOps, txOps);
        verify(gatewayOps, never()).saveSale(any(Sale.class));
    }

    @Test
    void cashierEntersItem_idWhichTheCatalogDoesNotKnow_presentsItemNotFoundAndSavesNothing() {
        Sale sale = saleOf(CASHIER);
        ItemId unknown = new ItemId("9999");
        when(gatewayOps.findSale(SALE_ID)).thenReturn(Optional.of(sale));
        when(catalogOps.findItem(unknown)).thenReturn(Optional.empty());

        useCase.cashierEntersItem("7K3QWD", "9999", "2");

        // extension 3a: the entry is rejected, the sale is presented as it is stored
        verify(presenter).presentErrorIfItemIsNotFound(sale, unknown, new Quantity(2), Set.of(ENTER_ITEM));
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(txOps);
        verify(gatewayOps, never()).saveSale(any(Sale.class));
    }

    /*
        The sale is written by its own Cashier only, so a lost version check is not an
        outcome this interaction names: it would take two entries of the same Cashier
        which overlap. The conflict leaves as itself and is presented as an error;
        nothing presents the entry as recorded.
     */
    @Test
    void cashierEntersItem_saleWasWrittenSinceItWasLoaded_presentsOnlyTheConflictAsError() {
        OptimisticLockingError conflict = new OptimisticLockingError("written by another save", null);
        when(gatewayOps.findSale(SALE_ID)).thenReturn(Optional.of(saleOf(CASHIER)));
        when(catalogOps.findItem(TOFU_ID)).thenReturn(Optional.of(TOFU));
        doThrow(conflict).when(gatewayOps).saveSale(any(Sale.class));

        useCase.cashierEntersItem("7K3QWD", "1001", "1");

        verify(presenter).presentError(conflict);
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierEntersItem_faultInsideTransaction_presentsOnlyTheError() {
        PersistenceOperationsError fault = new PersistenceOperationsError("cannot save", null);
        when(gatewayOps.findSale(SALE_ID)).thenReturn(Optional.of(saleOf(CASHIER)));
        when(catalogOps.findItem(TOFU_ID)).thenReturn(Optional.of(TOFU));
        doThrow(fault).when(gatewayOps).saveSale(any(Sale.class));

        useCase.cashierEntersItem("7K3QWD", "1001", "1");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierEntersItem_transactionDoesNotCommit_presentsOnlyTheError() {
        TransactionOperationsError fault = new TransactionOperationsError("cannot commit", null);
        when(gatewayOps.findSale(SALE_ID)).thenReturn(Optional.of(saleOf(CASHIER)));
        when(catalogOps.findItem(TOFU_ID)).thenReturn(Optional.of(TOFU));
        doThrow(fault).when(txOps).doInTransaction(any(Runnable.class));

        useCase.cashierEntersItem("7K3QWD", "1001", "1");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierEntersItem_storeFailsOnLoad_presentsOnlyTheError() {
        PersistenceOperationsError fault = new PersistenceOperationsError("store is down", null);
        when(gatewayOps.findSale(SALE_ID)).thenThrow(fault);

        useCase.cashierEntersItem("7K3QWD", "1001", "1");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(catalogOps, txOps);
    }

    // a sale as the store hands it over: saved before, so with a version
    private Sale saleOf(UserId cashierId) {
        return Sale.builder().id(SALE_ID).cashierId(cashierId).version(0).build();
    }

    private static Money money(String amount) {
        return new Money(new BigDecimal(amount));
    }

    private void userIsNotCashier() {
        doThrow(new InsufficientPrivilegesError(SecurityOperationsOutputPort.ROLE_CASHIER))
                .when(securityOps).assertThatUserIsCashier();
    }

    private Sale savedSale() {
        ArgumentCaptor<Sale> captor = ArgumentCaptor.forClass(Sale.class);
        verify(gatewayOps).saveSale(captor.capture());
        return captor.getValue();
    }

}
