package com.github.posclean.core.model.sale;

import com.github.posclean.core.model.InvalidDomainObjectError;
import com.github.posclean.core.model.InvalidStateTransitionError;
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
     * Never {@code null}: a sale which is built without a status is in item entry, where
     * every sale starts.
     */
    SaleStatus status;

    /**
     * The tax on the sale, as the tax calculator gave it when item entry ended: stored
     * when obtained and not calculated again. {@code null} as long as the sale is in
     * item entry.
     *
     * <p>The status and the tax are two facts. That item entry has ended is an act of
     * the Cashier; the tax is an answer from outside. As long as the tax calculator
     * always answers, a sale awaits payment exactly when it has its tax.
     */
    Money tax;

    /**
     * Set by the store when the sale is loaded and checked by it when the sale is saved,
     * so that of two writes made from the same stored state only the first succeeds. It
     * means nothing to the model; {@code null} for a sale which was never saved.
     */
    Integer version;

    @Builder
    public Sale(SaleId id, UserId cashierId, List<SaleLine> lines, SaleStatus status, Money tax,
                Integer version) {
        this.id = notNull(id, "Sale id");
        this.cashierId = notNull(cashierId, "Cashier id");
        this.lines = copyOf(lines);
        this.status = status == null ? SaleStatus.ITEM_ENTRY : status;
        this.tax = tax;
        this.version = version;

        if (this.status == SaleStatus.ITEM_ENTRY && tax != null) {
            throw new InvalidDomainObjectError("A sale in item entry has no tax yet");
        }
        if (this.status == SaleStatus.AWAITING_PAYMENT && tax == null) {
            throw new InvalidDomainObjectError("A sale which awaits payment has its tax");
        }
    }

    /*
        What the sale accepts. A use case composes these predicates into the options it
        offers its actor, and each transition below applies the same predicate to
        itself, so the two cannot drift apart.
     */

    /**
     * Whether an item can be entered: the sale is in item entry.
     */
    public boolean acceptsItems() {
        return status == SaleStatus.ITEM_ENTRY;
    }

    /**
     * Whether item entry can be ended: the sale is in item entry and has at least one
     * line. There is nothing to pay for on a sale without items.
     */
    public boolean canEndItemEntry() {
        return status == SaleStatus.ITEM_ENTRY && !lines.isEmpty();
    }

    /*
        Transitions. Each refuses the state it cannot leave, with
        InvalidStateTransitionError.

        A use case is expected to have asked first. It checks the step its actor is
        taking against the options the sale offers, and presents a step which is not
        offered as an outcome: that is how an actor is told "not now". A refusal raised
        here is never that. It means that a caller did not ask, and it travels as a
        fault.

        The use case's guard does not make this check redundant, nor the other way
        round. The guard answers for an option, a rule of one use case which may depend
        on more than the sale. The transition answers for the state, whoever calls. And
        the validating constructor cannot stand in for either: a sale which awaits
        payment with one more line is a valid sale, and only the transition knows which
        state it started from.
     */

    /**
     * Larman's UC1, step 4: the System records the sale line item.
     *
     * @return this sale with the line after those it already has
     * @throws InvalidStateTransitionError if the sale does not accept items. The tax of
     *                                     a sale which awaits payment was calculated for
     *                                     the lines it has
     */
    public Sale recordLine(SaleLine line) {
        Objects.requireNonNull(line);
        if (!acceptsItems()) {
            throw new InvalidStateTransitionError(
                    "Sale %s does not accept items: its status is %s".formatted(id.getValue(), status));
        }
        List<SaleLine> linesWithNewOne = new ArrayList<>(lines);
        linesWithNewOne.add(line);
        return withLines(linesWithNewOne);
    }

    /**
     * Larman's UC1, step 5: item entry is over and the taxes are calculated.
     *
     * @param tax the tax on this sale, as the tax calculator gave it
     * @return this sale awaiting payment, with its tax
     * @throws InvalidStateTransitionError if item entry cannot be ended on this sale
     */
    public Sale endItemEntry(Money tax) {
        Objects.requireNonNull(tax);
        if (!canEndItemEntry()) {
            throw new InvalidStateTransitionError(
                    "Item entry cannot be ended on sale %s: its status is %s and it has %d line(s)"
                            .formatted(id.getValue(), status, lines.size()));
        }
        return new Sale(id, cashierId, lines, SaleStatus.AWAITING_PAYMENT, tax, version);
    }

    /**
     * The running total: the sum of the totals of the lines, before taxes.
     */
    public Money total() {
        return lines.stream()
                .map(SaleLine::total)
                .reduce(Money.ZERO, Money::plus);
    }

    /**
     * Larman's UC1, step 5: the total with taxes, which is what the Customer is asked to
     * pay. It is computed from the lines and the stored tax, and is not stored itself.
     *
     * @throws IllegalStateException if the sale has no tax yet: the question has no
     *                               answer as long as the sale is in item entry
     */
    public Money totalWithTax() {
        if (tax == null) {
            throw new IllegalStateException(
                    "Sale %s has no tax yet: its status is %s".formatted(id.getValue(), status));
        }
        return total().plus(tax);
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
