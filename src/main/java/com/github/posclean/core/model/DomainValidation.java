package com.github.posclean.core.model;

import java.math.BigDecimal;

/**
 * Checks used by validating constructors. Each returns the value it was given, so that a
 * constructor can assign and validate in one statement, and raises
 * {@link InvalidDomainObjectError} otherwise.
 */
public final class DomainValidation {

    private DomainValidation() {
    }

    public static <T> T notNull(T value, String name) {
        if (value == null) {
            throw new InvalidDomainObjectError("%s must not be null".formatted(name));
        }
        return value;
    }

    public static String notBlank(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new InvalidDomainObjectError("%s must not be blank".formatted(name));
        }
        return value;
    }

    public static int strictlyPositive(int value, String name) {
        if (value <= 0) {
            throw new InvalidDomainObjectError("%s must be 1 or more".formatted(name));
        }
        return value;
    }

    public static BigDecimal notNegative(BigDecimal value, String name) {
        if (notNull(value, name).signum() < 0) {
            throw new InvalidDomainObjectError("%s must not be negative".formatted(name));
        }
        return value;
    }

}
