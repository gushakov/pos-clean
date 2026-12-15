package com.github.posclean.core.port.catalog;

import com.github.posclean.core.model.item.ItemId;

import java.util.Optional;

/**
 * The product catalog of the store, which the point of sale reads and never writes.
 */
public interface CatalogOperationsOutputPort {

    /**
     * What the catalog knows of the item with the given id, if it knows the id.
     */
    Optional<CatalogItem> findItem(ItemId itemId);

}
