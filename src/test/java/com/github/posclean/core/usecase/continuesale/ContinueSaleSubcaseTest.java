package com.github.posclean.core.usecase.continuesale;

import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.model.user.UserId;
import com.github.posclean.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.posclean.core.port.persistence.PersistenceOperationsError;
import com.github.posclean.core.port.security.InsufficientPrivilegesError;
import com.github.posclean.core.port.security.SaleBelongsToAnotherCashierError;
import com.github.posclean.core.port.security.SecurityOperationsOutputPort;
import com.github.posclean.core.usecase.SubcaseAlreadyPresented;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/**
 * Both exits of the guarded prologue: it returns the sale and presents nothing, or it
 * presents a refusal and throws the marker.
 */
@ExtendWith(MockitoExtension.class)
class ContinueSaleSubcaseTest {

    static final UserId CASHIER = new UserId("cashier");
    static final SaleId SALE_ID = new SaleId("7K3QWD");

    @Mock
    ContinueSalePresenterOutputPort presenter;

    @Mock
    SecurityOperationsOutputPort securityOps;

    @Mock
    PersistenceGatewayOutputPort gatewayOps;

    @InjectMocks
    ContinueSaleSubcase subcase;

    @Test
    void cashierContinuesSale_returnsSaleOfCashierAndPresentsNothing() {
        Sale sale = saleOf(CASHIER);
        when(gatewayOps.findSale(SALE_ID)).thenReturn(Optional.of(sale));

        Sale returned = subcase.cashierContinuesSale("7K3QWD");

        assertThat(returned).isSameAs(sale);
        verifyNoInteractions(presenter);

        // the actor is asserted before the sale is loaded, its ownership after
        InOrder order = inOrder(securityOps, gatewayOps);
        order.verify(securityOps).assertThatUserIsCashier();
        order.verify(gatewayOps).findSale(SALE_ID);
        order.verify(securityOps).assertThatUserIsCashierOfSale(sale);
    }

    @Test
    void cashierContinuesSale_userIsNotCashier_presentsRefusalAndLoadsNothing() {
        doThrow(new InsufficientPrivilegesError(SecurityOperationsOutputPort.ROLE_CASHIER))
                .when(securityOps).assertThatUserIsCashier();

        assertThatThrownBy(() -> subcase.cashierContinuesSale("7K3QWD"))
                .isInstanceOf(SubcaseAlreadyPresented.class);

        verify(presenter).presentErrorIfUserIsNotCashier();
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(gatewayOps);
    }

    @Test
    void cashierContinuesSale_whatIsNotAnId_presentsSaleNotFoundAndLoadsNothing() {
        assertThatThrownBy(() -> subcase.cashierContinuesSale(" "))
                .isInstanceOf(SubcaseAlreadyPresented.class);

        verify(presenter).presentErrorIfSaleIsNotFound(" ");
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(gatewayOps);
    }

    @Test
    void cashierContinuesSale_noSaleWithThatId_presentsSaleNotFound() {
        when(gatewayOps.findSale(SALE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> subcase.cashierContinuesSale("7K3QWD"))
                .isInstanceOf(SubcaseAlreadyPresented.class);

        verify(presenter).presentErrorIfSaleIsNotFound("7K3QWD");
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void cashierContinuesSale_saleOfAnotherCashier_presentsRefusalWithoutTheSale() {
        Sale saleOfAnotherCashier = saleOf(new UserId("another-cashier"));
        when(gatewayOps.findSale(SALE_ID)).thenReturn(Optional.of(saleOfAnotherCashier));
        doThrow(new SaleBelongsToAnotherCashierError(SALE_ID))
                .when(securityOps).assertThatUserIsCashierOfSale(saleOfAnotherCashier);

        assertThatThrownBy(() -> subcase.cashierContinuesSale("7K3QWD"))
                .isInstanceOf(SubcaseAlreadyPresented.class);

        verify(presenter).presentErrorIfSaleBelongsToAnotherCashier(SALE_ID);
        verifyNoMoreInteractions(presenter);
    }

    /*
        The subcase has no catch-all: an unforeseen fault leaves as itself, for the
        interaction which called to present.
     */
    @Test
    void cashierContinuesSale_storeFails_presentsNothingAndLetsTheFaultLeave() {
        PersistenceOperationsError fault = new PersistenceOperationsError("store is down", null);
        when(gatewayOps.findSale(SALE_ID)).thenThrow(fault);

        assertThatThrownBy(() -> subcase.cashierContinuesSale("7K3QWD"))
                .isSameAs(fault);

        verifyNoInteractions(presenter);
    }

    // a sale as the store hands it over: saved before, so with a version
    private Sale saleOf(UserId cashierId) {
        return Sale.builder().id(SALE_ID).cashierId(cashierId).version(0).build();
    }

}
