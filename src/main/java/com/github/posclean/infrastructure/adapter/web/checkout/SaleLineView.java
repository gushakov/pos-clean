package com.github.posclean.infrastructure.adapter.web.checkout;

import lombok.Builder;
import lombok.Value;

/**
 * One line of a sale, as a template shows it: texts and flags. See {@link SaleView}.
 */
@Value
@Builder
public class SaleLineView {

    /**
     * Whether the line has an item identifier. A line entered at a manual price has none.
     */
    boolean withItemId;

    /**
     * {@code null} when the line has no item identifier.
     */
    String itemId;

    String description;

    String unitPrice;

    String quantity;

    String total;

    /**
     * Whether a Manager authorized the price of the line.
     */
    boolean priceAuthorized;

    /**
     * The Manager who authorized the price; {@code null} for the price of the catalog.
     */
    String priceAuthorizedBy;

}
