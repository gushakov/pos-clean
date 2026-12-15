package com.github.posclean.core.usecase.continuesale;

import com.github.posclean.core.model.sale.SaleId;

/**
 * The outcomes {@link ContinueSaleSubcase} presents itself: the three refusals which keep
 * a user from continuing with a sale. The port extends nothing. The subcase has no
 * catch-all of its own, so an unforeseen fault is presented by the interaction which
 * called it.
 */
public interface ContinueSalePresenterOutputPort {

    void presentErrorIfUserIsNotCashier();

    /**
     * @param saleId what was given as the id of a sale; it may not even be one
     */
    void presentErrorIfSaleIsNotFound(String saleId);

    /**
     * The sale itself is not handed over: it is not this Cashier's to see.
     */
    void presentErrorIfSaleBelongsToAnotherCashier(SaleId saleId);

}
