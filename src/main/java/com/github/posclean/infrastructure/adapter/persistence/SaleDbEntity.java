package com.github.posclean.infrastructure.adapter.persistence;

import lombok.Value;
import lombok.With;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.MappedCollection;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;
import java.util.List;

/**
 * A row of the table {@code sale}, with its rows of {@code sale_line}: one aggregate,
 * saved and loaded as a whole.
 */
@Table("sale")
@Value
public class SaleDbEntity {

    @Id
    String id;

    String cashierId;

    // the name of the status in the model
    String status;

    // null as long as the sale is in item entry
    BigDecimal tax;

    // the user name of the Manager whose override is not spent; null when there is none
    String overrideGrantedBy;

    /*
        Null for a sale which was never saved: that is how save() tells an insert from an
        update, the id being assigned in both cases. An update names the version it was
        loaded with and fails if the row has another one by then. Spring Data sets the
        new version through the wither.
     */
    @Version
    @With
    Integer version;

    // the position of a line in the list is its line_no
    @MappedCollection(idColumn = "sale_id", keyColumn = "line_no")
    List<SaleLineDbEntity> lines;

}
