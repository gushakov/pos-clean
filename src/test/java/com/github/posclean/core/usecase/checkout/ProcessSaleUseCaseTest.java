package com.github.posclean.core.usecase.checkout;

import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.model.user.UserId;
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
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.github.posclean.core.usecase.TransactionPortStubs.runActionsInline;
import static com.github.posclean.core.usecase.checkout.ProcessSaleOption.REQUEST_RECOVERY;
import static com.github.posclean.core.usecase.checkout.ProcessSaleOption.START_NEW_SALE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProcessSaleUseCaseTest {

    static final UserId CASHIER = new UserId("cashier");
    static final SaleId SALE_ID = new SaleId("7K3QWD");

    @Mock
    ProcessSalePresenterOutputPort presenter;

    @Mock
    SecurityOperationsOutputPort securityOps;

    @Mock
    PersistenceGatewayOutputPort gatewayOps;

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

        // the write commits before the outcome is presented, and the started sale
        // offers no option yet
        InOrder order = inOrder(txOps, presenter);
        order.verify(txOps).doInTransaction(any(Runnable.class));
        order.verify(presenter).presentSuccessfulStartOfNewSale(saved, Set.of());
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
        doThrow(fault).when(gatewayOps).saveNewSale(any(Sale.class));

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
    void cashierRequestsRecovery_presentsSaleOfCashierWithoutOptions() {
        Sale sale = saleOf(CASHIER);
        when(gatewayOps.findSale(SALE_ID)).thenReturn(Optional.of(sale));

        useCase.cashierRequestsRecovery("7K3QWD");

        // the sale is presented only once its ownership has been asserted
        InOrder order = inOrder(securityOps, presenter);
        order.verify(securityOps).assertThatUserIsCashierOfSale(sale);
        order.verify(presenter).presentSuccessfulRecovery(sale, Set.of());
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

    private Sale saleOf(UserId cashierId) {
        return Sale.builder().id(SALE_ID).cashierId(cashierId).build();
    }

    private void userIsNotCashier() {
        doThrow(new InsufficientPrivilegesError(SecurityOperationsOutputPort.ROLE_CASHIER))
                .when(securityOps).assertThatUserIsCashier();
    }

    private Sale savedSale() {
        ArgumentCaptor<Sale> captor = ArgumentCaptor.forClass(Sale.class);
        verify(gatewayOps).saveNewSale(captor.capture());
        return captor.getValue();
    }

}
