package com.github.posclean.infrastructure.config;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.csrf.CsrfException;

import java.io.IOException;

/**
 * Answers a control of a page which no longer belongs to the session of its browser.
 *
 * <p>Every control carries the CSRF token of the session its page was rendered for. When
 * that session has ended, or another user has signed in since, the token is no longer
 * the session's and the filter chain refuses the request before it reaches a controller.
 * Left alone, htmx would put the error page of that refusal into the element the control
 * targets.
 *
 * <p>The handler does not present anything, and it calls no use case: the request never
 * became an interaction, and nothing here may load a sale to say what is wrong. It tells
 * htmx to load the page again. That plain {@code GET} is an interaction, and its use
 * case presents what the user is now entitled to see: the sale with a fresh token, the
 * refusal of a sale which is another Cashier's, or, through the login form, the sale
 * once the Cashier has signed in again. It is Larman's extension *b in the small: the
 * page is lost, and the state is recovered from what is stored.
 *
 * <p>Any other denial, and any request which htmx did not make, is left to the default
 * handler.
 */
public class StalePageAccessDeniedHandler implements AccessDeniedHandler {

    private static final String HX_REQUEST = "HX-Request";
    private static final String HX_REFRESH = "HX-Refresh";

    private final AccessDeniedHandler delegate = new AccessDeniedHandlerImpl();

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException, ServletException {

        // a token which is missing (the session which held it is gone) or invalid (the
        // session has another one by now), on a request made by htmx
        if (accessDeniedException instanceof CsrfException && request.getHeader(HX_REQUEST) != null) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            // htmx reloads the page it is on and swaps nothing
            response.setHeader(HX_REFRESH, "true");
            return;
        }

        delegate.handle(request, response, accessDeniedException);
    }

}
