package com.github.posclean.core.usecase.checkout;

import com.github.posclean.core.model.InvalidDomainObjectError;
import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.money.Money;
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
import com.github.posclean.core.port.security.OverrideCodeNotAcceptedError;
import com.github.posclean.core.port.security.SecurityOperationsOutputPort;
import com.github.posclean.core.port.tax.TaxOperationsOutputPort;
import com.github.posclean.core.port.transaction.TransactionOperationsOutputPort;
import com.github.posclean.core.usecase.SubcaseAlreadyPresented;
import com.github.posclean.core.usecase.continuesale.ContinueSaleSubcase;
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
    ContinueSaleSubcase continueSale;
    SecurityOperationsOutputPort securityOps;
    PersistenceGatewayOutputPort gatewayOps;
    CatalogOperationsOutputPort catalogOps;
    TaxOperationsOutputPort taxOps;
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

            presenter.presentSuccessfulStartOfNewSale(sale, offeredBy(sale));

        } catch (Exception e) {
            presenter.presentError(e);
        }
    }

    @Override
    public void cashierRequestsRecovery(String saleIdArg) {
        try {

            // actor: Cashier, who continues with a sale of their own; a refusal is
            // presented by the subcase
            Sale sale = continueSale.cashierContinuesSale(saleIdArg);

            // recovery is no step of the sale: it has no option to check, and presents
            // the sale in whatever state it is stored
            presenter.presentSuccessfulRecovery(sale, offeredBy(sale));

        } catch (SubcaseAlreadyPresented e) {
            // the actor has been shown the refusal: nothing is left to present
        } catch (Exception e) {
            presenter.presentError(e);
        }
    }

    @Override
    public void cashierEntersItem(String saleIdArg, String itemIdArg, String quantityArg) {
        try {

            // actor: Cashier, who continues with a sale of their own; a refusal is
            // presented by the subcase
            Sale sale = continueSale.cashierContinuesSale(saleIdArg);

            /*
                The guard. The step the Cashier is taking is checked against the options
                the sale offers now, computed by the function which gave the presenter
                the controls of the page: what was offered and what is accepted cannot
                differ. A missing option is an anticipated outcome, a page which shows
                the sale as it no longer is, and it is presented: the sale as it is
                stored, with its current options.

                The model refuses the same step on its own, in the transition
                (Sale.recordLine, Sale.endItemEntry), and the two are not one check
                written twice. The guard answers for an option, a rule of this use case,
                which will come to depend on more than the sale; it comes first, before
                any input is read and before anything is asked of another system. The
                transition answers for the state, whoever calls. A refusal there means
                that this guard is wrong: it is not caught here, and reaches
                presentError.
             */
            Set<ProcessSaleOption> options = offeredBy(sale);
            if (!options.contains(ENTER_ITEM)) {
                presenter.presentErrorIfOptionIsNotOffered(sale, ENTER_ITEM, options);
                return;
            }

            // a rejected entry leaves the sale as it is stored, so with these options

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

            // the options are those of the sale as it is now stored: with its first
            // line it also offers the end of item entry
            presenter.presentSuccessfulEntryOfItem(saleWithLine, offeredBy(saleWithLine));

        } catch (SubcaseAlreadyPresented e) {
            // the actor has been shown the refusal: nothing is left to present
        } catch (Exception e) {
            presenter.presentError(e);
        }
    }

    @Override
    public void cashierEndsItemEntry(String saleIdArg) {
        try {

            // actor: Cashier, who continues with a sale of their own; a refusal is
            // presented by the subcase
            Sale sale = continueSale.cashierContinuesSale(saleIdArg);

            // the guard, as in cashierEntersItem: a sale without a line, or one whose
            // item entry has ended already, does not offer this step
            Set<ProcessSaleOption> options = offeredBy(sale);
            if (!options.contains(END_ITEM_ENTRY)) {
                presenter.presentErrorIfOptionIsNotOffered(sale, END_ITEM_ENTRY, options);
                return;
            }

            // step 5: the taxes are calculated by another system. The call asks a
            // question and changes nothing there, and its answer is what will be
            // written: it comes before the transaction block, as the catalog lookup of
            // an item entry does, and never inside it. If the save then fails, nothing
            // is left to undo on the other side.
            Money tax = taxOps.calculateTax(sale);

            // the tax is stored with the sale when it is obtained
            Sale saleAwaitingPayment = sale.endItemEntry(tax);

            // if the sale was written since it was loaded, the tax was calculated for
            // lines it no longer has: the save fails and nothing is kept
            txOps.doInTransaction(() -> gatewayOps.saveSale(saleAwaitingPayment));

            presenter.presentSuccessfulEndOfItemEntry(saleAwaitingPayment, offeredBy(saleAwaitingPayment));

        } catch (SubcaseAlreadyPresented e) {
            // the actor has been shown the refusal: nothing is left to present
        } catch (Exception e) {
            presenter.presentError(e);
        }
    }

    @Override
    public void managerAuthorizesOverride(String saleIdArg, String overrideCodeArg) {
        try {

            /*
                Two actors, and a checkpoint for each. The session is the Cashier's: the
                Manager comes to the register and does not sign in there. The subcase
                answers for where the override is given: the user of the session is a
                Cashier, on a sale of their own. A refusal is presented by the subcase.
             */
            Sale sale = continueSale.cashierContinuesSale(saleIdArg);

            // the guard, as in cashierEntersItem: a sale which holds an override
            // already, or whose item entry has ended, does not offer this step. It
            // comes before the code is looked at.
            Set<ProcessSaleOption> options = offeredBy(sale);
            if (!options.contains(AUTHORIZE_OVERRIDE)) {
                presenter.presentErrorIfOptionIsNotOffered(sale, AUTHORIZE_OVERRIDE, options);
                return;
            }

            // actor: Manager, known by the override code and by nothing else. A code
            // which is not accepted leaves the sale as it is stored, so with these
            // options.
            UserId managerId;
            try {
                managerId = securityOps.assertThatOverrideCodeIsOfManager(overrideCodeArg);
            } catch (OverrideCodeNotAcceptedError e) {
                presenter.presentErrorIfOverrideCodeIsNotAccepted(sale, options);
                return;
            }

            // extension *a, step 1: Manager-authorized mode is a fact of the sale, stored
            // with it. The next request brings the id of the sale and nothing else, and
            // must find the override there.
            Sale saleWithOverride = sale.grantOverride(managerId);

            txOps.doInTransaction(() -> gatewayOps.saveSale(saleWithOverride));

            // the options of the sale as it is now stored: it offers the operation the
            // override authorizes, and no second override
            presenter.presentSuccessfulAuthorizationOfOverride(saleWithOverride, offeredBy(saleWithOverride));

        } catch (SubcaseAlreadyPresented e) {
            // the actor has been shown the refusal: nothing is left to present
        } catch (Exception e) {
            presenter.presentError(e);
        }
    }

    @Override
    public void cashierEntersItemAtManualPrice(String saleIdArg, String descriptionArg, String priceArg,
                                               String quantityArg) {
        try {

            // actor: Cashier, who continues with a sale of their own; a refusal is
            // presented by the subcase
            Sale sale = continueSale.cashierContinuesSale(saleIdArg);

            /*
                The guard, and here it is the whole rule of the override. A sale offers
                this step only while it holds an override which is not spent: the
                Cashier is not refused for lacking one, the step is not there. A request
                which comes all the same (a page which still shows the form after the
                override was spent, or no page at all) meets the outcome every missing
                option has.
             */
            Set<ProcessSaleOption> options = offeredBy(sale);
            if (!options.contains(ENTER_ITEM_AT_MANUAL_PRICE)) {
                presenter.presentErrorIfOptionIsNotOffered(sale, ENTER_ITEM_AT_MANUAL_PRICE, options);
                return;
            }

            // extension 3a-2b: no identifier, so a description for the receipt, the price
            // on the tag and a quantity. A rejected entry leaves the sale as it is
            // stored: the override is not spent, and the options are these.
            String description;
            Money unitPrice;
            Quantity quantity;
            try {
                description = SaleLine.parseDescription(descriptionArg);
                unitPrice = Money.parse(priceArg);
                quantity = Quantity.parse(quantityArg);
            } catch (InvalidDomainObjectError e) {
                presenter.presentErrorIfManualPriceEntryIsMalformed(sale, descriptionArg, priceArg, quantityArg,
                        options);
                return;
            }

            // extension *a, steps 2 and 3: the one operation the override authorizes.
            // The sale builds the line itself and names on it the Manager whose override
            // it spends: this use case never handles who authorized the price.
            Sale saleWithLine = sale.recordLineAtManualPrice(description, unitPrice, quantity);

            // the line and the spent override are one write. If the sale was written
            // since it was loaded (the same override used from two pages), the save
            // fails and nothing of this entry is kept.
            txOps.doInTransaction(() -> gatewayOps.saveSale(saleWithLine));

            // back in Cashier-authorized mode: the sale offers a new override, and no
            // longer this step
            presenter.presentSuccessfulEntryOfItemAtManualPrice(saleWithLine, offeredBy(saleWithLine));

        } catch (SubcaseAlreadyPresented e) {
            // the actor has been shown the refusal: nothing is left to present
        } catch (Exception e) {
            presenter.presentError(e);
        }
    }

}
