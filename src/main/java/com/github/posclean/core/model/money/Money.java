package com.github.posclean.core.model.money;

import com.github.posclean.core.model.InvalidDomainObjectError;
import lombok.Value;

import java.math.BigDecimal;
import java.util.Objects;

import static com.github.posclean.core.model.DomainValidation.notNegative;

/**
 * An amount of money: a price, the total of a line, the total of a sale. It is never
 * negative and has no fraction smaller than a hundredth. It carries no currency: the
 * store sells in one.
 */
@Value
public class Money {

    private static final int DECIMALS = 2;

    public static final Money ZERO = new Money(BigDecimal.ZERO);

    BigDecimal amount;

    /**
     * @param amount is kept with two decimals, so that two equal amounts are equal
     *               whatever the scale they were written with
     */
    public Money(BigDecimal amount) {
        notNegative(amount, "Amount");
        if (amount.stripTrailingZeros().scale() > DECIMALS) {
            throw new InvalidDomainObjectError(
                    "Amount must not have more than %d decimals".formatted(DECIMALS));
        }
        this.amount = amount.setScale(DECIMALS);
    }

    public Money plus(Money other) {
        Objects.requireNonNull(other);
        return new Money(amount.add(other.amount));
    }

    public Money times(int factor) {
        return new Money(amount.multiply(BigDecimal.valueOf(factor)));
    }

}
