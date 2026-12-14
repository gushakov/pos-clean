package com.github.posclean.core.port;

/**
 * Base of every presenter output port: the single generic fallback an interaction uses
 * from its outermost {@code catch}, when no dedicated {@code present*} method covers the
 * outcome.
 */
public interface ErrorHandlingPresenterOutputPort {

    void presentError(Exception e);

}
