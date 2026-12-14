package com.github.posclean.infrastructure.adapter.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.support.RequestContextUtils;
import org.springframework.web.servlet.view.FragmentsRendering;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;

import java.util.Map;

/**
 * Renders Thymeleaf templates and fragments into the HTTP response of the current
 * request, on behalf of a presenter. This is the terminal step of the one-way flow
 * Controller → Use Case → Presenter → view: nothing is returned to the controller for
 * the {@code DispatcherServlet} to render.
 *
 * <p>Rendering goes through Spring Web MVC's own view machinery — the Thymeleaf view
 * resolver and {@link FragmentsRendering} — so a template sees exactly what it would see
 * had a controller returned its name: the request context, the conversion service,
 * the resolved locale, and the request data value processor which adds the CSRF token to
 * forms.
 *
 * <p>Two guarantees hold for every call:
 * <ul>
 *     <li><b>Presentation is terminal.</b> The first rendering of a request is the only
 *     one; a second attempt is logged as a defect and ignored.</li>
 *     <li><b>Nothing travels back.</b> A failure to render is handled here and never
 *     thrown to the presenter, hence never to the use case.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ViewRenderer {

    static final String ERROR_VIEW = "common/error";

    private static final String PRESENTED_ATTRIBUTE = ViewRenderer.class.getName() + ".presented";

    /*
        Both are Spring's request-bound proxies: each call lands on the request and the
        response of the current thread, as seen by the DispatcherServlet (so behind the
        security filter chain).
     */
    private final HttpServletRequest request;
    private final HttpServletResponse response;

    private final ThymeleafViewResolver viewResolver;

    public void render(String viewName) {
        render(FragmentsRendering.fragment(viewName).build());
    }

    public void render(String viewName, Map<String, Object> model) {
        render(FragmentsRendering.fragment(viewName, model).build());
    }

    /**
     * Renders one or several fragments, with the status and the response headers the
     * rendering carries. Several fragments in one response are what htmx needs for
     * out-of-band swaps.
     */
    public void render(FragmentsRendering rendering) {
        if (alreadyPresented()) {
            return;
        }
        try {
            write(rendering);
        } catch (Exception e) {
            log.error("Cannot render {}", rendering.fragments(), e);
            writeErrorAfterFailedRendering();
        }
    }

    /**
     * Renders the generic error view. The exception is logged, not shown.
     */
    public void renderError(Exception error) {
        log.error("Unexpected error presented to the user", error);
        if (alreadyPresented()) {
            return;
        }
        try {
            write(errorRendering());
        } catch (Exception e) {
            log.error("Cannot render the error view", e);
            sendBareError();
        }
    }

    private boolean alreadyPresented() {
        if (request.getAttribute(PRESENTED_ATTRIBUTE) != null) {
            log.error("A response was already presented for {} {}: presentation is terminal,"
                    + " this second presentation is ignored", request.getMethod(), request.getRequestURI());
            return true;
        }
        request.setAttribute(PRESENTED_ATTRIBUTE, Boolean.TRUE);
        return false;
    }

    private void write(FragmentsRendering rendering) throws Exception {
        rendering.resolveNestedViews(viewResolver, RequestContextUtils.getLocale(request));
        rendering.render(Map.of(), request, response);
    }

    private void writeErrorAfterFailedRendering() {
        if (response.isCommitted()) {
            // part of the failed view has reached the client, nothing can replace it
            return;
        }
        try {
            response.reset();
            write(errorRendering());
        } catch (Exception e) {
            log.error("Cannot render the error view", e);
            sendBareError();
        }
    }

    private void sendBareError() {
        if (response.isCommitted()) {
            return;
        }
        try {
            response.reset();
            response.sendError(HttpStatus.INTERNAL_SERVER_ERROR.value());
        } catch (Exception e) {
            log.error("Cannot send an error status", e);
        }
    }

    private FragmentsRendering errorRendering() {
        return FragmentsRendering.fragment(ERROR_VIEW)
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .build();
    }

}
