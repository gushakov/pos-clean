package com.github.posclean.core.model;

/**
 * Raised by the validating constructor of a model type: the one thing construction
 * throws. An interaction which builds a model from what an actor entered catches this
 * type, and only this type, to present the entry as invalid.
 */
public class InvalidDomainObjectError extends RuntimeException {

    public InvalidDomainObjectError(String message) {
        super(message);
    }

}
