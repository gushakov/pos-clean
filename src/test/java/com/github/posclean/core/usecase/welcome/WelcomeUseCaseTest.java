package com.github.posclean.core.usecase.welcome;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@ExtendWith(MockitoExtension.class)
class WelcomeUseCaseTest {

    @Mock
    WelcomePresenterOutputPort presenter;

    @InjectMocks
    WelcomeUseCase useCase;

    @Test
    void userVisitsWelcomePage_presentsWelcomePage() {
        useCase.userVisitsWelcomePage();

        verify(presenter).presentWelcomePage();
        verifyNoMoreInteractions(presenter);
    }

}
