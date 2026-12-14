package com.github.posclean.core.port.security;

public class InsufficientPrivilegesError extends SecurityError {

    public InsufficientPrivilegesError(String requiredRole) {
        super("The user does not have the role %s".formatted(requiredRole), true);
    }

}
