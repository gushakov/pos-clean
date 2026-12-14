package com.github.posclean.core.port.security;

import com.github.posclean.core.model.sale.SaleId;

public class SaleBelongsToAnotherCashierError extends SecurityError {

    public SaleBelongsToAnotherCashierError(SaleId saleId) {
        super("The user is not the Cashier of sale %s".formatted(saleId.getValue()), true);
    }

}
