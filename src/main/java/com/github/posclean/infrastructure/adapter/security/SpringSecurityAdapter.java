package com.github.posclean.infrastructure.adapter.security;

import com.github.posclean.core.model.user.UserId;
import com.github.posclean.core.port.security.AuthenticationRequiredError;
import com.github.posclean.core.port.security.SecurityOperationsOutputPort;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Answers from the Spring Security context of the current request. The one question it
 * answers from elsewhere is whose override code was given: a Manager who authorizes an
 * override is not the user of the session, and the context is left as it is.
 */
@Component
@RequiredArgsConstructor
public class SpringSecurityAdapter implements SecurityOperationsOutputPort {

    private static final String ROLE_PREFIX = "ROLE_";

    private final ManagerOverrideCodes managerOverrideCodes;

    @Override
    public UserId userUniqueId() {
        return new UserId(authentication().getName());
    }

    @Override
    public boolean hasRole(String role) {
        String authority = ROLE_PREFIX + role;
        return authentication().getAuthorities().stream()
                .anyMatch(granted -> authority.equals(granted.getAuthority()));
    }

    @Override
    public Optional<UserId> findManagerByOverrideCode(String overrideCode) {
        return managerOverrideCodes.usernameOfManagerWith(overrideCode)
                .map(UserId::new);
    }

    private Authentication authentication() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AuthenticationRequiredError();
        }
        return authentication;
    }

}
