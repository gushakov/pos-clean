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

    /**
     * Steps 3 and 4: Cashier enters an item identifier; the System records the sale line
     * item and presents its description, its price and the running total. The Cashier
     * repeats the step until done, one line per entry.
     *
     * <p>Extension 3a: the identifier is not found; the System signals it and rejects
     * the entry. Typing the identifier instead of scanning it (3a-2a) is this
     * interaction again. Extension 3b: several of the same item are entered with a
     * quantity.
     *
     * @param saleId   the id of the sale, as carried by the control
     * @param itemId   the item identifier, as it was scanned or typed
     * @param quantity how many of the item, as it was typed: a whole number, 1 or more
     */
    void cashierEntersItem(String saleId, String itemId, String quantity);

    /**
     * Step 5: the Cashier is done entering items, and the System presents the total with
     * taxes calculated. Larman's system operation {@code endSale}. The taxes come from
     * the tax calculator, and the sale then awaits payment.
     *
     * <p>Not offered on a sale without a line, nor on one whose item entry has ended
     * already. Extension 5a (the tax calculator cannot be reached) waits for a
     * calculator which can fail.
     *
     * @param saleId the id of the sale, as carried by the control
     */
    void cashierEndsItemEntry(String saleId);

    /**
     * Extension *a: a Manager authorizes an override operation, and the System enters
     * Manager-authorized mode. The Manager does it at the register of the Cashier, by
     * entering an authorization code (Larman's variation *a), and does not sign in
     * there: the user of the session stays the Cashier, whose sale it is.
     *
     * <p>The override is stored with the sale and authorizes one operation, which spends
     * it (steps 2 and 3 of the extension). The only such operation so far is
     * {@link #cashierEntersItemAtManualPrice}. The Manager authorizes without seeing
     * what will be entered.
     *
     * <p>Not offered on a sale which holds an override already, nor on one whose item
     * entry has ended.
     *
     * @param saleId       the id of the sale, as carried by the control
     * @param overrideCode the authorization code, as the Manager typed it
     */
    void managerAuthorizesOverride(String saleId, String overrideCode);

    /**
     * Extension 3a-2b: the item has no identifier but a price on its tag. The Cashier
     * asks the Manager for an override, the Manager authorizes it (see
     * {@link #managerAuthorizesOverride}), and the Cashier enters the price manually. The
     * System records a line without an item identifier, which names the Manager who
     * authorized its price.
     *
     * <p>Offered only while the sale holds an override which is not spent, and it spends
     * it: one override, one item at a manual price. Extension 3c (a manual category code,
     * no Manager) is not written.
     *
     * @param saleId      the id of the sale, as carried by the control
     * @param description what is sold, as the Cashier typed it for the receipt
     * @param price       the price of one item, as it was typed: a plain decimal number
     *                    with two decimals at most; 0 is a price
     * @param quantity    how many of the item, as it was typed: a whole number, 1 or more
     */
    void cashierEntersItemAtManualPrice(String saleId, String description, String price, String quantity);

}
