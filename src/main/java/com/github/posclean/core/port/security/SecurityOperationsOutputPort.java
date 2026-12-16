package com.github.posclean.core.port.security;

import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.user.UserId;

import java.util.Optional;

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
     * The Manager an override code belongs to. The code identifies and authenticates in
     * one piece, as a card swiped through a reader does (Larman's UC1, variation *a). It
     * says nothing of the user of the session, who stays who they are.
     *
     * @param overrideCode what was given as the code, possibly {@code null}
     * @return the Manager, or nothing if the code is the code of no Manager
     */
    Optional<UserId> findManagerByOverrideCode(String overrideCode);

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

    /**
     * A second actor at the register of the first: a Manager, who is not the user of the
     * session and is known by the override code they give.
     *
     * @return the Manager who gave the code
     * @throws OverrideCodeNotAcceptedError if the code is the code of no Manager
     */
    default UserId assertThatOverrideCodeIsOfManager(String overrideCode) {
        return findManagerByOverrideCode(overrideCode)
                .orElseThrow(OverrideCodeNotAcceptedError::new);
    }

}
