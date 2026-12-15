package com.github.posclean.core.port.persistence;

import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.model.user.UserId;
import com.github.posclean.core.port.concurrency.OptimisticLockingError;

import java.util.List;
import java.util.Optional;

/**
 * Loads and saves the model. Every method raises {@link PersistenceOperationsError} when
 * the store fails.
 */
public interface PersistenceGatewayOutputPort {

    /**
     * Saves a sale with its lines. A sale which was never saved is added, and its id
     * must not be taken: a taken id is a fault of the store. A sale which was loaded
     * replaces what is stored, provided nothing has been written since it was loaded.
     *
     * @throws OptimisticLockingError if the sale was written by another save since it
     *                                was loaded
     */
    void saveSale(Sale sale);

    /**
     * The sale with the given id, if there is one.
     */
    Optional<Sale> findSale(SaleId saleId);

    /**
     * The sales the given Cashier has started, in the order of their ids.
     */
    List<Sale> findSalesOfCashier(UserId cashierId);

}
