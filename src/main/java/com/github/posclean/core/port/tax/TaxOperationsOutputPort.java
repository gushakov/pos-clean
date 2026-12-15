package com.github.posclean.core.port.tax;

import com.github.posclean.core.model.money.Money;
import com.github.posclean.core.model.sale.Sale;

/**
 * The tax calculator, which Larman has as an external service: the point of sale asks
 * it and never works out a tax itself. Rates, agencies and rounding are the
 * calculator's.
 *
 * <p>The port declares no error yet: its one adapter cannot fail. An error type arrives
 * with a calculator which can be unreachable (extension 5a).
 */
public interface TaxOperationsOutputPort {

    /**
     * The tax on the sale as it is. The calculation is a question without effect on the
     * calculator's side: asking twice, or asking and then not saving the answer, leaves
     * nothing to undo.
     *
     * @param sale handed over whole: what a calculator needs of it (the lines today, a
     *             tax-exempt status later) is its own business
     * @return the tax, an amount of money like any other
     */
    Money calculateTax(Sale sale);

}
