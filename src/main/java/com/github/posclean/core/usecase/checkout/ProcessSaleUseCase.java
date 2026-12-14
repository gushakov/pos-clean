package com.github.posclean.core.usecase.checkout;

import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.model.sale.SaleOption;
import com.github.posclean.core.model.user.UserId;
import com.github.posclean.core.port.ids.IdsOperationsOutputPort;
import com.github.posclean.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.posclean.core.port.security.InsufficientPrivilegesError;
import com.github.posclean.core.port.security.SecurityOperationsOutputPort;
import com.github.posclean.core.port.transaction.TransactionOperationsOutputPort;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.util.List;
import java.util.Set;

@RequiredArgsConstructor
@FieldDefaults(makeFinal = true, level = AccessLevel.PRIVATE)
public class ProcessSaleUseCase implements ProcessSaleInputPort {

    ProcessSalePresenterOutputPort presenter;
    SecurityOperationsOutputPort securityOps;
    PersistenceGatewayOutputPort gatewayOps;
    IdsOperationsOutputPort idsOps;
    TransactionOperationsOutputPort txOps;

    @Override
    public void cashierVisitsCheckout() {
        try {

            // actor: Cashier
            try {
                securityOps.assertThatUserIsCashier();
            } catch (InsufficientPrivilegesError e) {
                presenter.presentErrorIfUserIsNotCashier();
                return;
            }

            UserId cashierId = securityOps.userUniqueId();
            List<Sale> salesOfCashier = gatewayOps.findSalesOfCashier(cashierId);

            // no rule restricts yet when a Cashier may start a sale
            presenter.presentCheckout(salesOfCashier, Set.of(SaleOption.START_NEW_SALE));

        } catch (Exception e) {
            presenter.presentError(e);
        }
    }

    @Override
    public void cashierStartsNewSale() {
        try {

            // actor: Cashier
            try {
                securityOps.assertThatUserIsCashier();
            } catch (InsufficientPrivilegesError e) {
                presenter.presentErrorIfUserIsNotCashier();
                return;
            }

            UserId cashierId = securityOps.userUniqueId();
            SaleId saleId = idsOps.newSaleId();

            Sale sale = Sale.builder()
                    .id(saleId)
                    .cashierId(cashierId)
                    .build();

            txOps.doInTransaction(() -> gatewayOps.saveNewSale(sale));

            // no interaction acts on a started sale yet, so it offers no option
            presenter.presentSuccessfulStartOfNewSale(sale, Set.of());

        } catch (Exception e) {
            presenter.presentError(e);
        }
    }

}
