package com.github.posclean.core.usecase.checkout;

import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.money.Money;
import com.github.posclean.core.model.sale.Quantity;
import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.model.sale.SaleLine;
import com.github.posclean.core.model.user.UserId;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static com.github.posclean.core.usecase.checkout.ProcessSaleOption.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The function from the state of a sale to the steps it offers: one row per state.
 */
class ProcessSaleOptionTest {

    static final SaleLine TOFU = SaleLine.builder()
            .itemId(new ItemId("1001"))
            .description("Tofu, 400 g")
            .unitPrice(new Money(new BigDecimal("2.50")))
            .quantity(new Quantity(1))
            .build();

    @Test
    void saleInItemEntryWithoutLineOffersTheEntryOfAnItemOnly() {
        assertThat(offeredBy(sale())).containsExactly(ENTER_ITEM);
    }

    @Test
    void saleInItemEntryWithLineAlsoOffersTheEndOfItemEntry() {
        assertThat(offeredBy(sale().recordLine(TOFU))).containsExactly(ENTER_ITEM, END_ITEM_ENTRY);
    }

    // no payment interaction exists yet, and an option exists once its interaction does
    @Test
    void saleAwaitingPaymentOffersNothingYet() {
        Sale awaitingPayment = sale().recordLine(TOFU).endItemEntry(new Money(new BigDecimal("0.20")));

        assertThat(offeredBy(awaitingPayment)).isEmpty();
    }

    @Test
    void optionsOfTheCheckoutAreNeverOfferedByASale() {
        assertThat(offeredBy(sale().recordLine(TOFU))).doesNotContain(START_NEW_SALE, REQUEST_RECOVERY);
    }

    @Test
    void setOfOptionsCannotBeChangedByWhoReceivesIt() {
        assertThatThrownBy(() -> offeredBy(sale()).add(END_ITEM_ENTRY))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    private static Sale sale() {
        return Sale.builder().id(new SaleId("7K3QWD")).cashierId(new UserId("cashier")).build();
    }

}
