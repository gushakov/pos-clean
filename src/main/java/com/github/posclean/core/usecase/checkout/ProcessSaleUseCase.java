package com.github.posclean.core.usecase.checkout;

import com.github.posclean.core.model.InvalidDomainObjectError;
import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.model.user.UserId;
import com.github.posclean.core.port.ids.IdsOperationsOutputPort;
import com.github.posclean.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.posclean.core.port.security.InsufficientPrivilegesError;
import com.github.posclean.core.port.security.SaleBelongsToAnotherCashierError;
import com.github.posclean.core.port.security.SecurityOperationsOutputPort;
import com.github.posclean.core.port.transaction.TransactionOperationsOutputPort;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.github.posclean.core.usecase.checkout.ProcessSaleOption.REQUEST_RECOVERY;
import static com.github.posclean.core.usecase.checkout.ProcessSaleOption.START_NEW_SALE;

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

            // no rule restricts yet when a Cashier may start a sale; recovery is offered
            // only when there is a sale to recover
            Set<ProcessSaleOption> options = salesOfCashier.isEmpty()
                    ? Set.of(START_NEW_SALE)
                    : Set.of(START_NEW_SALE, REQUEST_RECOVERY);

            presenter.presentCheckout(salesOfCashier, options);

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

    @Override
    public void cashierRequestsRecovery(String saleIdArg) {
        try {

            // actor: Cashier
            try {
                securityOps.assertThatUserIsCashier();
            } catch (InsufficientPrivilegesError e) {
                presenter.presentErrorIfUserIsNotCashier();
                return;
            }

            SaleId saleId;
            try {
                saleId = new SaleId(saleIdArg);
            } catch (InvalidDomainObjectError e) {
                // what is not an id names no sale
                presenter.presentErrorIfSaleIsNotFound(saleIdArg);
                return;
            }

            Optional<Sale> saleOpt = gatewayOps.findSale(saleId);
            if (saleOpt.isEmpty()) {
                presenter.presentErrorIfSaleIsNotFound(saleIdArg);
                return;
            }
            Sale sale = saleOpt.get();

            // a sale in progress belongs to the Cashier who started it
            try {
                securityOps.assertThatUserIsCashierOfSale(sale);
            } catch (SaleBelongsToAnotherCashierError e) {
                presenter.presentErrorIfSaleBelongsToAnotherCashier(saleId);
                return;
            }

            // no interaction acts on a sale yet, so a recovered one offers no option
            presenter.presentSuccessfulRecovery(sale, Set.of());

        } catch (Exception e) {
            presenter.presentError(e);
        }
    }

}
