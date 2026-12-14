package com.github.posclean.infrastructure.adapter.web;

import com.github.posclean.core.port.ErrorHandlingPresenterOutputPort;
import lombok.RequiredArgsConstructor;
import org.springframework.web.servlet.view.FragmentsRendering;

import java.util.Map;

/**
 * Base of every presenter: gives a subclass the means to render, and implements the
 * catch-all {@link #presentError(Exception)} once for all of them.
 *
 * <p>A presenter holds no state — the response it writes to is found by the
 * {@link ViewRenderer} — so presenters are singletons.
 */
@RequiredArgsConstructor
public abstract class AbstractWebPresenter implements ErrorHandlingPresenterOutputPort {

    private final ViewRenderer renderer;

    @Override
    public void presentError(Exception e) {
        renderer.renderError(e);
    }

    protected void render(String viewName) {
        renderer.render(viewName);
    }

    protected void render(String viewName, Map<String, Object> model) {
        renderer.render(viewName, model);
    }

    protected void render(FragmentsRendering rendering) {
        renderer.render(rendering);
    }

}
