package com.github.posclean.core.model.sale;

import com.github.posclean.core.model.InvalidDomainObjectError;
import com.github.posclean.core.model.InvalidStateTransitionError;
import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.money.Money;
import com.github.posclean.core.model.user.UserId;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SaleTest {

    static final UserId CASHIER = new UserId("cashier");

    @Test
    void saleCannotBeBuiltWithoutIdOrCashier() {
        assertThatThrownBy(() -> Sale.builder().cashierId(CASHIER).build())
                .isInstanceOf(InvalidDomainObjectError.class);
        assertThatThrownBy(() -> Sale.builder().id(new SaleId("7K3QWD")).build())
                .isInstanceOf(InvalidDomainObjectError.class);
    }

    @Test
    void salesAreEqualByIdOnly() {
        Sale sale = Sale.builder().id(new SaleId("7K3QWD")).cashierId(CASHIER).build();
        Sale sameId = Sale.builder().id(new SaleId("7K3QWD")).cashierId(new UserId("other")).version(3).build();
        Sale otherId = Sale.builder().id(new SaleId("B9XM2P")).cashierId(CASHIER).build();

        assertThat(sale).isEqualTo(sameId).isNotEqualTo(otherId);
    }

    @Test
    void saleIdIsNotBlank() {
        assertThatThrownBy(() -> new SaleId(null)).isInstanceOf(InvalidDomainObjectError.class);
        assertThatThrownBy(() -> new SaleId(" ")).isInstanceOf(InvalidDomainObjectError.class);
        assertThat(new SaleId("7K3QWD").getValue()).isEqualTo("7K3QWD");
    }

    @Test
    void userIdIsNotBlank() {
        assertThatThrownBy(() -> new UserId(null)).isInstanceOf(InvalidDomainObjectError.class);
        assertThatThrownBy(() -> new UserId("  ")).isInstanceOf(InvalidDomainObjectError.class);
    }

    // lines

    @Test
    void saleBuiltWithoutLinesHasNoneAndTotalsZero() {
        Sale sale = sale();

        assertThat(sale.getLines()).isEmpty();
        assertThat(sale.total()).isEqualTo(Money.ZERO);
        assertThat(sale.getVersion()).isNull();
    }

    @Test
    void saleCannotBeBuiltWithMissingLine() {
        List<SaleLine> linesWithHole = new ArrayList<>();
        linesWithHole.add(line("1001", "2.50", 1));
        linesWithHole.add(null);

        assertThatThrownBy(() -> Sale.builder().id(new SaleId("7K3QWD")).cashierId(CASHIER)
                .lines(linesWithHole).build())
                .isInstanceOf(InvalidDomainObjectError.class);
    }

    @Test
    void linesOfSaleDoNotChangeWithTheListItWasBuiltFrom() {
        List<SaleLine> lines = new ArrayList<>(List.of(line("1001", "2.50", 1)));
        Sale sale = Sale.builder().id(new SaleId("7K3QWD")).cashierId(CASHIER).lines(lines).build();

        lines.add(line("1002", "4.25", 1));

        assertThat(sale.getLines()).hasSize(1);
        assertThatThrownBy(() -> sale.getLines().add(line("1003", "1.95", 1)))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void recordingLineGivesSaleWithThatLineLastAndLeavesTheSaleItWasRecordedOnUnchanged() {
        Sale loaded = Sale.builder().id(new SaleId("7K3QWD")).cashierId(CASHIER).version(4).build();
        SaleLine first = line("1001", "2.50", 2);
        SaleLine second = line("1002", "4.25", 1);

        Sale withOne = loaded.recordLine(first);
        Sale withTwo = withOne.recordLine(second);

        assertThat(loaded.getLines()).isEmpty();
        assertThat(withOne.getLines()).containsExactly(first);
        assertThat(withTwo.getLines()).containsExactly(first, second);
        // still the same sale, in the state it was loaded in
        assertThat(withTwo).isEqualTo(loaded);
        assertThat(withTwo.getCashierId()).isEqualTo(CASHIER);
        assertThat(withTwo.getVersion()).isEqualTo(4);
    }

    @Test
    void sameItemEnteredTwiceMakesTwoLines() {
        SaleLine line = line("1001", "2.50", 1);

        Sale sale = sale().recordLine(line).recordLine(line);

        assertThat(sale.getLines()).containsExactly(line, line);
        assertThat(sale.total()).isEqualTo(money("5.00"));
    }

    @Test
    void totalOfLineIsItsPriceTimesItsQuantityAndTotalOfSaleTheSumOfItsLines() {
        SaleLine tofu = line("1001", "2.50", 2);
        SaleLine apples = line("1005", "2.99", 3);

        assertThat(tofu.total()).isEqualTo(money("5.00"));
        assertThat(apples.total()).isEqualTo(money("8.97"));
        assertThat(sale().recordLine(tofu).recordLine(apples).total()).isEqualTo(money("13.97"));
    }

    // status, tax and the transitions

    @Test
    void saleBuiltWithoutStatusIsInItemEntryAndHasNoTax() {
        Sale sale = sale();

        assertThat(sale.getStatus()).isEqualTo(SaleStatus.ITEM_ENTRY);
        assertThat(sale.getTax()).isNull();
        assertThat(sale.acceptsItems()).isTrue();
    }

    @Test
    void itemEntryCanBeEndedOnceTheSaleHasLine() {
        assertThat(sale().canEndItemEntry()).isFalse();
        assertThat(sale().recordLine(line("1001", "2.50", 1)).canEndItemEntry()).isTrue();
    }

    @Test
    void endingItemEntryGivesSaleAwaitingPaymentWithItsTaxAndLeavesTheSaleItWasEndedOnUnchanged() {
        SaleLine tofu = line("1001", "2.50", 2);
        Sale inItemEntry = Sale.builder().id(new SaleId("7K3QWD")).cashierId(CASHIER).version(4).build()
                .recordLine(tofu);

        Sale awaitingPayment = inItemEntry.endItemEntry(money("0.40"));

        assertThat(awaitingPayment.getStatus()).isEqualTo(SaleStatus.AWAITING_PAYMENT);
        assertThat(awaitingPayment.getTax()).isEqualTo(money("0.40"));
        assertThat(awaitingPayment.acceptsItems()).isFalse();
        assertThat(awaitingPayment.canEndItemEntry()).isFalse();
        // still the same sale, with its lines, in the state it was loaded in
        assertThat(awaitingPayment).isEqualTo(inItemEntry);
        assertThat(awaitingPayment.getLines()).containsExactly(tofu);
        assertThat(awaitingPayment.getCashierId()).isEqualTo(CASHIER);
        assertThat(awaitingPayment.getVersion()).isEqualTo(4);

        assertThat(inItemEntry.getStatus()).isEqualTo(SaleStatus.ITEM_ENTRY);
        assertThat(inItemEntry.getTax()).isNull();
    }

    @Test
    void totalWithTaxIsTheSumOfTheLinesAndOfTheTax() {
        Sale awaitingPayment = sale()
                .recordLine(line("1001", "2.50", 1))
                .recordLine(line("1005", "2.99", 3))
                .endItemEntry(money("0.92"));

        assertThat(awaitingPayment.total()).isEqualTo(money("11.47"));
        assertThat(awaitingPayment.totalWithTax()).isEqualTo(money("12.39"));
    }

    @Test
    void saleInItemEntryHasNoTotalWithTax() {
        Sale inItemEntry = sale().recordLine(line("1001", "2.50", 1));

        assertThatThrownBy(inItemEntry::totalWithTax).isInstanceOf(IllegalStateException.class);
    }

    /*
        A transition refuses the state it cannot leave. The use cases ask before they
        call, so none of these is how an actor is told "not now".
     */

    @Test
    void itemEntryCannotBeEndedOnSaleWithoutLine() {
        assertThatThrownBy(() -> sale().endItemEntry(Money.ZERO))
                .isInstanceOf(InvalidStateTransitionError.class);
    }

    @Test
    void itemEntryCannotBeEndedTwice() {
        Sale awaitingPayment = sale().recordLine(line("1001", "2.50", 1)).endItemEntry(money("0.20"));

        assertThatThrownBy(() -> awaitingPayment.endItemEntry(money("0.20")))
                .isInstanceOf(InvalidStateTransitionError.class);
    }

    @Test
    void lineCannotBeRecordedOnceItemEntryHasEnded() {
        Sale awaitingPayment = sale().recordLine(line("1001", "2.50", 1)).endItemEntry(money("0.20"));

        // the tax was calculated for the lines the sale has
        assertThatThrownBy(() -> awaitingPayment.recordLine(line("1002", "4.25", 1)))
                .isInstanceOf(InvalidStateTransitionError.class);
    }

    @Test
    void saleAwaitsPaymentExactlyWhenItHasItsTax() {
        List<SaleLine> lines = List.of(line("1001", "2.50", 1));

        assertThatThrownBy(() -> Sale.builder().id(new SaleId("7K3QWD")).cashierId(CASHIER).lines(lines)
                .status(SaleStatus.AWAITING_PAYMENT).build())
                .isInstanceOf(InvalidDomainObjectError.class);
        assertThatThrownBy(() -> Sale.builder().id(new SaleId("7K3QWD")).cashierId(CASHIER).lines(lines)
                .status(SaleStatus.ITEM_ENTRY).tax(money("0.20")).build())
                .isInstanceOf(InvalidDomainObjectError.class);

        // as the store hands over a sale which awaits payment
        Sale loaded = Sale.builder().id(new SaleId("7K3QWD")).cashierId(CASHIER).lines(lines)
                .status(SaleStatus.AWAITING_PAYMENT).tax(money("0.20")).version(2).build();
        assertThat(loaded.totalWithTax()).isEqualTo(money("2.70"));
    }

    @Test
    void lineCannotBeBuiltWithoutItemDescriptionPriceOrQuantity() {
        ItemId itemId = new ItemId("1001");
        Money price = money("2.50");
        Quantity one = new Quantity(1);

        assertThatThrownBy(() -> new SaleLine(null, "Tofu", price, one))
                .isInstanceOf(InvalidDomainObjectError.class);
        assertThatThrownBy(() -> new SaleLine(itemId, " ", price, one))
                .isInstanceOf(InvalidDomainObjectError.class);
        assertThatThrownBy(() -> new SaleLine(itemId, "Tofu", null, one))
                .isInstanceOf(InvalidDomainObjectError.class);
        assertThatThrownBy(() -> new SaleLine(itemId, "Tofu", price, null))
                .isInstanceOf(InvalidDomainObjectError.class);
    }

    @Test
    void itemIdIsNotBlank() {
        assertThatThrownBy(() -> new ItemId(null)).isInstanceOf(InvalidDomainObjectError.class);
        assertThatThrownBy(() -> new ItemId("  ")).isInstanceOf(InvalidDomainObjectError.class);
        assertThat(new ItemId("1001").getValue()).isEqualTo("1001");
    }

    // quantity

    @Test
    void quantityIsOneOrMore() {
        assertThatThrownBy(() -> new Quantity(0)).isInstanceOf(InvalidDomainObjectError.class);
        assertThatThrownBy(() -> new Quantity(-2)).isInstanceOf(InvalidDomainObjectError.class);
        assertThat(new Quantity(1).getValue()).isEqualTo(1);
    }

    @Test
    void quantityIsReadFromWhatWasTyped() {
        assertThat(Quantity.parse("3")).isEqualTo(new Quantity(3));
        assertThat(Quantity.parse(" 12 ")).isEqualTo(new Quantity(12));
    }

    @Test
    void whatIsNoWholeNumberOfOneOrMoreIsNoQuantity() {
        for (String text : new String[]{null, "", "  ", "0", "-1", "1.5", "2,5", "two", "99999999999"}) {
            assertThatThrownBy(() -> Quantity.parse(text))
                    .as("quantity typed as <%s>", text)
                    .isInstanceOf(InvalidDomainObjectError.class);
        }
    }

    private static Sale sale() {
        return Sale.builder().id(new SaleId("7K3QWD")).cashierId(CASHIER).build();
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
