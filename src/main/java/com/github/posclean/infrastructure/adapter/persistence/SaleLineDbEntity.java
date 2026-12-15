package com.github.posclean.infrastructure.adapter.persistence;

import lombok.Value;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;

/**
 * A row of the table {@code sale_line}. It has no id of its own: a line is found
 * through its sale, and Spring Data JDBC rewrites the lines of a sale when it saves it.
 */
@Table("sale_line")
@Value
public class SaleLineDbEntity {

    String itemId;

    String description;

    BigDecimal unitPrice;

    int quantity;

}
