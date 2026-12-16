package com.github.posclean.infrastructure.adapter.security;

import java.util.Map;
import java.util.Optional;

/**
 * The override codes of the Managers: a stub of whatever would hold them in a store (the
 * registry behind a card reader, a directory). It is declared next to the users of the
 * demo, which are kept in memory the same way.
 */
public class ManagerOverrideCodes {

    private final Map<String, String> usernamesByCode;

    /**
     * @param usernamesByCode for each override code, the user name of the Manager it
     *                        belongs to
     */
    public ManagerOverrideCodes(Map<String, String> usernamesByCode) {
        this.usernamesByCode = Map.copyOf(usernamesByCode);
    }

    /**
     * @param code what was given as a code, possibly {@code null}; compared as it is
     *             given
     */
    public Optional<String> usernameOfManagerWith(String code) {
        if (code == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(usernamesByCode.get(code));
    }

}
