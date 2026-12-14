package com.github.posclean.core.port.security;

public class AuthenticationRequiredError extends SecurityError {

    public AuthenticationRequiredError() {
        super("No user is authenticated", false);
    }

}
