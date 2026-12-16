package com.github.posclean.infrastructure.adapter.web.checkout;

import lombok.Builder;
import lombok.Value;

import java.util.List;

/**
 * The checkout as a template shows it: the sales the Cashier has started, and a flag per
 * option handed over. See {@link SaleView}.
 */
@Value
@Builder
public class CheckoutView {

    boolean startOfNewSaleOffered;

    boolean withSales;

    List<String> saleIds;

    /**
     * Whether a sale of the list is a link to itself.
     */
    boolean recoveryOffered;

}
