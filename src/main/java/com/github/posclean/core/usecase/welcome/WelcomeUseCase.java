package com.github.posclean.core.usecase.welcome;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(makeFinal = true, level = AccessLevel.PRIVATE)
public class WelcomeUseCase implements WelcomeInputPort {

    WelcomePresenterOutputPort presenter;

    @Override
    public void userVisitsWelcomePage() {
        try {
            presenter.presentWelcomePage();
        } catch (Exception e) {
            presenter.presentError(e);
        }
    }

}
