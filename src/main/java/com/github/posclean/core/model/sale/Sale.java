package com.github.posclean.core.model.sale;

import com.github.posclean.core.model.user.UserId;
import lombok.*;
import lombok.experimental.FieldDefaults;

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

    @Builder
    public Sale(SaleId id, UserId cashierId) {
        this.id = notNull(id, "Sale id");
        this.cashierId = notNull(cashierId, "Cashier id");
    }

}
