package com.github.posclean.infrastructure.adapter.security;

import com.github.posclean.core.model.user.UserId;
import com.github.posclean.core.port.security.AuthenticationRequiredError;
import com.github.posclean.core.port.security.SecurityOperationsOutputPort;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Answers from the Spring Security context of the current request.
 */
@Component
public class SpringSecurityAdapter implements SecurityOperationsOutputPort {

    private static final String ROLE_PREFIX = "ROLE_";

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
