package com.github.posclean.core.model.item;

import lombok.Value;

import static com.github.posclean.core.model.DomainValidation.notBlank;

/**
 * Identifies an item a Customer may purchase: what a scanner reads from a bar code and
 * what a Cashier types (Larman's UC1, step 3). The model does not know the coding scheme.
 */
@Value
public class ItemId {

    String value;

    public ItemId(String value) {
        this.value = notBlank(value, "Item id");
    }

}
