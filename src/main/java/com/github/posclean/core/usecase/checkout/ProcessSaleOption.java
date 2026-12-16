package com.github.posclean.core.usecase.checkout;

import com.github.posclean.core.model.sale.Sale;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * What an actor may do next at the checkout. There is one constant per interaction of
 * <em>Process Sale</em> which an actor reaches through a control, and a constant exists
 * only once its interaction does.
 *
 * <p>Which step may come next is a rule of this use case, not of the model: it depends on
 * who is asking and on more than one sale, and another use case over the same sales would
 * offer other steps. The model says what state a sale is in; the use case decides the set
 * of options from stored state and hands it to its presenter, which renders each option
 * as a control. Nothing else decides whether a control is shown.
 */
public enum ProcessSaleOption {

    /**
     * Larman's UC1, step 2: Cashier starts a new sale.
     */
    START_NEW_SALE,

    /**
     * Larman's UC1, extension *b: Cashier requests the recovery of a sale they have
     * started.
     */
    REQUEST_RECOVERY,

    /**
     * Larman's UC1, steps 3 and 4 with extension 3b: Cashier enters an item identifier,
     * and a quantity, into a sale.
     */
    ENTER_ITEM,

    /**
     * Larman's UC1, extension 3a-2b: Cashier enters an item which has no identifier, at
     * the price on its tag. A Manager-mode operation: offered only while the sale holds
     * an override which is not spent.
     */
    ENTER_ITEM_AT_MANUAL_PRICE,

    /**
     * Larman's UC1, step 5: Cashier ends item entry, and the System presents the total
     * with taxes calculated. His system operation {@code endSale}.
     */
    END_ITEM_ENTRY,

    /**
     * Larman's UC1, extension *a: Manager authorizes an override operation, at the
     * register of the Cashier. The one option of a sale which is taken by another actor
     * than its Cashier.
     */
    AUTHORIZE_OVERRIDE;

    /**
     * The steps a sale offers next: Larman's step ranges ("3-6a", "2-4a") and his modes
     * ("Manager-authorized mode"), as one function of the stored state of the sale. It
     * serves twice. Each outcome which presents a sale hands this set to the presenter,
     * which renders one control per option; and each interaction on a sale checks its
     * own option against this set before it does anything else. What a page offered and
     * what the System accepts are then computed by the same function, from the same
     * stored state.
     *
     * <p>The function composes what the model says of itself. The override of a Manager
     * is stored with the sale, so it reaches this function as a predicate of the sale
     * like the others. It is still where an option will come to depend on more than the
     * sale: on the actor, on the other sales of the Cashier.
     *
     * <p>The override changes what is offered, not what is admitted: an item at a manual
     * price is not a step the Cashier may try and be refused, it is a step which is not
     * there until a Manager has authorized it. In his extensions 3a-2b and 4a Larman
     * puts the override before the entry.
     *
     * <p>A sale which awaits payment offers nothing for now: no payment interaction
     * exists, and an option exists only once its interaction does.
     */
    public static Set<ProcessSaleOption> offeredBy(Sale sale) {
        Set<ProcessSaleOption> options = EnumSet.noneOf(ProcessSaleOption.class);
        if (sale.acceptsItems()) {
            options.add(ENTER_ITEM);
        }
        if (sale.acceptsItemsAtManualPrice()) {
            options.add(ENTER_ITEM_AT_MANUAL_PRICE);
        }
        if (sale.canEndItemEntry()) {
            options.add(END_ITEM_ENTRY);
        }
        if (sale.acceptsOverride()) {
            options.add(AUTHORIZE_OVERRIDE);
        }
        return Collections.unmodifiableSet(options);
    }

}
