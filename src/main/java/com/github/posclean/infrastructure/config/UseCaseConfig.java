package com.github.posclean.infrastructure.config;

import com.github.posclean.core.port.catalog.CatalogOperationsOutputPort;
import com.github.posclean.core.port.ids.IdsOperationsOutputPort;
import com.github.posclean.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.posclean.core.port.security.SecurityOperationsOutputPort;
import com.github.posclean.core.port.transaction.TransactionOperationsOutputPort;
import com.github.posclean.core.usecase.checkout.ProcessSaleInputPort;
import com.github.posclean.core.usecase.checkout.ProcessSalePresenterOutputPort;
import com.github.posclean.core.usecase.checkout.ProcessSaleUseCase;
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

    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    public ProcessSaleInputPort processSaleUseCase(ProcessSalePresenterOutputPort presenter,
                                                   SecurityOperationsOutputPort securityOps,
                                                   PersistenceGatewayOutputPort gatewayOps,
                                                   CatalogOperationsOutputPort catalogOps,
                                                   IdsOperationsOutputPort idsOps,
                                                   TransactionOperationsOutputPort txOps) {
        return new ProcessSaleUseCase(presenter, securityOps, gatewayOps, catalogOps, idsOps, txOps);
    }

}
