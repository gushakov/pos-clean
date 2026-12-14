package com.github.posclean.infrastructure.config;

import com.github.posclean.core.usecase.welcome.WelcomeInputPort;
import com.github.posclean.core.usecase.welcome.WelcomePresenterOutputPort;
import com.github.posclean.core.usecase.welcome.WelcomeUseCase;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;

/**
 * Composition root: every use case is assembled here, with an explicit {@code new}, as a
 * prototype typed to its input port.
 */
@Configuration
public class UseCaseConfig {

    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    public WelcomeInputPort welcomeUseCase(WelcomePresenterOutputPort presenter) {
        return new WelcomeUseCase(presenter);
    }

}
