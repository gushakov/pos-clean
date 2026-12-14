package com.github.posclean.core.port.persistence;

import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.user.UserId;

import java.util.List;

/**
 * Loads and saves the model. Every method raises {@link PersistenceOperationsError} when
 * the store fails.
 */
public interface PersistenceGatewayOutputPort {

    /**
     * Saves a sale which has never been saved.
     */
    void saveNewSale(Sale sale);

    /**
     * The sales the given Cashier has started, in the order of their ids.
     */
    List<Sale> findSalesOfCashier(UserId cashierId);

}
