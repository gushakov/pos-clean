package com.github.posclean.infrastructure.adapter.web.checkout;

import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.usecase.checkout.ProcessSaleOption;
import com.github.posclean.core.usecase.checkout.ProcessSalePresenterOutputPort;
import com.github.posclean.infrastructure.adapter.web.AbstractWebPresenter;
import com.github.posclean.infrastructure.adapter.web.ViewRenderer;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.MvcUriComponentsBuilder;
import org.springframework.web.servlet.view.FragmentsRendering;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Renders the outcomes of <em>Process Sale</em>. The set of options an outcome carries
 * reaches the template as the names of its constants; a template shows the control of an
 * option only when its name is in that set.
 *
 * <p>An outcome reached by navigation (a link, a reload, a typed address) is a page; the
 * outcome of a control of a page which is already there is a fragment for that page.
 */
@Component
public class ProcessSalePresenter extends AbstractWebPresenter implements ProcessSalePresenterOutputPort {

    public ProcessSalePresenter(ViewRenderer renderer) {
        super(renderer);
    }

    @Override
    public void presentCheckout(List<Sale> salesOfCashier, Set<ProcessSaleOption> options) {
        render("checkout/checkout", Map.of(
                "sales", salesOfCashier,
                "options", names(options)));
    }

    /*
        The checkout page stays and receives the sale as a fragment, but from now on the
        Cashier is looking at that sale: htmx is told to put the URL of the sale in the
        address bar, so that a reload recovers the sale instead of showing the landing
        page again.
     */
    @Override
    public void presentSuccessfulStartOfNewSale(Sale sale, Set<ProcessSaleOption> options) {
        render(FragmentsRendering.fragment("checkout/sale :: sale", saleModel(sale, options))
                .header("HX-Push-Url", urlOf(sale))
                .build());
    }

    @Override
    public void presentSuccessfulRecovery(Sale sale, Set<ProcessSaleOption> options) {
        render("checkout/sale-page", saleModel(sale, options));
    }

    @Override
    public void presentErrorIfUserIsNotCashier() {
        render(FragmentsRendering.fragment("checkout/not-cashier")
                .status(HttpStatus.FORBIDDEN)
                .build());
    }

    @Override
    public void presentErrorIfSaleIsNotFound(String saleId) {
        render(FragmentsRendering.fragment("checkout/sale-not-found",
                        Map.of("saleId", Objects.toString(saleId, "")))
                .status(HttpStatus.NOT_FOUND)
                .build());
    }

    @Override
    public void presentErrorIfSaleBelongsToAnotherCashier(SaleId saleId) {
        render(FragmentsRendering.fragment("checkout/sale-of-another-cashier",
                        Map.of("saleId", saleId.getValue()))
                .status(HttpStatus.FORBIDDEN)
                .build());
    }

    private Map<String, Object> saleModel(Sale sale, Set<ProcessSaleOption> options) {
        return Map.of(
                "sale", sale,
                "options", names(options));
    }

    private Set<String> names(Set<ProcessSaleOption> options) {
        return options.stream()
                .map(ProcessSaleOption::name)
                .collect(Collectors.toUnmodifiableSet());
    }

    // the URL of a sale is written once, in the mapping of the controller method
    private String urlOf(Sale sale) {
        return MvcUriComponentsBuilder
                .fromMethodName(ProcessSaleController.class, "cashierRequestsRecovery", sale.getId().getValue())
                .build()
                .getPath();
    }

}
