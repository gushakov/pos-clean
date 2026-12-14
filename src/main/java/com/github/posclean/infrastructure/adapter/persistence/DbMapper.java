package com.github.posclean.infrastructure.adapter.persistence;

import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.model.user.UserId;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;

/**
 * Maps the model to the database entities and back. The schema and the model may then
 * change at different speeds: this mapper absorbs the difference.
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface DbMapper {

    SaleDbEntity convert(Sale sale);

    Sale convert(SaleDbEntity dbEntity);

    default String convert(SaleId saleId) {
        return saleId.getValue();
    }

    default SaleId convertToSaleId(String value) {
        return new SaleId(value);
    }

    default String convert(UserId userId) {
        return userId.getValue();
    }

    default UserId convertToUserId(String value) {
        return new UserId(value);
    }

}
