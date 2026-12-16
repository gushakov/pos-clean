package com.github.posclean.core.usecase.checkout;

import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.money.Money;
import com.github.posclean.core.model.sale.*;
import com.github.posclean.core.model.user.UserId;
import com.github.posclean.core.port.catalog.CatalogItem;
import com.github.posclean.core.port.catalog.CatalogOperationsOutputPort;
import com.github.posclean.core.port.concurrency.OptimisticLockingError;
import com.github.posclean.core.port.ids.IdsOperationsOutputPort;
import com.github.posclean.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.posclean.core.port.persistence.PersistenceOperationsError;
import com.github.posclean.core.port.security.InsufficientPrivilegesError;
import com.github.posclean.core.port.security.OverrideCodeNotAcceptedError;
import com.github.posclean.core.port.security.SecurityOperationsOutputPort;
import com.github.posclean.core.port.tax.TaxOperationsOutputPort;
import com.github.posclean.core.port.transaction.TransactionOperationsError;
import com.github.posclean.core.port.transaction.TransactionOperationsOutputPort;
import com.github.posclean.core.usecase.SubcaseAlreadyPresented;
import com.github.posclean.core.usecase.continuesale.ContinueSaleSubcase;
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
    static final UserId MANAGER = new UserId("manager");
    static final SaleId SALE_ID = new SaleId("7K3QWD");
    static final ItemId TOFU_ID = new ItemId("1001");
    static final CatalogItem TOFU = new CatalogItem(TOFU_ID, "Tofu, 400 g", money("2.50"));

    @Mock
    ProcessSalePresenterOutputPort presenter;

    // the opening of the interactions on a sale; its own branches are tested with it
    @Mock
    ContinueSaleSubcase continueSale;

    @Mock
    SecurityOperationsOutputPort securityOps;

    @Mock
    PersistenceGatewayOutputPort gatewayOps;

    @Mock
    CatalogOperationsOutputPort catalogOps;

    @Mock
    TaxOperationsOutputPort taxOps;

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
        // offers the entry of an item, and to a Manager the override
        InOrder order = inOrder(txOps, presenter);
        order.verify(txOps).doInTransaction(any(Runnable.class));
        order.verify(presenter).presentSuccessfulStartOfNewSale(saved, Set.of(ENTER_ITEM, AUTHORIZE_OVERRIDE));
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
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale);

        useCase.cashierRequestsRecovery("7K3QWD");

        verify(presenter).presentSuccessfulRecovery(sale, Set.of(ENTER_ITEM, AUTHORIZE_OVERRIDE));
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierRequestsRecovery_subcaseHasPresentedRefusal_presentsNothingMore() {
        when(continueSale.cashierContinuesSale("7K3QWD")).thenThrow(new SubcaseAlreadyPresented());

        useCase.cashierRequestsRecovery("7K3QWD");

        verifyNoInteractions(presenter);
    }

    @Test
    void cashierRequestsRecovery_subcaseFails_presentsOnlyTheError() {
        PersistenceOperationsError fault = new PersistenceOperationsError("store is down", null);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenThrow(fault);

        useCase.cashierRequestsRecovery("7K3QWD");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

    // cashierEntersItem

    @Test
    void cashierEntersItem_recordsLineWithWhatTheCatalogSaysThenPresentsTheSale() {
        Sale sale = saleOf(CASHIER);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale);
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

        // the subcase has answered before anything is written, and the write commits
        // before the outcome is presented
        InOrder order = inOrder(continueSale, txOps, presenter);
        order.verify(continueSale).cashierContinuesSale("7K3QWD");
        order.verify(txOps).doInTransaction(any(Runnable.class));
        // with its first line the sale also offers the end of item entry
        order.verify(presenter).presentSuccessfulEntryOfItem(saved, Set.of(ENTER_ITEM, END_ITEM_ENTRY, AUTHORIZE_OVERRIDE));
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierEntersItem_withQuantity_recordsOneLineOfThatQuantity() {
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(saleOf(CASHIER));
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
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale);
        when(catalogOps.findItem(TOFU_ID)).thenReturn(Optional.of(TOFU));

        useCase.cashierEntersItem("7K3QWD", "1001", "1");

        // one line per entry: the same item is not merged into the line it has already
        assertThat(savedSale().getLines()).containsExactly(alreadyThere, alreadyThere);
    }

    /*
        Not a Cashier, no such sale, a sale of another Cashier: each is presented by the
        subcase, and tested there. Here it is one case: the subcase has presented, so the
        interaction looks nothing up, writes nothing and presents nothing.
     */
    @Test
    void cashierEntersItem_subcaseHasPresentedRefusal_presentsNothingMoreAndSavesNothing() {
        when(continueSale.cashierContinuesSale("7K3QWD")).thenThrow(new SubcaseAlreadyPresented());

        useCase.cashierEntersItem("7K3QWD", "1001", "1");

        verifyNoInteractions(presenter, gatewayOps, catalogOps, txOps);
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
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale);

        useCase.cashierEntersItem("7K3QWD", itemIdArg, quantityArg);

        // the Cashier stays on the sale, with what was typed and the same step to take
        verify(presenter).presentErrorIfItemEntryIsMalformed(sale, itemIdArg, quantityArg, Set.of(ENTER_ITEM, AUTHORIZE_OVERRIDE));
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(catalogOps, txOps);
        verify(gatewayOps, never()).saveSale(any(Sale.class));
    }

    @Test
    void cashierEntersItem_idWhichTheCatalogDoesNotKnow_presentsItemNotFoundAndSavesNothing() {
        Sale sale = saleOf(CASHIER);
        ItemId unknown = new ItemId("9999");
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale);
        when(catalogOps.findItem(unknown)).thenReturn(Optional.empty());

        useCase.cashierEntersItem("7K3QWD", "9999", "2");

        // extension 3a: the entry is rejected, the sale is presented as it is stored
        verify(presenter).presentErrorIfItemIsNotFound(sale, unknown, new Quantity(2), Set.of(ENTER_ITEM, AUTHORIZE_OVERRIDE));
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
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(saleOf(CASHIER));
        when(catalogOps.findItem(TOFU_ID)).thenReturn(Optional.of(TOFU));
        doThrow(conflict).when(gatewayOps).saveSale(any(Sale.class));

        useCase.cashierEntersItem("7K3QWD", "1001", "1");

        verify(presenter).presentError(conflict);
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierEntersItem_faultInsideTransaction_presentsOnlyTheError() {
        PersistenceOperationsError fault = new PersistenceOperationsError("cannot save", null);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(saleOf(CASHIER));
        when(catalogOps.findItem(TOFU_ID)).thenReturn(Optional.of(TOFU));
        doThrow(fault).when(gatewayOps).saveSale(any(Sale.class));

        useCase.cashierEntersItem("7K3QWD", "1001", "1");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierEntersItem_transactionDoesNotCommit_presentsOnlyTheError() {
        TransactionOperationsError fault = new TransactionOperationsError("cannot commit", null);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(saleOf(CASHIER));
        when(catalogOps.findItem(TOFU_ID)).thenReturn(Optional.of(TOFU));
        doThrow(fault).when(txOps).doInTransaction(any(Runnable.class));

        useCase.cashierEntersItem("7K3QWD", "1001", "1");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierEntersItem_subcaseFails_presentsOnlyTheError() {
        PersistenceOperationsError fault = new PersistenceOperationsError("store is down", null);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenThrow(fault);

        useCase.cashierEntersItem("7K3QWD", "1001", "1");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(catalogOps, txOps);
    }

    /*
        The guard. A sale which awaits payment does not offer the entry of an item: the
        page the entry came from shows the sale as it no longer is. The sale is
        presented as it is stored, with the options it has now.
     */
    @Test
    void cashierEntersItem_saleDoesNotOfferTheEntryOfAnItem_presentsTheSaleAsItIsAndLooksNothingUp() {
        Sale awaitingPayment = saleAwaitingPayment();
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(awaitingPayment);

        useCase.cashierEntersItem("7K3QWD", "1001", "1");

        verify(presenter).presentErrorIfOptionIsNotOffered(awaitingPayment, ENTER_ITEM, Set.of());
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(catalogOps, txOps, gatewayOps);
    }

    // availability before admissibility: what was typed is not even read
    @Test
    void cashierEntersItem_saleDoesNotOfferTheEntryOfAnItem_isNotPresentedAsMalformedEntry() {
        Sale awaitingPayment = saleAwaitingPayment();
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(awaitingPayment);

        useCase.cashierEntersItem("7K3QWD", " ", "none");

        verify(presenter).presentErrorIfOptionIsNotOffered(awaitingPayment, ENTER_ITEM, Set.of());
        verifyNoMoreInteractions(presenter);
    }

    // cashierEndsItemEntry

    @Test
    void cashierEndsItemEntry_storesTheTaxOfTheCalculatorThenPresentsTheSaleAwaitingPayment() {
        Sale sale = saleWithTofu();
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale);
        when(taxOps.calculateTax(sale)).thenReturn(money("0.20"));

        useCase.cashierEndsItemEntry("7K3QWD");

        Sale saved = savedSale();
        assertThat(saved).isEqualTo(sale);
        // saved in the state it was loaded in: the store checks that nothing was written since
        assertThat(saved.getVersion()).isEqualTo(sale.getVersion());
        assertThat(saved.getStatus()).isEqualTo(SaleStatus.AWAITING_PAYMENT);
        // what came from outside is stored as it was given
        assertThat(saved.getTax()).isEqualTo(money("0.20"));
        assertThat(saved.getLines()).isEqualTo(sale.getLines());
        assertThat(saved.totalWithTax()).isEqualTo(money("2.70"));

        // the calculator is asked before the block and not inside it, the write commits
        // before the outcome is presented, and a sale awaiting payment offers nothing yet
        InOrder order = inOrder(continueSale, taxOps, txOps, presenter);
        order.verify(continueSale).cashierContinuesSale("7K3QWD");
        order.verify(taxOps).calculateTax(sale);
        order.verify(txOps).doInTransaction(any(Runnable.class));
        order.verify(presenter).presentSuccessfulEndOfItemEntry(saved, Set.of());
        verifyNoMoreInteractions(presenter);
    }

    // there is nothing to pay for: the step is not offered, and the sale still takes items
    @Test
    void cashierEndsItemEntry_saleWithoutLine_presentsTheSaleAsItIsAndCalculatesNoTax() {
        Sale sale = saleOf(CASHIER);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale);

        useCase.cashierEndsItemEntry("7K3QWD");

        verify(presenter).presentErrorIfOptionIsNotOffered(sale, END_ITEM_ENTRY, Set.of(ENTER_ITEM, AUTHORIZE_OVERRIDE));
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(taxOps, txOps, gatewayOps);
    }

    @Test
    void cashierEndsItemEntry_itemEntryHasEndedAlready_presentsTheSaleAsItIsAndCalculatesNoTax() {
        Sale awaitingPayment = saleAwaitingPayment();
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(awaitingPayment);

        useCase.cashierEndsItemEntry("7K3QWD");

        verify(presenter).presentErrorIfOptionIsNotOffered(awaitingPayment, END_ITEM_ENTRY, Set.of());
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(taxOps, txOps, gatewayOps);
    }

    @Test
    void cashierEndsItemEntry_subcaseHasPresentedRefusal_presentsNothingMoreAndSavesNothing() {
        when(continueSale.cashierContinuesSale("7K3QWD")).thenThrow(new SubcaseAlreadyPresented());

        useCase.cashierEndsItemEntry("7K3QWD");

        verifyNoInteractions(presenter, taxOps, gatewayOps, txOps);
    }

    @Test
    void cashierEndsItemEntry_subcaseFails_presentsOnlyTheError() {
        PersistenceOperationsError fault = new PersistenceOperationsError("store is down", null);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenThrow(fault);

        useCase.cashierEndsItemEntry("7K3QWD");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(taxOps, txOps);
    }

    // the port declares no error yet (extension 5a): whatever the calculator throws is
    // an unforeseen fault, and item entry has not ended
    @Test
    void cashierEndsItemEntry_calculatorFails_presentsOnlyTheErrorAndSavesNothing() {
        RuntimeException fault = new RuntimeException("calculator is down");
        Sale sale = saleWithTofu();
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale);
        when(taxOps.calculateTax(sale)).thenThrow(fault);

        useCase.cashierEndsItemEntry("7K3QWD");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(txOps, gatewayOps);
    }

    /*
        An item entered since the sale was loaded: the tax was calculated for lines the
        sale no longer has. The version check refuses the save; as for an item entry,
        the conflict is no outcome this interaction names.
     */
    @Test
    void cashierEndsItemEntry_saleWasWrittenSinceItWasLoaded_presentsOnlyTheConflictAsError() {
        OptimisticLockingError conflict = new OptimisticLockingError("written by another save", null);
        Sale sale = saleWithTofu();
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale);
        when(taxOps.calculateTax(sale)).thenReturn(money("0.20"));
        doThrow(conflict).when(gatewayOps).saveSale(any(Sale.class));

        useCase.cashierEndsItemEntry("7K3QWD");

        verify(presenter).presentError(conflict);
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierEndsItemEntry_faultInsideTransaction_presentsOnlyTheError() {
        PersistenceOperationsError fault = new PersistenceOperationsError("cannot save", null);
        Sale sale = saleWithTofu();
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale);
        when(taxOps.calculateTax(sale)).thenReturn(money("0.20"));
        doThrow(fault).when(gatewayOps).saveSale(any(Sale.class));

        useCase.cashierEndsItemEntry("7K3QWD");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierEndsItemEntry_transactionDoesNotCommit_presentsOnlyTheError() {
        TransactionOperationsError fault = new TransactionOperationsError("cannot commit", null);
        Sale sale = saleWithTofu();
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale);
        when(taxOps.calculateTax(sale)).thenReturn(money("0.20"));
        doThrow(fault).when(txOps).doInTransaction(any(Runnable.class));

        useCase.cashierEndsItemEntry("7K3QWD");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

    // managerAuthorizesOverride

    @Test
    void managerAuthorizesOverride_storesTheOverrideOfTheManagerThenPresentsTheSaleInManagerMode() {
        Sale sale = saleWithTofu();
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale);
        when(securityOps.assertThatOverrideCodeIsOfManager("4711")).thenReturn(MANAGER);

        useCase.managerAuthorizesOverride("7K3QWD", "4711");

        Sale saved = savedSale();
        assertThat(saved).isEqualTo(sale);
        // saved in the state it was loaded in: the store checks that nothing was written since
        assertThat(saved.getVersion()).isEqualTo(sale.getVersion());
        assertThat(saved.getOverrideGrantedBy()).isEqualTo(MANAGER);
        assertThat(saved.getLines()).isEqualTo(sale.getLines());

        // two checkpoints, in this order: the Cashier's register, then the Manager's
        // code; the write commits before the outcome is presented
        InOrder order = inOrder(continueSale, securityOps, txOps, presenter);
        order.verify(continueSale).cashierContinuesSale("7K3QWD");
        order.verify(securityOps).assertThatOverrideCodeIsOfManager("4711");
        order.verify(txOps).doInTransaction(any(Runnable.class));
        // the sale now offers the item at a manual price, and no second override
        order.verify(presenter).presentSuccessfulAuthorizationOfOverride(saved,
                Set.of(ENTER_ITEM, ENTER_ITEM_AT_MANUAL_PRICE, END_ITEM_ENTRY));
        verifyNoMoreInteractions(presenter);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "<missing>", value = {"0000", "''", "<missing>"})
    void managerAuthorizesOverride_codeOfNoManager_presentsTheSaleAsItIsAndSavesNothing(String overrideCodeArg) {
        Sale sale = saleOf(CASHIER);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale);
        when(securityOps.assertThatOverrideCodeIsOfManager(overrideCodeArg))
                .thenThrow(new OverrideCodeNotAcceptedError());

        useCase.managerAuthorizesOverride("7K3QWD", overrideCodeArg);

        // the sale holds no override, so it still offers one; the code is not presented
        verify(presenter).presentErrorIfOverrideCodeIsNotAccepted(sale, Set.of(ENTER_ITEM, AUTHORIZE_OVERRIDE));
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(txOps, gatewayOps);
    }

    // one override at a time: the guard comes before the code is looked at
    @Test
    void managerAuthorizesOverride_saleHoldsOverrideAlready_presentsTheSaleAsItIsAndChecksNoCode() {
        Sale withOverride = saleOf(CASHIER).grantOverride(MANAGER);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(withOverride);

        useCase.managerAuthorizesOverride("7K3QWD", "4711");

        verify(presenter).presentErrorIfOptionIsNotOffered(withOverride, AUTHORIZE_OVERRIDE,
                Set.of(ENTER_ITEM, ENTER_ITEM_AT_MANUAL_PRICE));
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(securityOps, txOps, gatewayOps);
    }

    @Test
    void managerAuthorizesOverride_itemEntryHasEnded_presentsTheSaleAsItIsAndChecksNoCode() {
        Sale awaitingPayment = saleAwaitingPayment();
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(awaitingPayment);

        useCase.managerAuthorizesOverride("7K3QWD", "4711");

        verify(presenter).presentErrorIfOptionIsNotOffered(awaitingPayment, AUTHORIZE_OVERRIDE, Set.of());
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(securityOps, txOps, gatewayOps);
    }

    /*
        The session is not a Cashier's, or the sale is another Cashier's: the subcase has
        presented, and the code is not even looked at. A Manager who is signed in
        themselves is refused like anyone who is no Cashier: the override is given at the
        register of a Cashier.
     */
    @Test
    void managerAuthorizesOverride_subcaseHasPresentedRefusal_presentsNothingMoreAndChecksNoCode() {
        when(continueSale.cashierContinuesSale("7K3QWD")).thenThrow(new SubcaseAlreadyPresented());

        useCase.managerAuthorizesOverride("7K3QWD", "4711");

        verifyNoInteractions(presenter, securityOps, gatewayOps, txOps);
    }

    @Test
    void managerAuthorizesOverride_subcaseFails_presentsOnlyTheError() {
        PersistenceOperationsError fault = new PersistenceOperationsError("store is down", null);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenThrow(fault);

        useCase.managerAuthorizesOverride("7K3QWD", "4711");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(securityOps, txOps);
    }

    // two overrides given from two pages which both showed the sale without one
    @Test
    void managerAuthorizesOverride_saleWasWrittenSinceItWasLoaded_presentsOnlyTheConflictAsError() {
        OptimisticLockingError conflict = new OptimisticLockingError("written by another save", null);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(saleOf(CASHIER));
        when(securityOps.assertThatOverrideCodeIsOfManager("4711")).thenReturn(MANAGER);
        doThrow(conflict).when(gatewayOps).saveSale(any(Sale.class));

        useCase.managerAuthorizesOverride("7K3QWD", "4711");

        verify(presenter).presentError(conflict);
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void managerAuthorizesOverride_faultInsideTransaction_presentsOnlyTheError() {
        PersistenceOperationsError fault = new PersistenceOperationsError("cannot save", null);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(saleOf(CASHIER));
        when(securityOps.assertThatOverrideCodeIsOfManager("4711")).thenReturn(MANAGER);
        doThrow(fault).when(gatewayOps).saveSale(any(Sale.class));

        useCase.managerAuthorizesOverride("7K3QWD", "4711");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void managerAuthorizesOverride_transactionDoesNotCommit_presentsOnlyTheError() {
        TransactionOperationsError fault = new TransactionOperationsError("cannot commit", null);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(saleOf(CASHIER));
        when(securityOps.assertThatOverrideCodeIsOfManager("4711")).thenReturn(MANAGER);
        doThrow(fault).when(txOps).doInTransaction(any(Runnable.class));

        useCase.managerAuthorizesOverride("7K3QWD", "4711");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

    // cashierEntersItemAtManualPrice

    @Test
    void cashierEntersItemAtManualPrice_recordsLineWhichNamesTheManagerSpendsTheOverrideThenPresentsTheSale() {
        Sale sale = saleOf(CASHIER).grantOverride(MANAGER);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale);

        useCase.cashierEntersItemAtManualPrice("7K3QWD", " Mug, blue ", "4.5", "2");

        Sale saved = savedSale();
        assertThat(saved).isEqualTo(sale);
        // saved in the state it was loaded in: the store checks that nothing was written since
        assertThat(saved.getVersion()).isEqualTo(sale.getVersion());
        // no item, and the Manager whose override the sale held: nothing in the request
        // named them
        assertThat(saved.getLines()).containsExactly(SaleLine.builder()
                .description("Mug, blue")
                .unitPrice(money("4.50"))
                .quantity(new Quantity(2))
                .priceAuthorizedBy(MANAGER)
                .build());
        assertThat(saved.total()).isEqualTo(money("9.00"));
        // the line and the spent override are one write
        assertThat(saved.getOverrideGrantedBy()).isNull();

        InOrder order = inOrder(continueSale, txOps, presenter);
        order.verify(continueSale).cashierContinuesSale("7K3QWD");
        order.verify(txOps).doInTransaction(any(Runnable.class));
        // back in Cashier-authorized mode: a new override is offered, this step is not
        order.verify(presenter).presentSuccessfulEntryOfItemAtManualPrice(saved,
                Set.of(ENTER_ITEM, END_ITEM_ENTRY, AUTHORIZE_OVERRIDE));
        verifyNoMoreInteractions(presenter);
        // nothing is asked of the catalog, and no code is checked: the override is there
        verifyNoInteractions(catalogOps, securityOps);
    }

    @Test
    void cashierEntersItemAtManualPrice_priceOfZero_isRecorded() {
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(saleOf(CASHIER).grantOverride(MANAGER));

        useCase.cashierEntersItemAtManualPrice("7K3QWD", "Free sample", "0.00", "1");

        assertThat(savedSale().getLines()).singleElement()
                .satisfies(line -> assertThat(line.getUnitPrice()).isEqualTo(Money.ZERO));
    }

    /*
        The whole rule of the override: without one the step is not offered. The Cashier
        is not told "an override is required"; the sale is presented as it is, with the
        option to have a Manager authorize one.
     */
    @Test
    void cashierEntersItemAtManualPrice_saleHoldsNoOverride_presentsTheSaleAsItIsAndSavesNothing() {
        Sale sale = saleOf(CASHIER);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale);

        useCase.cashierEntersItemAtManualPrice("7K3QWD", "Mug, blue", "4.50", "1");

        verify(presenter).presentErrorIfOptionIsNotOffered(sale, ENTER_ITEM_AT_MANUAL_PRICE,
                Set.of(ENTER_ITEM, AUTHORIZE_OVERRIDE));
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(txOps, gatewayOps);
    }

    // one override, one item: the form of a page which still shows it is refused
    @Test
    void cashierEntersItemAtManualPrice_overrideIsSpentAlready_presentsTheSaleAsItIsAndSavesNothing() {
        Sale spent = saleOf(CASHIER).grantOverride(MANAGER)
                .recordLineAtManualPrice("Mug, blue", money("4.50"), new Quantity(1));
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(spent);

        useCase.cashierEntersItemAtManualPrice("7K3QWD", "Mug, red", "4.50", "1");

        verify(presenter).presentErrorIfOptionIsNotOffered(spent, ENTER_ITEM_AT_MANUAL_PRICE,
                Set.of(ENTER_ITEM, END_ITEM_ENTRY, AUTHORIZE_OVERRIDE));
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(txOps, gatewayOps);
    }

    // availability before admissibility: what was typed is not even read
    @Test
    void cashierEntersItemAtManualPrice_saleHoldsNoOverride_isNotPresentedAsMalformedEntry() {
        Sale sale = saleOf(CASHIER);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale);

        useCase.cashierEntersItemAtManualPrice("7K3QWD", " ", "free", "none");

        verify(presenter).presentErrorIfOptionIsNotOffered(sale, ENTER_ITEM_AT_MANUAL_PRICE,
                Set.of(ENTER_ITEM, AUTHORIZE_OVERRIDE));
        verifyNoMoreInteractions(presenter);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "<missing>", value = {
            "<missing>, 4.50, 1",
            "'', 4.50, 1",
            "'  ', 4.50, 1",
            "Mug, <missing>, 1",
            "Mug, '', 1",
            "Mug, -1, 1",
            "Mug, 4.505, 1",
            "'Mug', '4,50', 1",
            "Mug, cheap, 1",
            "Mug, 4.50, <missing>",
            "Mug, 4.50, 0",
            "Mug, 4.50, 1.5"})
    void cashierEntersItemAtManualPrice_whatIsNoDescriptionWithPriceAndQuantity_presentsMalformedEntryAndKeepsTheOverride(
            String descriptionArg, String priceArg, String quantityArg) {
        Sale sale = saleOf(CASHIER).grantOverride(MANAGER);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale);

        useCase.cashierEntersItemAtManualPrice("7K3QWD", descriptionArg, priceArg, quantityArg);

        // the Cashier stays on the sale, with what was typed and the same step to take:
        // nothing is saved, so the override is not spent
        verify(presenter).presentErrorIfManualPriceEntryIsMalformed(sale, descriptionArg, priceArg, quantityArg,
                Set.of(ENTER_ITEM, ENTER_ITEM_AT_MANUAL_PRICE));
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(txOps);
        verify(gatewayOps, never()).saveSale(any(Sale.class));
    }

    @Test
    void cashierEntersItemAtManualPrice_subcaseHasPresentedRefusal_presentsNothingMoreAndSavesNothing() {
        when(continueSale.cashierContinuesSale("7K3QWD")).thenThrow(new SubcaseAlreadyPresented());

        useCase.cashierEntersItemAtManualPrice("7K3QWD", "Mug, blue", "4.50", "1");

        verifyNoInteractions(presenter, gatewayOps, txOps);
    }

    @Test
    void cashierEntersItemAtManualPrice_subcaseFails_presentsOnlyTheError() {
        PersistenceOperationsError fault = new PersistenceOperationsError("store is down", null);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenThrow(fault);

        useCase.cashierEntersItemAtManualPrice("7K3QWD", "Mug, blue", "4.50", "1");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(txOps);
    }

    /*
        The same override used from two pages: the second save is refused by the version
        check, so one override never makes two lines. As for an item entry, the conflict
        is no outcome this interaction names.
     */
    @Test
    void cashierEntersItemAtManualPrice_saleWasWrittenSinceItWasLoaded_presentsOnlyTheConflictAsError() {
        OptimisticLockingError conflict = new OptimisticLockingError("written by another save", null);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(saleOf(CASHIER).grantOverride(MANAGER));
        doThrow(conflict).when(gatewayOps).saveSale(any(Sale.class));

        useCase.cashierEntersItemAtManualPrice("7K3QWD", "Mug, blue", "4.50", "1");

        verify(presenter).presentError(conflict);
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierEntersItemAtManualPrice_faultInsideTransaction_presentsOnlyTheError() {
        PersistenceOperationsError fault = new PersistenceOperationsError("cannot save", null);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(saleOf(CASHIER).grantOverride(MANAGER));
        doThrow(fault).when(gatewayOps).saveSale(any(Sale.class));

        useCase.cashierEntersItemAtManualPrice("7K3QWD", "Mug, blue", "4.50", "1");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierEntersItemAtManualPrice_transactionDoesNotCommit_presentsOnlyTheError() {
        TransactionOperationsError fault = new TransactionOperationsError("cannot commit", null);
        when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(saleOf(CASHIER).grantOverride(MANAGER));
        doThrow(fault).when(txOps).doInTransaction(any(Runnable.class));

        useCase.cashierEntersItemAtManualPrice("7K3QWD", "Mug, blue", "4.50", "1");

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

    // a sale as the store hands it over: saved before, so with a version
    private Sale saleOf(UserId cashierId) {
        return Sale.builder().id(SALE_ID).cashierId(cashierId).version(0).build();
    }

    // in item entry, with one line of 2.50
    private Sale saleWithTofu() {
        return saleOf(CASHIER).recordLine(SaleLine.builder()
                .itemId(TOFU_ID)
                .description("Tofu, 400 g")
                .unitPrice(money("2.50"))
                .quantity(new Quantity(1))
                .build());
    }

    private Sale saleAwaitingPayment() {
        return saleWithTofu().endItemEntry(money("0.20"));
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
