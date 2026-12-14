package com.github.posclean.core.usecase.welcome;

import com.github.posclean.core.port.ErrorHandlingPresenterOutputPort;

public interface WelcomePresenterOutputPort extends ErrorHandlingPresenterOutputPort {

    void presentWelcomePage();

}
