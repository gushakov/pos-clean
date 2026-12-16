package com.github.posclean.core.model.sale;

import com.github.posclean.core.model.InvalidDomainObjectError;
import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.money.Money;
import com.github.posclean.core.model.user.UserId;
import lombok.Builder;
import lombok.Value;

import static com.github.posclean.core.model.DomainValidation.notBlank;
import static com.github.posclean.core.model.DomainValidation.notNull;

/**
 * One entry of an item in a sale (Larman's sale line item). The description and the
 * price are those the System obtained when the item was entered: they are facts of the
 * sale from then on, whatever the catalog says later.
 *
 * <p>A line says what was sold, at what price and how many. Where the description and the
 * price came from is said by one of two things, or by both: the item of the catalog, or
 * the Manager who authorized a price the catalog did not give. A line has at least one of
 * them.
 */
@Value
public class SaleLine {

    public static final int MAX_DESCRIPTION_LENGTH = 200;

    /**
     * The item of the catalog which was entered. {@code null} for an item entered
     * without an identifier, at a price the Cashier typed (Larman's UC1, extension
     * 3a-2b).
     */
    ItemId itemId;

    String description;

    /**
     * The price of one item.
     */
    Money unitPrice;

    Quantity quantity;

    /**
     * The Manager whose override authorized the price of this line. {@code null} when
     * the price is the one the System obtained for the item.
     */
    UserId priceAuthorizedBy;

    @Builder
    public SaleLine(ItemId itemId, String description, Money unitPrice, Quantity quantity,
                    UserId priceAuthorizedBy) {
        this.itemId = itemId;
        this.description = notTooLong(notBlank(description, "Description"));
        this.unitPrice = notNull(unitPrice, "Unit price");
        this.quantity = notNull(quantity, "Quantity");
        this.priceAuthorizedBy = priceAuthorizedBy;

        if (itemId == null && priceAuthorizedBy == null) {
            throw new InvalidDomainObjectError(
                    "A line without an item id names the Manager who authorized its price");
        }
    }

    /**
     * The description an actor has typed, without the blanks around it.
     *
     * @throws InvalidDomainObjectError if the text is blank, or longer than a description
     *                                  may be
     */
    public static String parseDescription(String text) {
        return notTooLong(notBlank(text, "Description").strip());
    }

    public Money total() {
        return unitPrice.times(quantity.getValue());
    }

    private static String notTooLong(String description) {
        if (description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new InvalidDomainObjectError(
                    "Description must not have more than %d characters".formatted(MAX_DESCRIPTION_LENGTH));
        }
        return description;
    }

}
