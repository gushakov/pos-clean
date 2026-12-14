package com.github.posclean.core.port.security;

import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.user.UserId;

/**
 * Who the current user is and what they may do. An adapter implements the primitives;
 * the assertions are written here, in the language of the use cases.
 */
public interface SecurityOperationsOutputPort {

    String ROLE_CASHIER = "CASHIER";

    /**
     * @throws AuthenticationRequiredError if no user is authenticated
     */
    UserId userUniqueId();

    /**
     * @throws AuthenticationRequiredError if no user is authenticated
     */
    boolean hasRole(String role);

    /**
     * @throws InsufficientPrivilegesError if the user is not a Cashier
     * @throws AuthenticationRequiredError if no user is authenticated
     */
    default void assertThatUserIsCashier() {
        if (!hasRole(ROLE_CASHIER)) {
            throw new InsufficientPrivilegesError(ROLE_CASHIER);
        }
    }

    /**
     * A sale in progress belongs to the Cashier who started it.
     *
     * @throws SaleBelongsToAnotherCashierError if the user did not start the sale
     * @throws AuthenticationRequiredError      if no user is authenticated
     */
    default void assertThatUserIsCashierOfSale(Sale sale) {
        if (!userUniqueId().equals(sale.getCashierId())) {
            throw new SaleBelongsToAnotherCashierError(sale.getId());
        }
    }

}
