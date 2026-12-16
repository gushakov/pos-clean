package com.github.posclean.core.usecase;

/**
 * Thrown by a subcase on a branch it has presented itself. It is no error: it says that
 * the actor has already been shown an outcome, so the interaction which called the
 * subcase has nothing left to present. The interaction catches it ahead of its catch-all
 * and does nothing.
 */
public class SubcaseAlreadyPresented extends RuntimeException {

    public SubcaseAlreadyPresented() {
        super("A subcase has already presented the outcome");
    }

}
