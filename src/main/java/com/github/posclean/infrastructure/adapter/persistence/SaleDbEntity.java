package com.github.posclean.infrastructure.adapter.persistence;

import lombok.Value;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A row of the table {@code sale}.
 */
@Table("sale")
@Value
public class SaleDbEntity {

    @Id
    String id;

    String cashierId;

}
