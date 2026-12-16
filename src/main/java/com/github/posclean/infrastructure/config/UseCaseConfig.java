package com.github.posclean.infrastructure.config;

import com.github.posclean.core.port.catalog.CatalogOperationsOutputPort;
import com.github.posclean.core.port.ids.IdsOperationsOutputPort;
import com.github.posclean.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.posclean.core.port.security.SecurityOperationsOutputPort;
import com.github.posclean.core.port.tax.TaxOperationsOutputPort;
import com.github.posclean.core.port.transaction.TransactionOperationsOutputPort;
import com.github.posclean.core.usecase.checkout.ProcessSaleInputPort;
import com.github.posclean.core.usecase.checkout.ProcessSaleUseCase;
import com.github.posclean.core.usecase.continuesale.ContinueSalePresenterOutputPort;
import com.github.posclean.core.usecase.continuesale.ContinueSaleSubcase;
import com.github.posclean.core.usecase.welcome.WelcomeInputPort;
import com.github.posclean.core.usecase.welcome.WelcomePresenterOutputPort;
import com.github.posclean.core.usecase.welcome.WelcomeUseCase;
import com.github.posclean.infrastructure.adapter.web.checkout.ProcessSalePresenter;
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

    /*
        The presenter is asked for by its class and not by a port: the use case and the
        subcase it composes must present through the same instance, and passing one
        argument to both constructors lets the compiler check that the presenter
        implements the port of each.
     */
    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    public ProcessSaleInputPort processSaleUseCase(ProcessSalePresenter presenter,
                                                   SecurityOperationsOutputPort securityOps,
                                                   PersistenceGatewayOutputPort gatewayOps,
                                                   CatalogOperationsOutputPort catalogOps,
                                                   TaxOperationsOutputPort taxOps,
                                                   IdsOperationsOutputPort idsOps,
                                                   TransactionOperationsOutputPort txOps) {
        return new ProcessSaleUseCase(presenter,
                continueSaleSubcase(presenter, securityOps, gatewayOps),
                securityOps, gatewayOps, catalogOps, taxOps, idsOps, txOps);
    }

    // a subcase is no bean: it is built with the use case which composes it, and lives
    // as long
    private ContinueSaleSubcase continueSaleSubcase(ContinueSalePresenterOutputPort presenter,
                                                    SecurityOperationsOutputPort securityOps,
                                                    PersistenceGatewayOutputPort gatewayOps) {
        return new ContinueSaleSubcase(presenter, securityOps, gatewayOps);
    }

}
