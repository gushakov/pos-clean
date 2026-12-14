package com.github.posclean.infrastructure.adapter.web.welcome;

import com.github.posclean.core.usecase.welcome.WelcomeInputPort;
import com.github.posclean.infrastructure.adapter.web.WebController;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;

@WebController
@RequiredArgsConstructor
public class WelcomeController {

    // a use case is a prototype: each request obtains its own instance
    private final ObjectProvider<WelcomeInputPort> useCase;

    @GetMapping("/")
    public void userVisitsWelcomePage() {
        useCase.getObject().userVisitsWelcomePage();
    }

}
