package com.github.posclean.infrastructure.adapter.web.checkout;

import lombok.Builder;
import lombok.Value;

import java.util.List;

/**
 * A sale as a template shows it, built by the presenter from the sale, from the options
 * the use case handed over and from the outcome. It holds texts and flags and nothing of
 * the model: the template moves it to the page and decides nothing.
 *
 * <p>A control with inputs is an object, which is there exactly when its option is and
 * carries what the control shows. A control without input is a flag.
 */
@Value
@Builder
public class SaleView {

    String saleId;

    /*
        The sale as it is stored.
     */

    boolean withLines;

    List<SaleLineView> lines;

    /**
     * The total of the lines, before taxes: the running total of a sale in item entry,
     * the subtotal of a sale which has its tax.
     */
    String subtotal;

    /**
     * Whether the tax of the sale is known. {@link #tax} and {@link #total} are
     * {@code null} as long as it is not.
     */
    boolean taxed;

    String tax;

    /**
     * The total with taxes.
     */
    String total;

    boolean awaitingPayment;

    /*
        What the outcome says, beyond the sale: one of these at most.
     */

    /**
     * The step which was taken is not one the sale offers.
     */
    boolean optionNotOffered;

    boolean itemNotFound;

    /**
     * The item identifier which names no item; {@code null} unless {@link #itemNotFound}.
     */
    String rejectedItemId;

    boolean itemEntryMalformed;

    boolean overrideCodeNotAccepted;

    boolean manualPriceEntryMalformed;

    /*
        The controls: one per option handed over, none otherwise.
     */

    /**
     * {@code null} when entering an item is not offered.
     */
    ItemForm itemForm;

    /**
     * {@code null} when entering an item at a manual price is not offered.
     */
    ManualPriceForm manualPriceForm;

    boolean endItemEntryOffered;

    boolean overrideOffered;

    /**
     * The control to enter an item, with what its fields hold: nothing typed and a
     * quantity of 1, or what the Cashier typed in an entry which was rejected.
     */
    @Value
    @Builder
    public static class ItemForm {

        String itemId;

        String quantity;

        /**
         * Whether the item identifier takes the focus when the sale is shown.
         */
        boolean focused;

    }

    /**
     * The control to enter an item at a manual price, with what its fields hold.
     */
    @Value
    @Builder
    public static class ManualPriceForm {

        /**
         * The Manager whose override the entry will spend.
         */
        String authorizedBy;

        String description;

        String price;

        String quantity;

    }

}
