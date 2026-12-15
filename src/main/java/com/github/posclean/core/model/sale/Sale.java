package com.github.posclean.core.model.sale;

import com.github.posclean.core.model.money.Money;
import com.github.posclean.core.model.user.UserId;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static com.github.posclean.core.model.DomainValidation.notNull;

/**
 * A sale a Cashier has started at the checkout. It holds what the interactions written
 * so far must persist or present, and nothing more.
 */
@Getter
@ToString
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Sale {

    @EqualsAndHashCode.Include
    SaleId id;

    /**
     * The Cashier who started the sale.
     */
    UserId cashierId;

    /**
     * The items entered so far, in the order of their entry. Never {@code null}, and
     * not modifiable.
     */
    @With(AccessLevel.PRIVATE)
    List<SaleLine> lines;

    /**
     * Set by the store when the sale is loaded and checked by it when the sale is saved,
     * so that of two writes made from the same stored state only the first succeeds. It
     * means nothing to the model; {@code null} for a sale which was never saved.
     */
    Integer version;

    @Builder
    public Sale(SaleId id, UserId cashierId, List<SaleLine> lines, Integer version) {
        this.id = notNull(id, "Sale id");
        this.cashierId = notNull(cashierId, "Cashier id");
        this.lines = copyOf(lines);
        this.version = version;
    }

    /**
     * Larman's UC1, step 4: the System records the sale line item.
     *
     * @return this sale with the line after those it already has
     */
    public Sale recordLine(SaleLine line) {
        Objects.requireNonNull(line);
        List<SaleLine> linesWithNewOne = new ArrayList<>(lines);
        linesWithNewOne.add(line);
        return withLines(linesWithNewOne);
    }

    /**
     * The running total: the sum of the totals of the lines, before taxes.
     */
    public Money total() {
        return lines.stream()
                .map(SaleLine::total)
                .reduce(Money.ZERO, Money::plus);
    }

    // a sale which is built without lines has none
    private static List<SaleLine> copyOf(List<SaleLine> lines) {
        if (lines == null) {
            return List.of();
        }
        lines.forEach(line -> notNull(line, "Sale line"));
        return List.copyOf(lines);
    }

}
