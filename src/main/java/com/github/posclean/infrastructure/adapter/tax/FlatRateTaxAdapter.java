package com.github.posclean.infrastructure.adapter.tax;

import com.github.posclean.core.model.money.Money;
import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.port.tax.TaxOperationsOutputPort;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A stub of the tax calculator: one flat rate on the total of the sale, whatever is
 * sold. The tax calculator of a real store is another system; this adapter stands where
 * its client would.
 */
@Component
public class FlatRateTaxAdapter implements TaxOperationsOutputPort {

    private static final BigDecimal RATE = new BigDecimal("0.08");

    // an amount of money has no fraction smaller than a hundredth, and how a tax is
    // rounded to one is the calculator's rule
    private static final int DECIMALS = 2;

    @Override
    public Money calculateTax(Sale sale) {
        BigDecimal tax = sale.total().getAmount()
                .multiply(RATE)
                .setScale(DECIMALS, RoundingMode.HALF_UP);
        return new Money(tax);
    }

}
