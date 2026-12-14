package com.github.posclean.core.port.security;

import lombok.Getter;

/**
 * A refusal decided on who the user is. {@link #isUserAuthenticated()} tells a missing
 * authentication from an authenticated user who may not do what was asked.
 */
@Getter
public abstract class SecurityError extends RuntimeException {

    private final boolean userAuthenticated;

    protected SecurityError(String message, boolean userAuthenticated) {
        super(message);
        this.userAuthenticated = userAuthenticated;
    }

}
