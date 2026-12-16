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
     * The Manager who has authorized an override on this sale which is not spent yet
     * (Larman's UC1, extension *a: "Manager-authorized mode"). {@code null} when the sale
     * holds no override, which is the ordinary case.
     *
     * <p>A sale holds one override at most. It is spent by the one operation it
     * authorizes, which records the Manager where the operation leaves its trace: on the
     * line whose price was authorized. An override which is not spent ends with item
     * entry.
     */
    UserId overrideGrantedBy;

    /**
     * Set by the store when the sale is loaded and checked by it when the sale is saved,
     * so that of two writes made from the same stored state only the first succeeds. It
     * means nothing to the model; {@code null} for a sale which was never saved.
     */
    Integer version;

    @Builder
    public Sale(SaleId id, UserId cashierId, List<SaleLine> lines, SaleStatus status, Money tax,
                UserId overrideGrantedBy, Integer version) {
        this.id = notNull(id, "Sale id");
        this.cashierId = notNull(cashierId, "Cashier id");
        this.lines = copyOf(lines);
        this.status = status == null ? SaleStatus.ITEM_ENTRY : status;
        this.tax = tax;
        this.overrideGrantedBy = overrideGrantedBy;
        this.version = version;

        if (this.status == SaleStatus.ITEM_ENTRY && tax != null) {
            throw new InvalidDomainObjectError("A sale in item entry has no tax yet");
        }
        if (this.status == SaleStatus.AWAITING_PAYMENT && tax == null) {
            throw new InvalidDomainObjectError("A sale which awaits payment has its tax");
        }
        if (this.status != SaleStatus.ITEM_ENTRY && overrideGrantedBy != null) {
            throw new InvalidDomainObjectError("An override is held by a sale in item entry only");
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

    /**
     * Whether a Manager can authorize an override: the sale is in item entry and holds
     * none. One override authorizes one operation; a second one is given once the first
     * is spent.
     */
    public boolean acceptsOverride() {
        return status == SaleStatus.ITEM_ENTRY && overrideGrantedBy == null;
    }

    /**
     * Whether an item can be entered at a price the Cashier types: the sale is in item
     * entry and holds an override which is not spent.
     */
    public boolean acceptsItemsAtManualPrice() {
        return status == SaleStatus.ITEM_ENTRY && overrideGrantedBy != null;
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
        // the only door for a line whose price a Manager authorized is the transition
        // which spends the override: a caller cannot name the Manager itself
        if (line.getPriceAuthorizedBy() != null) {
            throw new IllegalArgumentException(
                    "A line at an authorized price is recorded by spending the override of the sale");
        }
        if (!acceptsItems()) {
            throw new InvalidStateTransitionError(
                    "Sale %s does not accept items: its status is %s".formatted(id.getValue(), status));
        }
        return withLines(linesWith(line));
    }

    /**
     * Larman's UC1, extension *a, step 1: the System enters Manager-authorized mode.
     *
     * @param managerId the Manager who authorizes one override operation on this sale
     * @return this sale holding the override
     * @throws InvalidStateTransitionError if the sale does not accept an override: its
     *                                     item entry has ended, or it holds one already
     */
    public Sale grantOverride(UserId managerId) {
        Objects.requireNonNull(managerId);
        if (!acceptsOverride()) {
            throw new InvalidStateTransitionError(
                    "Sale %s does not accept an override: its status is %s and it %s"
                            .formatted(id.getValue(), status,
                                    overrideGrantedBy == null ? "holds none" : "holds one already"));
        }
        return new Sale(id, cashierId, lines, status, tax, managerId, version);
    }

    /**
     * Larman's UC1, extension 3a-2b: an item without an identifier is recorded at the
     * price the Cashier entered. It is the one operation the override of the sale
     * authorizes (extension *a, steps 2 and 3): the override is spent, and the line
     * names the Manager who gave it.
     *
     * <p>The line is built here and not handed over: who authorized its price is read
     * from the sale, the only place which knows.
     *
     * @return this sale with the line after those it already has, and without the override
     * @throws InvalidStateTransitionError if the sale holds no override, or does not
     *                                     accept items
     */
    public Sale recordLineAtManualPrice(String description, Money unitPrice, Quantity quantity) {
        if (!acceptsItemsAtManualPrice()) {
            throw new InvalidStateTransitionError(
                    "Sale %s does not accept an item at a manual price: its status is %s and it holds %s"
                            .formatted(id.getValue(), status,
                                    overrideGrantedBy == null ? "no override" : "an override"));
        }
        SaleLine line = SaleLine.builder()
                .description(description)
                .unitPrice(unitPrice)
                .quantity(quantity)
                .priceAuthorizedBy(overrideGrantedBy)
                .build();
        return new Sale(id, cashierId, linesWith(line), status, tax, null, version);
    }

    /**
     * Larman's UC1, step 5: item entry is over and the taxes are calculated.
     *
     * @param tax the tax on this sale, as the tax calculator gave it
     * @return this sale awaiting payment, with its tax. An override which was not spent
     * ends here: what it authorized can no longer be done
     * @throws InvalidStateTransitionError if item entry cannot be ended on this sale
     */
    public Sale endItemEntry(Money tax) {
        Objects.requireNonNull(tax);
        if (!canEndItemEntry()) {
            throw new InvalidStateTransitionError(
                    "Item entry cannot be ended on sale %s: its status is %s and it has %d line(s)"
                            .formatted(id.getValue(), status, lines.size()));
        }
        return new Sale(id, cashierId, lines, SaleStatus.AWAITING_PAYMENT, tax, null, version);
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

    private List<SaleLine> linesWith(SaleLine line) {
        List<SaleLine> linesWithNewOne = new ArrayList<>(lines);
        linesWithNewOne.add(line);
        return linesWithNewOne;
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
