package com.github.posclean.infrastructure.adapter.persistence;

import org.springframework.data.repository.ListCrudRepository;

import java.util.List;

public interface SaleDbEntityRepository extends ListCrudRepository<SaleDbEntity, String> {

    List<SaleDbEntity> findByCashierIdOrderById(String cashierId);

}
