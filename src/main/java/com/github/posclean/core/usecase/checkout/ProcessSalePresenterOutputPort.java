package com.github.posclean.core.usecase.checkout;

import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.sale.Quantity;
import com.github.posclean.core.model.sale.Sale;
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

    /**
     * Step 4: the sale with the line just recorded as its last one, so with the
     * description and the price of the item and with the running total.
     */
    void presentSuccessfulEntryOfItem(Sale sale, Set<ProcessSaleOption> options);

    /**
     * Extension 3a: the identifier names no item, and the entry is rejected.
     *
     * @param sale the sale as it is stored, without the rejected entry
     */
    void presentErrorIfItemIsNotFound(Sale sale, ItemId itemId, Quantity quantity,
                                      Set<ProcessSaleOption> options);

    /**
     * What was entered is no item identifier with a quantity: one of them is missing, or
     * the quantity is no whole number of 1 or more. Nothing was looked up.
     *
     * @param sale     the sale as it is stored
     * @param itemId   what was given as the item identifier
     * @param quantity what was given as the quantity
     */
    void presentErrorIfItemEntryIsMalformed(Sale sale, String itemId, String quantity,
                                            Set<ProcessSaleOption> options);

    /**
     * For the interactions which act on no sale yet. One which acts on a sale leaves this
     * refusal, with the two about the sale itself, to the subcase it opens with.
     */
    void presentErrorIfUserIsNotCashier();

}
