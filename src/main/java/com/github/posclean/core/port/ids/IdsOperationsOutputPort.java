package com.github.posclean.core.port.ids;

import com.github.posclean.core.model.sale.SaleId;

/**
 * Mints the identifiers of new model objects.
 */
public interface IdsOperationsOutputPort {

    SaleId newSaleId();

}
