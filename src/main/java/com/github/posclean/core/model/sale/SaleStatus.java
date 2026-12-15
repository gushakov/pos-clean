package com.github.posclean.core.model.sale;

/**
 * Where a sale stands in Larman's UC1. A status is added when an interaction first
 * leaves a sale in it.
 */
public enum SaleStatus {

    /**
     * Steps 3 and 4: the Cashier enters items. Larman's "item entry mode".
     */
    ITEM_ENTRY,

    /**
     * From step 5: the Cashier has ended item entry, the total with taxes is known and
     * the Customer is asked to pay.
     */
    AWAITING_PAYMENT

}
