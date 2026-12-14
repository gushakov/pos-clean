package com.github.posclean.core.model.sale;

/**
 * What an actor may do next at the checkout. There is one constant per interaction of the
 * <em>Process Sale</em> use case, and a constant exists only once its interaction does.
 *
 * <p>A use case decides the set of options from stored state and hands it to its
 * presenter, which renders each option as a control. Nothing else decides whether a
 * control is shown.
 */
public enum SaleOption {

    /**
     * Larman's UC1, step 2: Cashier starts a new sale.
     */
    START_NEW_SALE

}
