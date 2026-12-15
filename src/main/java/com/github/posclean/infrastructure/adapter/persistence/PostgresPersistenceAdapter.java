package com.github.posclean.infrastructure.adapter.persistence;

import com.github.posclean.core.model.InvalidDomainObjectError;
import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.model.user.UserId;
import com.github.posclean.core.port.concurrency.OptimisticLockingError;
import com.github.posclean.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.posclean.core.port.persistence.PersistenceOperationsError;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * The persistence gateway: Spring Data JDBC for the rows, {@link DbMapper} between rows
 * and model. No Spring or JDBC exception leaves it; a stored row which no longer makes a
 * valid model is a fault of the store, wrapped like any other.
 */
@Component
@RequiredArgsConstructor
public class PostgresPersistenceAdapter implements PersistenceGatewayOutputPort {

    private final SaleDbEntityRepository saleRepo;
    private final DbMapper dbMapper;

    /*
        The id of a sale is assigned before it is saved, so it is the version which tells
        a new sale (none yet: insert) from a loaded one (update, checked against the
        version it was loaded with). An insert with an id which is already taken fails on
        the primary key; it never overwrites the other sale.

        A lost version check is caught first and apart: it is no fault of the store, and
        the broader catch below would otherwise file it as one.
     */
    @Transactional
    @Override
    public void saveSale(Sale sale) {
        try {
            saleRepo.save(dbMapper.convert(sale));
        } catch (OptimisticLockingFailureException e) {
            throw new OptimisticLockingError(
                    "Sale %s was written by another save since it was loaded"
                            .formatted(sale.getId().getValue()), e);
        } catch (DataAccessException e) {
            throw new PersistenceOperationsError(
                    "Cannot save sale %s".formatted(sale.getId().getValue()), e);
        }
    }

    @Override
    public Optional<Sale> findSale(SaleId saleId) {
        try {
            return saleRepo.findById(saleId.getValue()).map(dbMapper::convert);
        } catch (DataAccessException | InvalidDomainObjectError e) {
            throw new PersistenceOperationsError(
                    "Cannot load sale %s".formatted(saleId.getValue()), e);
        }
    }

    @Override
    public List<Sale> findSalesOfCashier(UserId cashierId) {
        try {
            return saleRepo.findByCashierIdOrderById(cashierId.getValue()).stream()
                    .map(dbMapper::convert)
                    .toList();
        } catch (DataAccessException | InvalidDomainObjectError e) {
            throw new PersistenceOperationsError(
                    "Cannot load the sales of cashier %s".formatted(cashierId.getValue()), e);
        }
    }

}
