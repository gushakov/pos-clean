package com.github.posclean.core.model;

/**
 * Raised by a model when it is asked for a transition which the state it is in does not
 * allow. It stands beside {@link InvalidDomainObjectError}: that one is construction
 * refused, this one is a transition refused. A validating constructor cannot make this
 * check, since the object asked for may well be valid: only the transition knows the
 * state it starts from.
 *
 * <p>It is no outcome an actor is shown by name. A use case asks the model first, with
 * the predicate the transition applies, and presents a step which is not available as an
 * outcome of its own. This error then means that a use case did not ask: a defect, which
 * is not caught and is presented as an unforeseen fault.
 */
public class InvalidStateTransitionError extends RuntimeException {

    public InvalidStateTransitionError(String message) {
        super(message);
    }

}
