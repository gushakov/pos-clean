package com.github.posclean.core.usecase.checkout;

import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.port.ErrorHandlingPresenterOutputPort;

import java.util.List;
import java.util.Set;

/**
 * The outcomes of <em>Process Sale</em>. An outcome which leaves the actor at the
 * checkout carries the set of options they have next: the presenter renders a control
 * for each option of the set and for nothing else.
 */
public interface ProcessSalePresenterOutputPort extends ErrorHandlingPresenterOutputPort {

    void presentCheckout(List<Sale> salesOfCashier, Set<ProcessSaleOption> options);

    void presentSuccessfulStartOfNewSale(Sale sale, Set<ProcessSaleOption> options);

    void presentSuccessfulRecovery(Sale sale, Set<ProcessSaleOption> options);

    void presentErrorIfUserIsNotCashier();

    /**
     * @param saleId what was given as the id of a sale; it may not even be one
     */
    void presentErrorIfSaleIsNotFound(String saleId);

    /**
     * The sale itself is not handed over: it is not this Cashier's to see.
     */
    void presentErrorIfSaleBelongsToAnotherCashier(SaleId saleId);

}
