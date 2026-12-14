package com.github.posclean.infrastructure.adapter.web.checkout;

import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleOption;
import com.github.posclean.core.usecase.checkout.ProcessSalePresenterOutputPort;
import com.github.posclean.infrastructure.adapter.web.AbstractWebPresenter;
import com.github.posclean.infrastructure.adapter.web.ViewRenderer;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.view.FragmentsRendering;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Renders the outcomes of <em>Process Sale</em>. The set of options an outcome carries
 * reaches the template as the names of its constants; a template shows the control of an
 * option only when its name is in that set.
 */
@Component
public class ProcessSalePresenter extends AbstractWebPresenter implements ProcessSalePresenterOutputPort {

    public ProcessSalePresenter(ViewRenderer renderer) {
        super(renderer);
    }

    @Override
    public void presentCheckout(List<Sale> salesOfCashier, Set<SaleOption> options) {
        render("checkout/checkout", Map.of(
                "sales", salesOfCashier,
                "options", names(options)));
    }

    @Override
    public void presentSuccessfulStartOfNewSale(Sale sale, Set<SaleOption> options) {
        render("checkout/sale :: sale", Map.of(
                "sale", sale,
                "options", names(options)));
    }

    @Override
    public void presentErrorIfUserIsNotCashier() {
        render(FragmentsRendering.fragment("checkout/not-cashier")
                .status(HttpStatus.FORBIDDEN)
                .build());
    }

    private Set<String> names(Set<SaleOption> options) {
        return options.stream()
                .map(SaleOption::name)
                .collect(Collectors.toUnmodifiableSet());
    }

}
