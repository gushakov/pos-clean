package com.github.posclean.core.model.sale;

import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.money.Money;
import lombok.Builder;
import lombok.Value;

import static com.github.posclean.core.model.DomainValidation.notBlank;
import static com.github.posclean.core.model.DomainValidation.notNull;

/**
 * One entry of an item in a sale (Larman's sale line item). The description and the
 * price are those the System obtained when the item was entered: they are facts of the
 * sale from then on, whatever the catalog says later.
 */
@Value
public class SaleLine {

    ItemId itemId;

    String description;

    /**
     * The price of one item.
     */
    Money unitPrice;

    Quantity quantity;

    @Builder
    public SaleLine(ItemId itemId, String description, Money unitPrice, Quantity quantity) {
        this.itemId = notNull(itemId, "Item id");
        this.description = notBlank(description, "Description");
        this.unitPrice = notNull(unitPrice, "Unit price");
        this.quantity = notNull(quantity, "Quantity");
    }

    public Money total() {
        return unitPrice.times(quantity.getValue());
    }

}
