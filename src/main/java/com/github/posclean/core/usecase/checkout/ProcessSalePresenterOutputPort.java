package com.github.posclean.core.usecase.checkout;

import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleOption;
import com.github.posclean.core.port.ErrorHandlingPresenterOutputPort;

import java.util.List;
import java.util.Set;

/**
 * The outcomes of <em>Process Sale</em>. An outcome which leaves the actor at the
 * checkout carries the set of options they have next: the presenter renders a control
 * for each option of the set and for nothing else.
 */
public interface ProcessSalePresenterOutputPort extends ErrorHandlingPresenterOutputPort {

    void presentCheckout(List<Sale> salesOfCashier, Set<SaleOption> options);

    void presentSuccessfulStartOfNewSale(Sale sale, Set<SaleOption> options);

    void presentErrorIfUserIsNotCashier();

}
