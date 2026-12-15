package com.github.posclean.infrastructure.adapter.tax;

import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.money.Money;
import com.github.posclean.core.model.sale.Quantity;
import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.model.sale.SaleLine;
import com.github.posclean.core.model.user.UserId;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class FlatRateTaxAdapterTest {

    FlatRateTaxAdapter adapter = new FlatRateTaxAdapter();

    @Test
    void taxIsEightPerCentOfTheTotalOfTheSale() {
        Sale sale = sale().recordLine(line("1002", "4.25", 4));

        // 8 % of 17.00
        assertThat(adapter.calculateTax(sale)).isEqualTo(money("1.36"));
    }

    @Test
    void taxIsRoundedToTheNearestHundredth() {
        // 8 % of 11.47 is 0.9176: up
        assertThat(adapter.calculateTax(sale().recordLine(line("1001", "2.50", 1)).recordLine(line("1005", "2.99", 3))))
                .isEqualTo(money("0.92"));
        // 8 % of 2.99 is 0.2392: up
        assertThat(adapter.calculateTax(sale().recordLine(line("1005", "2.99", 1)))).isEqualTo(money("0.24"));
        // 8 % of 0.31 is 0.0248: down
        assertThat(adapter.calculateTax(sale().recordLine(line("0031", "0.31", 1)))).isEqualTo(money("0.02"));
        // 8 % of a whole number of hundredths never falls halfway between two hundredths
    }

    @Test
    void saleWithoutLinesHasNoTax() {
        assertThat(adapter.calculateTax(sale())).isEqualTo(Money.ZERO);
    }

    private static Sale sale() {
        return Sale.builder().id(new SaleId("7K3QWD")).cashierId(new UserId("cashier")).build();
    }

    private static SaleLine line(String itemId, String unitPrice, int quantity) {
        return SaleLine.builder()
                .itemId(new ItemId(itemId))
                .description("Item " + itemId)
                .unitPrice(money(unitPrice))
                .quantity(new Quantity(quantity))
                .build();
    }

    private static Money money(String amount) {
        return new Money(new BigDecimal(amount));
    }

}
