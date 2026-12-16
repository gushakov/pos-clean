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
    static final UserId MANAGER = new UserId("manager");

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
    void lineCannotBeBuiltWithoutDescriptionPriceOrQuantity() {
        ItemId itemId = new ItemId("1001");
        Money price = money("2.50");
        Quantity one = new Quantity(1);

        assertThatThrownBy(() -> new SaleLine(itemId, " ", price, one, null))
                .isInstanceOf(InvalidDomainObjectError.class);
        assertThatThrownBy(() -> new SaleLine(itemId, "Tofu", null, one, null))
                .isInstanceOf(InvalidDomainObjectError.class);
        assertThatThrownBy(() -> new SaleLine(itemId, "Tofu", price, null, null))
                .isInstanceOf(InvalidDomainObjectError.class);
        assertThatThrownBy(() -> new SaleLine(itemId, "x".repeat(SaleLine.MAX_DESCRIPTION_LENGTH + 1), price, one, null))
                .isInstanceOf(InvalidDomainObjectError.class);
    }

    /*
        Where the description and the price of a line came from: the item of the
        catalog, the Manager who authorized the price, or both. Never neither.
     */
    @Test
    void lineWithoutItemNamesTheManagerWhoAuthorizedItsPrice() {
        ItemId itemId = new ItemId("1001");
        Money price = money("2.50");
        Quantity one = new Quantity(1);

        assertThatThrownBy(() -> new SaleLine(null, "Mug", price, one, null))
                .isInstanceOf(InvalidDomainObjectError.class);

        assertThat(new SaleLine(null, "Mug", price, one, MANAGER).getItemId()).isNull();
        assertThat(new SaleLine(itemId, "Tofu", price, one, null).getPriceAuthorizedBy()).isNull();
        // an item of the catalog at a price a Manager authorized: no interaction makes
        // one yet, and the line allows it
        assertThat(new SaleLine(itemId, "Tofu", price, one, MANAGER).getPriceAuthorizedBy()).isEqualTo(MANAGER);
    }

    @Test
    void descriptionIsReadFromWhatWasTyped() {
        assertThat(SaleLine.parseDescription("  Mug, blue ")).isEqualTo("Mug, blue");
        assertThat(SaleLine.parseDescription("x".repeat(SaleLine.MAX_DESCRIPTION_LENGTH)))
                .hasSize(SaleLine.MAX_DESCRIPTION_LENGTH);

        for (String text : new String[]{null, "", "   ", "x".repeat(SaleLine.MAX_DESCRIPTION_LENGTH + 1)}) {
            assertThatThrownBy(() -> SaleLine.parseDescription(text))
                    .as("description typed as <%s>", text)
                    .isInstanceOf(InvalidDomainObjectError.class);
        }
    }

    // the override of a Manager, and the item it authorizes

    @Test
    void saleHoldsNoOverrideUntilManagerAuthorizesOne() {
        Sale sale = sale();

        assertThat(sale.getOverrideGrantedBy()).isNull();
        assertThat(sale.acceptsOverride()).isTrue();
        assertThat(sale.acceptsItemsAtManualPrice()).isFalse();
    }

    @Test
    void grantingOverrideGivesSaleWhichHoldsItAndLeavesTheSaleItWasGrantedOnUnchanged() {
        SaleLine tofu = line("1001", "2.50", 2);
        Sale loaded = Sale.builder().id(new SaleId("7K3QWD")).cashierId(CASHIER).version(4).build()
                .recordLine(tofu);

        Sale withOverride = loaded.grantOverride(MANAGER);

        assertThat(withOverride.getOverrideGrantedBy()).isEqualTo(MANAGER);
        assertThat(withOverride.acceptsItemsAtManualPrice()).isTrue();
        // one override at a time
        assertThat(withOverride.acceptsOverride()).isFalse();
        // nothing else has changed: an item of the catalog is still entered as before
        assertThat(withOverride.acceptsItems()).isTrue();
        assertThat(withOverride.canEndItemEntry()).isTrue();
        assertThat(withOverride).isEqualTo(loaded);
        assertThat(withOverride.getLines()).containsExactly(tofu);
        assertThat(withOverride.getVersion()).isEqualTo(4);

        assertThat(loaded.getOverrideGrantedBy()).isNull();
    }

    @Test
    void recordingLineAtManualPriceSpendsTheOverrideAndNamesItsManagerOnTheLine() {
        SaleLine tofu = line("1001", "2.50", 2);
        Sale withOverride = Sale.builder().id(new SaleId("7K3QWD")).cashierId(CASHIER).version(4).build()
                .recordLine(tofu)
                .grantOverride(MANAGER);

        Sale withManualLine = withOverride.recordLineAtManualPrice("Mug, blue", money("4.50"), new Quantity(2));

        assertThat(withManualLine.getLines()).containsExactly(tofu, SaleLine.builder()
                .description("Mug, blue")
                .unitPrice(money("4.50"))
                .quantity(new Quantity(2))
                .priceAuthorizedBy(MANAGER)
                .build());
        assertThat(withManualLine.total()).isEqualTo(money("14.00"));
        // spent: the sale is back where a Manager can authorize another one
        assertThat(withManualLine.getOverrideGrantedBy()).isNull();
        assertThat(withManualLine.acceptsItemsAtManualPrice()).isFalse();
        assertThat(withManualLine.acceptsOverride()).isTrue();
        assertThat(withManualLine).isEqualTo(withOverride);
        assertThat(withManualLine.getVersion()).isEqualTo(4);

        assertThat(withOverride.getOverrideGrantedBy()).isEqualTo(MANAGER);
        assertThat(withOverride.getLines()).containsExactly(tofu);
    }

    @Test
    void priceOfZeroIsPriceForLineAtManualPrice() {
        Sale withManualLine = sale().grantOverride(MANAGER)
                .recordLineAtManualPrice("Free sample", Money.ZERO, new Quantity(1));

        assertThat(withManualLine.getLines()).singleElement()
                .satisfies(line -> assertThat(line.getUnitPrice()).isEqualTo(Money.ZERO));
        assertThat(withManualLine.total()).isEqualTo(Money.ZERO);
    }

    // entering an item of the catalog is no Manager-mode operation
    @Test
    void lineOfCatalogItemRecordedOnSaleWhichHoldsOverrideLeavesTheOverrideUnspent() {
        Sale withOverride = sale().grantOverride(MANAGER);

        Sale withLine = withOverride.recordLine(line("1001", "2.50", 1));

        assertThat(withLine.getOverrideGrantedBy()).isEqualTo(MANAGER);
        assertThat(withLine.acceptsItemsAtManualPrice()).isTrue();
    }

    // what the override authorized can no longer be done
    @Test
    void overrideWhichWasNotSpentEndsWithItemEntry() {
        Sale withOverride = sale().recordLine(line("1001", "2.50", 1)).grantOverride(MANAGER);

        Sale awaitingPayment = withOverride.endItemEntry(money("0.20"));

        assertThat(awaitingPayment.getOverrideGrantedBy()).isNull();
        assertThat(awaitingPayment.acceptsOverride()).isFalse();
        assertThat(awaitingPayment.acceptsItemsAtManualPrice()).isFalse();
    }

    @Test
    void overrideIsHeldBySaleInItemEntryOnly() {
        List<SaleLine> lines = List.of(line("1001", "2.50", 1));

        assertThatThrownBy(() -> Sale.builder().id(new SaleId("7K3QWD")).cashierId(CASHIER).lines(lines)
                .status(SaleStatus.AWAITING_PAYMENT).tax(money("0.20")).overrideGrantedBy(MANAGER).build())
                .isInstanceOf(InvalidDomainObjectError.class);

        // as the store hands over a sale which holds an override
        Sale loaded = Sale.builder().id(new SaleId("7K3QWD")).cashierId(CASHIER).lines(lines)
                .overrideGrantedBy(MANAGER).version(2).build();
        assertThat(loaded.acceptsItemsAtManualPrice()).isTrue();
    }

    @Test
    void overrideCannotBeGrantedTwiceNorOnceItemEntryHasEnded() {
        Sale withOverride = sale().grantOverride(MANAGER);
        Sale awaitingPayment = sale().recordLine(line("1001", "2.50", 1)).endItemEntry(money("0.20"));

        assertThatThrownBy(() -> withOverride.grantOverride(MANAGER))
                .isInstanceOf(InvalidStateTransitionError.class);
        assertThatThrownBy(() -> awaitingPayment.grantOverride(MANAGER))
                .isInstanceOf(InvalidStateTransitionError.class);
    }

    @Test
    void lineAtManualPriceCannotBeRecordedWithoutOverrideNorTwiceOnOne() {
        Sale spent = sale().grantOverride(MANAGER)
                .recordLineAtManualPrice("Mug, blue", money("4.50"), new Quantity(1));

        assertThatThrownBy(() -> sale().recordLineAtManualPrice("Mug, blue", money("4.50"), new Quantity(1)))
                .isInstanceOf(InvalidStateTransitionError.class);
        assertThatThrownBy(() -> spent.recordLineAtManualPrice("Mug, red", money("4.50"), new Quantity(1)))
                .isInstanceOf(InvalidStateTransitionError.class);
    }

    /*
        The transition which spends the override is the only door for a line whose price
        a Manager authorized: a caller which builds such a line itself, naming a Manager
        of its choice, is turned away, whatever the sale holds.
     */
    @Test
    void lineWhichNamesManagerIsNotRecordedThroughTheDoorOfTheCatalogItems() {
        SaleLine forged = SaleLine.builder().description("Mug, blue").unitPrice(money("0.01"))
                .quantity(new Quantity(1)).priceAuthorizedBy(MANAGER).build();

        assertThatThrownBy(() -> sale().recordLine(forged))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> sale().grantOverride(MANAGER).recordLine(forged))
                .isInstanceOf(IllegalArgumentException.class);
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
