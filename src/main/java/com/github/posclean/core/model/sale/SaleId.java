package com.github.posclean.core.model.sale;

import lombok.Value;

import static com.github.posclean.core.model.DomainValidation.notBlank;

/**
 * Identifies a sale. It is short, because a human reads it on a receipt and types it
 * back (Larman's UC1, extension 1a: resuming a suspended sale).
 */
@Value
public class SaleId {

    String value;

    public SaleId(String value) {
        this.value = notBlank(value, "Sale id");
    }

}
