package com.github.posclean.core.usecase.continuesale;

import com.github.posclean.core.model.InvalidDomainObjectError;
import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.posclean.core.port.security.InsufficientPrivilegesError;
import com.github.posclean.core.port.security.SaleBelongsToAnotherCashierError;
import com.github.posclean.core.port.security.SecurityOperationsOutputPort;
import com.github.posclean.core.usecase.SubcaseAlreadyPresented;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.util.Optional;

/**
 * The opening of every interaction which acts on an existing sale. An interaction keeps
 * nothing between two requests: the next request brings the id of the sale and nothing
 * else, and the sale is found again from it. The name is Larman's, UC1 extension 1a,
 * step 3: "Cashier continues with sale".
 *
 * <p>A guarded prologue. Each call does one of two things and never both: it returns the
 * sale and presents nothing, or it presents a refusal and throws
 * {@link SubcaseAlreadyPresented}. Anything else it throws is an unforeseen fault, left
 * to the catch-all of the calling interaction.
 *
 * <p>Whether the sale offers the step the Cashier is taking is not decided here: the
 * options of a sale are the vocabulary of the use case which calls.
 */
@RequiredArgsConstructor
@FieldDefaults(makeFinal = true, level = AccessLevel.PRIVATE)
public class ContinueSaleSubcase {

    ContinueSalePresenterOutputPort presenter;
    SecurityOperationsOutputPort securityOps;
    PersistenceGatewayOutputPort gatewayOps;

    /**
     * @param saleIdArg what the request gave as the id of the sale
     * @return the sale with that id, started by the Cashier who is asking
     * @throws SubcaseAlreadyPresented if a refusal has been presented
     */
    public Sale cashierContinuesSale(String saleIdArg) {

        // actor: Cashier; asserted before the load, so that a user who is no Cashier is
        // told so whatever the id names
        try {
            securityOps.assertThatUserIsCashier();
        } catch (InsufficientPrivilegesError e) {
            presenter.presentErrorIfUserIsNotCashier();
            throw new SubcaseAlreadyPresented();
        }

        SaleId saleId;
        try {
            saleId = new SaleId(saleIdArg);
        } catch (InvalidDomainObjectError e) {
            // what is not an id names no sale
            presenter.presentErrorIfSaleIsNotFound(saleIdArg);
            throw new SubcaseAlreadyPresented();
        }

        Optional<Sale> saleOpt = gatewayOps.findSale(saleId);
        if (saleOpt.isEmpty()) {
            presenter.presentErrorIfSaleIsNotFound(saleIdArg);
            throw new SubcaseAlreadyPresented();
        }
        Sale sale = saleOpt.get();

        // a sale in progress belongs to the Cashier who started it
        try {
            securityOps.assertThatUserIsCashierOfSale(sale);
        } catch (SaleBelongsToAnotherCashierError e) {
            presenter.presentErrorIfSaleBelongsToAnotherCashier(saleId);
            throw new SubcaseAlreadyPresented();
        }

        return sale;
    }

}
