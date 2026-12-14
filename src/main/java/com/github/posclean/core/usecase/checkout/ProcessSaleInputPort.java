package com.github.posclean.core.usecase.checkout;

/**
 * Larman's UC1, <em>Process Sale</em>: one method per interaction, each named after the
 * actor who initiates it. The step and extension labels in the comments are Larman's.
 */
public interface ProcessSaleInputPort {

    /**
     * The Cashier arrives at the checkout, identified and authenticated (the
     * precondition of UC1), and is shown where they may go from there.
     */
    void cashierVisitsCheckout();

    /**
     * Step 2: Cashier starts a new sale.
     */
    void cashierStartsNewSale();

    /**
     * Extension *b: Cashier requests the recovery of a sale, and the System reconstructs
     * its prior state from what is stored. Reloading the page of a sale is the smallest
     * case of it.
     *
     * @param saleId the id of the sale, as it was typed or carried by a link
     */
    void cashierRequestsRecovery(String saleId);

}
