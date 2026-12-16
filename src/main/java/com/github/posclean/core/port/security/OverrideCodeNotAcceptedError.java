package com.github.posclean.core.port.security;

/**
 * What was given as an override code is the code of no Manager. The message never repeats
 * the code.
 */
public class OverrideCodeNotAcceptedError extends SecurityError {

    public OverrideCodeNotAcceptedError() {
        super("The override code is the code of no Manager", true);
    }

}
