package com.github.posclean.infrastructure.adapter.web.checkout;

import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.sale.Quantity;
import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.usecase.checkout.ProcessSaleOption;
import com.github.posclean.core.usecase.checkout.ProcessSalePresenterOutputPort;
import com.github.posclean.core.usecase.continuesale.ContinueSalePresenterOutputPort;
import com.github.posclean.infrastructure.adapter.web.AbstractWebPresenter;
import com.github.posclean.infrastructure.adapter.web.ViewRenderer;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.MvcUriComponentsBuilder;
import org.springframework.web.servlet.view.FragmentsRendering;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Renders the outcomes of <em>Process Sale</em>. The set of options an outcome carries
 * reaches the template as the names of its constants; a template shows the control of an
 * option only when its name is in that set.
 *
 * <p>An outcome reached by navigation (a link, a reload, a typed address) is a page; the
 * outcome of a control of a page which is already there is a fragment for that page. A
 * refusal is a page wherever it is reached from: see {@link #renderRefusalPage}.
 *
 * <p>The presenter implements two ports, one per artifact which presents through it: the
 * use case, and the subcase its interactions on a sale open with. The three refusals are
 * the outcomes of the subcase; "not a cashier" is declared by both ports, since the
 * interactions which act on no sale present it themselves.
 */
@Component
public class ProcessSalePresenter extends AbstractWebPresenter
        implements ProcessSalePresenterOutputPort, ContinueSalePresenterOutputPort {

    private static final String SALE_FRAGMENT = "checkout/sale :: sale";

    // what the forms of a sale show before the Cashier has typed anything
    private static final String NOTHING_TYPED = "";
    private static final String QUANTITY_OF_ONE = "1";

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
        render(FragmentsRendering.fragment(SALE_FRAGMENT, saleModel(sale, options))
                .header("HX-Push-Url", urlOf(sale))
                .build());
    }

    @Override
    public void presentSuccessfulRecovery(Sale sale, Set<ProcessSaleOption> options) {
        render("checkout/sale-page", saleModel(sale, options));
    }

    @Override
    public void presentSuccessfulEntryOfItem(Sale sale, Set<ProcessSaleOption> options) {
        render(SALE_FRAGMENT, saleModel(sale, options));
    }

    /*
        A rejected entry leaves the Cashier on the sale: the answer is the sale again,
        with what was entered still in the form and the reason above it. The status says
        which of the two it was, for whoever reads the exchange; htmx 4 swaps the answer
        whatever its status.
     */
    @Override
    public void presentErrorIfItemIsNotFound(Sale sale, ItemId itemId, Quantity quantity,
                                             Set<ProcessSaleOption> options) {
        Map<String, Object> model = saleModel(sale, options,
                itemId.getValue(), String.valueOf(quantity.getValue()));
        model.put("itemNotFound", true);
        render(FragmentsRendering.fragment(SALE_FRAGMENT, model)
                .status(HttpStatus.UNPROCESSABLE_CONTENT)
                .build());
    }

    @Override
    public void presentErrorIfItemEntryIsMalformed(Sale sale, String itemId, String quantity,
                                                   Set<ProcessSaleOption> options) {
        Map<String, Object> model = saleModel(sale, options,
                Objects.toString(itemId, ""), Objects.toString(quantity, ""));
        model.put("itemEntryMalformed", true);
        render(FragmentsRendering.fragment(SALE_FRAGMENT, model)
                .status(HttpStatus.BAD_REQUEST)
                .build());
    }

    @Override
    public void presentSuccessfulEndOfItemEntry(Sale sale, Set<ProcessSaleOption> options) {
        render(SALE_FRAGMENT, saleModel(sale, options));
    }

    /*
        The page the step was taken from shows the sale as it no longer is. The answer is
        the sale as it is, with the controls of the options it has now, swapped in where
        the answer of the step would have gone: the page heals itself. The status says
        that the request conflicts with the state of the sale.
     */
    @Override
    public void presentErrorIfOptionIsNotOffered(Sale sale, ProcessSaleOption option,
                                                 Set<ProcessSaleOption> options) {
        Map<String, Object> model = saleModel(sale, options);
        model.put("refusedOption", option.name());
        render(FragmentsRendering.fragment(SALE_FRAGMENT, model)
                .status(HttpStatus.CONFLICT)
                .build());
    }

    /*
        The sale again, now with the form of the operation the override authorizes. The
        dialog the code was typed in is gone with the card it belonged to.
     */
    @Override
    public void presentSuccessfulAuthorizationOfOverride(Sale sale, Set<ProcessSaleOption> options) {
        render(SALE_FRAGMENT, saleModel(sale, options));
    }

    /*
        The sale as it is, with the control to give a code again and the reason above it.
        What was typed is not shown again, and was never handed over. The status says
        that the code was understood and refused; it is no refusal page, since the
        Cashier stays on the sale.
     */
    @Override
    public void presentErrorIfOverrideCodeIsNotAccepted(Sale sale, Set<ProcessSaleOption> options) {
        Map<String, Object> model = saleModel(sale, options);
        model.put("overrideCodeNotAccepted", true);
        render(FragmentsRendering.fragment(SALE_FRAGMENT, model)
                .status(HttpStatus.FORBIDDEN)
                .build());
    }

    @Override
    public void presentSuccessfulEntryOfItemAtManualPrice(Sale sale, Set<ProcessSaleOption> options) {
        render(SALE_FRAGMENT, saleModel(sale, options));
    }

    // as for a malformed entry of an item: the sale again, with what was typed
    @Override
    public void presentErrorIfManualPriceEntryIsMalformed(Sale sale, String description, String price,
                                                          String quantity, Set<ProcessSaleOption> options) {
        Map<String, Object> model = saleModel(sale, options);
        model.put("descriptionInManualPriceForm", Objects.toString(description, ""));
        model.put("priceInManualPriceForm", Objects.toString(price, ""));
        model.put("quantityInManualPriceForm", Objects.toString(quantity, ""));
        model.put("manualPriceEntryMalformed", true);
        render(FragmentsRendering.fragment(SALE_FRAGMENT, model)
                .status(HttpStatus.BAD_REQUEST)
                .build());
    }

    @Override
    public void presentErrorIfUserIsNotCashier() {
        renderRefusalPage("checkout/not-cashier", Map.of(), HttpStatus.FORBIDDEN);
    }

    @Override
    public void presentErrorIfSaleIsNotFound(String saleId) {
        renderRefusalPage("checkout/sale-not-found",
                Map.of("saleId", Objects.toString(saleId, "")), HttpStatus.NOT_FOUND);
    }

    @Override
    public void presentErrorIfSaleBelongsToAnotherCashier(SaleId saleId) {
        renderRefusalPage("checkout/sale-of-another-cashier",
                Map.of("saleId", saleId.getValue()), HttpStatus.FORBIDDEN);
    }

    /*
        A refusal is a page, and it is reached two ways: by navigation, where the browser
        shows the page it receives, and from a control, where htmx would put that page
        inside the element the control targets. The three headers tell htmx to take the
        <main> of the answer and to replace the <main> of the page with it, which is what
        the browser does with the whole page in the first case. A browser which navigates
        ignores them, so the outcome is rendered the same way without asking how it was
        reached. The address bar is left alone: a reload asks for the same URL and meets
        the same refusal.
     */
    private void renderRefusalPage(String viewName, Map<String, Object> model, HttpStatus status) {
        render(FragmentsRendering.fragment(viewName, model)
                .status(status)
                .header("HX-Retarget", "main")
                .header("HX-Reselect", "main")
                .header("HX-Reswap", "outerHTML")
                .build());
    }

    private Map<String, Object> saleModel(Sale sale, Set<ProcessSaleOption> options) {
        return saleModel(sale, options, NOTHING_TYPED, QUANTITY_OF_ONE);
    }

    private Map<String, Object> saleModel(Sale sale, Set<ProcessSaleOption> options,
                                          String itemIdInForm, String quantityInForm) {
        Map<String, Object> model = new HashMap<>();
        model.put("sale", sale);
        model.put("options", names(options));
        model.put("itemIdInForm", itemIdInForm);
        model.put("quantityInForm", quantityInForm);
        // the form of an item at a manual price, before the Cashier has typed anything
        model.put("descriptionInManualPriceForm", NOTHING_TYPED);
        model.put("priceInManualPriceForm", NOTHING_TYPED);
        model.put("quantityInManualPriceForm", QUANTITY_OF_ONE);
        return model;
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
