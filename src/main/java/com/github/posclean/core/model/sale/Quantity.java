package com.github.posclean.core.model.sale;

import com.github.posclean.core.model.InvalidDomainObjectError;
import lombok.Value;

import static com.github.posclean.core.model.DomainValidation.notBlank;
import static com.github.posclean.core.model.DomainValidation.strictlyPositive;

/**
 * How many of the same item a line of a sale holds (Larman's UC1, extension 3b): a whole
 * number, 1 or more.
 */
@Value
public class Quantity {

    int value;

    public Quantity(int value) {
        this.value = strictlyPositive(value, "Quantity");
    }

    /**
     * The quantity an actor has typed.
     *
     * @throws InvalidDomainObjectError if the text is no whole number of 1 or more
     */
    public static Quantity parse(String text) {
        notBlank(text, "Quantity");
        int value;
        try {
            value = Integer.parseInt(text.strip());
        } catch (NumberFormatException e) {
            throw new InvalidDomainObjectError("Quantity must be a whole number");
        }
        return new Quantity(value);
    }

}
