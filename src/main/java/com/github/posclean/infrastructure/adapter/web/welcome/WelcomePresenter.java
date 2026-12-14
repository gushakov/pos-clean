package com.github.posclean.infrastructure.adapter.web.welcome;

import com.github.posclean.core.usecase.welcome.WelcomePresenterOutputPort;
import com.github.posclean.infrastructure.adapter.web.AbstractWebPresenter;
import com.github.posclean.infrastructure.adapter.web.ViewRenderer;
import org.springframework.stereotype.Component;

@Component
public class WelcomePresenter extends AbstractWebPresenter implements WelcomePresenterOutputPort {

    public WelcomePresenter(ViewRenderer renderer) {
        super(renderer);
    }

    @Override
    public void presentWelcomePage() {
        render("welcome/home");
    }

}
