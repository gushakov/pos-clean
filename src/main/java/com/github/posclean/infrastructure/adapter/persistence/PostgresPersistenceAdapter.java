package com.github.posclean.infrastructure.adapter.persistence;

import com.github.posclean.core.model.InvalidDomainObjectError;
import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.model.user.UserId;
import com.github.posclean.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.posclean.core.port.persistence.PersistenceOperationsError;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.data.jdbc.core.JdbcAggregateOperations;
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

    private final JdbcAggregateOperations aggregateOps;
    private final SaleDbEntityRepository saleRepo;
    private final DbMapper dbMapper;

    /*
        The id of a sale is assigned before it is saved, so a repository's save() could
        not tell a new sale from an existing one: the insert is explicit. It also fails
        on an id which is already taken, where an update would overwrite the other sale.
     */
    @Transactional
    @Override
    public void saveNewSale(Sale sale) {
        try {
            aggregateOps.insert(dbMapper.convert(sale));
        } catch (DataAccessException e) {
            throw new PersistenceOperationsError(
                    "Cannot save new sale %s".formatted(sale.getId().getValue()), e);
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
