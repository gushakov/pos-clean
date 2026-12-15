package com.github.posclean.core.usecase.checkout;

import com.github.posclean.core.model.InvalidDomainObjectError;
import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.sale.Quantity;
import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.model.sale.SaleLine;
import com.github.posclean.core.model.user.UserId;
import com.github.posclean.core.port.catalog.CatalogItem;
import com.github.posclean.core.port.catalog.CatalogOperationsOutputPort;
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

import static com.github.posclean.core.usecase.checkout.ProcessSaleOption.*;

@RequiredArgsConstructor
@FieldDefaults(makeFinal = true, level = AccessLevel.PRIVATE)
public class ProcessSaleUseCase implements ProcessSaleInputPort {

    ProcessSalePresenterOutputPort presenter;
    SecurityOperationsOutputPort securityOps;
    PersistenceGatewayOutputPort gatewayOps;
    CatalogOperationsOutputPort catalogOps;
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

            txOps.doInTransaction(() -> gatewayOps.saveSale(sale));

            // a sale offers one step so far, whatever its state
            presenter.presentSuccessfulStartOfNewSale(sale, Set.of(ENTER_ITEM));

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

            // a sale offers one step so far, whatever its state
            presenter.presentSuccessfulRecovery(sale, Set.of(ENTER_ITEM));

        } catch (Exception e) {
            presenter.presentError(e);
        }
    }

    @Override
    public void cashierEntersItem(String saleIdArg, String itemIdArg, String quantityArg) {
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

            // a sale offers one step so far, whatever its state and whatever becomes of
            // this entry
            Set<ProcessSaleOption> options = Set.of(ENTER_ITEM);

            // step 3 and extension 3b: an item identifier and a quantity
            ItemId itemId;
            Quantity quantity;
            try {
                itemId = new ItemId(itemIdArg);
                quantity = Quantity.parse(quantityArg);
            } catch (InvalidDomainObjectError e) {
                presenter.presentErrorIfItemEntryIsMalformed(sale, itemIdArg, quantityArg, options);
                return;
            }

            // extension 3a: the identifier names no item, the entry is rejected
            Optional<CatalogItem> catalogItemOpt = catalogOps.findItem(itemId);
            if (catalogItemOpt.isEmpty()) {
                presenter.presentErrorIfItemIsNotFound(sale, itemId, quantity, options);
                return;
            }
            CatalogItem catalogItem = catalogItemOpt.get();

            // step 4: the line keeps the description and the price obtained now; no
            // price rule exists yet, so the price of the line is the price of the catalog
            Sale saleWithLine = sale.recordLine(SaleLine.builder()
                    .itemId(itemId)
                    .description(catalogItem.getDescription())
                    .unitPrice(catalogItem.getPrice())
                    .quantity(quantity)
                    .build());

            // if the sale was written since it was loaded (two entries which overlap),
            // the save fails and nothing of this entry is kept
            txOps.doInTransaction(() -> gatewayOps.saveSale(saleWithLine));

            presenter.presentSuccessfulEntryOfItem(saleWithLine, options);

        } catch (Exception e) {
            presenter.presentError(e);
        }
    }

}
