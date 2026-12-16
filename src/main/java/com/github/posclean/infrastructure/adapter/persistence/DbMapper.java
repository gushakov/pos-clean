package com.github.posclean.infrastructure.adapter.persistence;

import com.github.posclean.core.model.InvalidDomainObjectError;
import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.money.Money;
import com.github.posclean.core.model.sale.*;
import com.github.posclean.core.model.user.UserId;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;

import java.math.BigDecimal;

/**
 * Maps the model to the database entities and back. The schema and the model may then
 * change at different speeds: this mapper absorbs the difference.
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface DbMapper {

    SaleDbEntity convert(Sale sale);

    Sale convert(SaleDbEntity dbEntity);

    SaleLineDbEntity convert(SaleLine saleLine);

    SaleLine convert(SaleLineDbEntity dbEntity);

    default String convert(SaleId saleId) {
        return saleId.getValue();
    }

    default SaleId convertToSaleId(String value) {
        return new SaleId(value);
    }

    /*
        What is not there stays absent, in both directions: the Manager of an override
        which was not given, the item of a line entered without an identifier, the tax of
        a sale in item entry. MapStruct calls these methods without a null check. Where a
        value is required, the model's constructor says so.
     */

    default String convert(UserId userId) {
        return userId == null ? null : userId.getValue();
    }

    default UserId convertToUserId(String value) {
        return value == null ? null : new UserId(value);
    }

    default String convert(ItemId itemId) {
        return itemId == null ? null : itemId.getValue();
    }

    default ItemId convertToItemId(String value) {
        return value == null ? null : new ItemId(value);
    }

    default BigDecimal convert(Money money) {
        return money == null ? null : money.getAmount();
    }

    default Money convertToMoney(BigDecimal amount) {
        return amount == null ? null : new Money(amount);
    }

    default String convert(SaleStatus status) {
        return status.name();
    }

    // a stored status the model does not have makes no valid sale, like any other row
    // which no longer fits the model
    default SaleStatus convertToSaleStatus(String name) {
        try {
            return SaleStatus.valueOf(name);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new InvalidDomainObjectError("Unknown status of a sale: %s".formatted(name));
        }
    }

    default int convert(Quantity quantity) {
        return quantity.getValue();
    }

    default Quantity convertToQuantity(int value) {
        return new Quantity(value);
    }

}
