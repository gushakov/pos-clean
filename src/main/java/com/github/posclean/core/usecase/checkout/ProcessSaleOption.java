package com.github.posclean.core.usecase.checkout;

/**
 * What an actor may do next at the checkout. There is one constant per interaction of
 * <em>Process Sale</em> which an actor reaches through a control, and a constant exists
 * only once its interaction does.
 *
 * <p>Which step may come next is a rule of this use case, not of the model: it depends on
 * who is asking and on more than one sale, and another use case over the same sales would
 * offer other steps. The model says what state a sale is in; the use case decides the set
 * of options from stored state and hands it to its presenter, which renders each option
 * as a control. Nothing else decides whether a control is shown.
 */
public enum ProcessSaleOption {

    /**
     * Larman's UC1, step 2: Cashier starts a new sale.
     */
    START_NEW_SALE,

    /**
     * Larman's UC1, extension *b: Cashier requests the recovery of a sale they have
     * started.
     */
    REQUEST_RECOVERY,

    /**
     * Larman's UC1, steps 3 and 4 with extension 3b: Cashier enters an item identifier,
     * and a quantity, into a sale.
     */
    ENTER_ITEM

}
