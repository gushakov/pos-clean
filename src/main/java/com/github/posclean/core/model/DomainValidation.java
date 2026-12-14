package com.github.posclean.core.model;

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

}
