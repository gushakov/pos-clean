package com.github.posclean.core.model.money;

import com.github.posclean.core.model.InvalidDomainObjectError;
import lombok.Value;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.regex.Pattern;

import static com.github.posclean.core.model.DomainValidation.notBlank;
import static com.github.posclean.core.model.DomainValidation.notNegative;

/**
 * An amount of money: a price, the total of a line, the total of a sale. It is never
 * negative and has no fraction smaller than a hundredth. It carries no currency: the
 * store sells in one.
 */
@Value
public class Money {

    private static final int DECIMALS = 2;

    // what an actor may type: digits, then possibly a point and more digits. How many
    // decimals an amount may have is said by the constructor, not here.
    private static final Pattern PLAIN_DECIMAL = Pattern.compile("[0-9]+(\\.[0-9]+)?");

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

    /**
     * The amount an actor has typed, as a plain decimal number: {@code 3}, {@code 3.5},
     * {@code 3.50}. No sign, no exponent, a point and no comma.
     *
     * @throws InvalidDomainObjectError if the text is no amount of money
     */
    public static Money parse(String text) {
        notBlank(text, "Amount");
        String typed = text.strip();
        if (!PLAIN_DECIMAL.matcher(typed).matches()) {
            throw new InvalidDomainObjectError("Amount must be a plain decimal number");
        }
        return new Money(new BigDecimal(typed));
    }

    public Money plus(Money other) {
        Objects.requireNonNull(other);
        return new Money(amount.add(other.amount));
    }

    public Money times(int factor) {
        return new Money(amount.multiply(BigDecimal.valueOf(factor)));
    }

}
