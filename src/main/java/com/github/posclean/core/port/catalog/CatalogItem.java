package com.github.posclean.core.port.catalog;

import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.money.Money;
import lombok.Value;

import static com.github.posclean.core.model.DomainValidation.notBlank;
import static com.github.posclean.core.model.DomainValidation.notNull;

/**
 * The catalog's answer about one item. It is the vocabulary of this port and no model:
 * a use case reads it and records what it says in a model of its own (a line of a sale),
 * and it is never handed to a presenter.
 */
@Value
public class CatalogItem {

    ItemId itemId;

    String description;

    Money price;

    public CatalogItem(ItemId itemId, String description, Money price) {
        this.itemId = notNull(itemId, "Item id");
        this.description = notBlank(description, "Description");
        this.price = notNull(price, "Price");
    }

}
