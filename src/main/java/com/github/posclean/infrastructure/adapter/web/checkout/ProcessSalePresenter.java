package com.github.posclean.infrastructure.adapter.web.checkout;

import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.money.Money;
import com.github.posclean.core.model.sale.*;
import com.github.posclean.core.model.user.UserId;
import com.github.posclean.core.usecase.checkout.ProcessSaleOption;
import com.github.posclean.core.usecase.checkout.ProcessSalePresenterOutputPort;
import com.github.posclean.core.usecase.continuesale.ContinueSalePresenterOutputPort;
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

import static com.github.posclean.core.usecase.checkout.ProcessSaleOption.*;

/**
 * Renders the outcomes of <em>Process Sale</em>. A template is handed a view and nothing
 * else: this presenter builds it from the sale, from the set of options the outcome
 * carries and from the outcome itself. A template shows the control of an option because
 * the view says so, and the view says so because the option is in that set.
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

    // the one name under which a template finds what it shows
    private static final String VIEW = "view";

    // what the forms of a sale show before the Cashier has typed anything
    private static final String NOTHING_TYPED = "";
    private static final String QUANTITY_OF_ONE = "1";

    public ProcessSalePresenter(ViewRenderer renderer) {
        super(renderer);
    }

    @Override
    public void presentCheckout(List<Sale> salesOfCashier, Set<ProcessSaleOption> options) {
        render("checkout/checkout", Map.of(VIEW, checkoutView(salesOfCashier, options)));
    }

    /*
        The checkout page stays and receives the sale as a fragment, but from now on the
        Cashier is looking at that sale: htmx is told to put the URL of the sale in the
        address bar, so that a reload recovers the sale instead of showing the landing
        page again.
     */
    @Override
    public void presentSuccessfulStartOfNewSale(Sale sale, Set<ProcessSaleOption> options) {
        render(FragmentsRendering.fragment(SALE_FRAGMENT, modelOf(saleView(sale, options).build()))
                .header("HX-Push-Url", urlOf(sale))
                .build());
    }

    @Override
    public void presentSuccessfulRecovery(Sale sale, Set<ProcessSaleOption> options) {
        render("checkout/sale-page", modelOf(saleView(sale, options).build()));
    }

    @Override
    public void presentSuccessfulEntryOfItem(Sale sale, Set<ProcessSaleOption> options) {
        renderSale(saleView(sale, options).build());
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
        String typedItemId = itemId.getValue();
        String typedQuantity = String.valueOf(quantity.getValue());
        renderSale(saleView(sale, options)
                        .itemForm(itemForm(options, typedItemId, typedQuantity))
                        .itemNotFound(true)
                        .rejectedItemId(typedItemId)
                        .build(),
                HttpStatus.UNPROCESSABLE_CONTENT);
    }

    @Override
    public void presentErrorIfItemEntryIsMalformed(Sale sale, String itemId, String quantity,
                                                   Set<ProcessSaleOption> options) {
        String typedItemId = Objects.toString(itemId, NOTHING_TYPED);
        String typedQuantity = Objects.toString(quantity, NOTHING_TYPED);
        renderSale(saleView(sale, options)
                        .itemForm(itemForm(options, typedItemId, typedQuantity))
                        .itemEntryMalformed(true)
                        .build(),
                HttpStatus.BAD_REQUEST);
    }

    @Override
    public void presentSuccessfulEndOfItemEntry(Sale sale, Set<ProcessSaleOption> options) {
        renderSale(saleView(sale, options).build());
    }

    /*
        The page the step was taken from shows the sale as it no longer is. The answer is
        the sale as it is, with the controls of the options it has now, swapped in where
        the answer of the step would have gone: the page heals itself. The status says
        that the request conflicts with the state of the sale. Which step it was is not
        shown: the page says the same for every option.
     */
    @Override
    public void presentErrorIfOptionIsNotOffered(Sale sale, ProcessSaleOption option,
                                                 Set<ProcessSaleOption> options) {
        renderSale(saleView(sale, options).optionNotOffered(true).build(), HttpStatus.CONFLICT);
    }

    /*
        The sale again, now with the form of the operation the override authorizes. The
        dialog the code was typed in is gone with the card it belonged to.
     */
    @Override
    public void presentSuccessfulAuthorizationOfOverride(Sale sale, Set<ProcessSaleOption> options) {
        renderSale(saleView(sale, options).build());
    }

    /*
        The sale as it is, with the control to give a code again and the reason above it.
        What was typed is not shown again, and was never handed over. The status says
        that the code was understood and refused; it is no refusal page, since the
        Cashier stays on the sale.
     */
    @Override
    public void presentErrorIfOverrideCodeIsNotAccepted(Sale sale, Set<ProcessSaleOption> options) {
        renderSale(saleView(sale, options).overrideCodeNotAccepted(true).build(), HttpStatus.FORBIDDEN);
    }

    @Override
    public void presentSuccessfulEntryOfItemAtManualPrice(Sale sale, Set<ProcessSaleOption> options) {
        renderSale(saleView(sale, options).build());
    }

    // as for a malformed entry of an item: the sale again, with what was typed
    @Override
    public void presentErrorIfManualPriceEntryIsMalformed(Sale sale, String description, String price,
                                                          String quantity, Set<ProcessSaleOption> options) {
        String typedDescription = Objects.toString(description, NOTHING_TYPED);
        String typedPrice = Objects.toString(price, NOTHING_TYPED);
        String typedQuantity = Objects.toString(quantity, NOTHING_TYPED);
        renderSale(saleView(sale, options)
                        .manualPriceForm(manualPriceForm(sale, options, typedDescription, typedPrice, typedQuantity))
                        .manualPriceEntryMalformed(true)
                        .build(),
                HttpStatus.BAD_REQUEST);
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

    // the outcome of a control of the sale: the fragment, swapped in where the sale is
    private void renderSale(SaleView view) {
        render(SALE_FRAGMENT, modelOf(view));
    }

    // the sale again, for a step which was not taken: the status says why
    private void renderSale(SaleView view, HttpStatus status) {
        render(FragmentsRendering.fragment(SALE_FRAGMENT, modelOf(view))
                .status(status)
                .build());
    }

    // the view is all a template of a sale is handed: neither the sale nor the options
    private Map<String, Object> modelOf(SaleView view) {
        return Map.of(VIEW, view);
    }

    /*
        The views. A template is handed a view and nothing of the model: every "whether"
        of a page is answered here, where a test reads the answer without rendering
        anything.

        A view is built from two things. The options say which controls there are, and
        nothing else does: the sale is not asked what it accepts, that is the question
        the use case answered when it computed the options. The sale gives its facts,
        through its getters and its totals: the lines, the tax it has or has not, its
        status, the Manager of an override.
     */

    private CheckoutView checkoutView(List<Sale> salesOfCashier, Set<ProcessSaleOption> options) {
        return CheckoutView.builder()
                .startOfNewSaleOffered(options.contains(START_NEW_SALE))
                .withSales(!salesOfCashier.isEmpty())
                .saleIds(salesOfCashier.stream().map(sale -> sale.getId().getValue()).toList())
                .recoveryOffered(options.contains(REQUEST_RECOVERY))
                .build();
    }

    /**
     * The sale as it is stored, with the controls of the options and their fields as
     * they are before the Cashier has typed anything. Returned as a builder: an outcome
     * adds what it has to say and builds.
     */
    private SaleView.SaleViewBuilder saleView(Sale sale, Set<ProcessSaleOption> options) {
        boolean taxed = sale.getTax() != null;
        return SaleView.builder()
                .saleId(sale.getId().getValue())
                .withLines(!sale.getLines().isEmpty())
                .lines(sale.getLines().stream().map(this::lineView).toList())
                .subtotal(text(sale.total()))
                .taxed(taxed)
                .tax(taxed ? text(sale.getTax()) : null)
                .total(taxed ? text(sale.totalWithTax()) : null)
                .awaitingPayment(sale.getStatus() == SaleStatus.AWAITING_PAYMENT)
                .itemForm(itemForm(options, NOTHING_TYPED, QUANTITY_OF_ONE))
                .manualPriceForm(manualPriceForm(sale, options, NOTHING_TYPED, NOTHING_TYPED, QUANTITY_OF_ONE))
                .endItemEntryOffered(options.contains(END_ITEM_ENTRY))
                .overrideOffered(options.contains(AUTHORIZE_OVERRIDE));
    }

    private SaleLineView lineView(SaleLine line) {
        ItemId itemId = line.getItemId();
        UserId priceAuthorizedBy = line.getPriceAuthorizedBy();
        return SaleLineView.builder()
                .withItemId(itemId != null)
                .itemId(itemId == null ? null : itemId.getValue())
                .description(line.getDescription())
                .unitPrice(text(line.getUnitPrice()))
                .quantity(String.valueOf(line.getQuantity().getValue()))
                .total(text(line.total()))
                .priceAuthorized(priceAuthorizedBy != null)
                .priceAuthorizedBy(priceAuthorizedBy == null ? null : priceAuthorizedBy.getValue())
                .build();
    }

    // the item identifier has the focus unless the form of a manual price is there to
    // take it: that form is what the Cashier asked the Manager for
    private SaleView.ItemForm itemForm(Set<ProcessSaleOption> options, String itemId, String quantity) {
        if (!options.contains(ENTER_ITEM)) {
            return null;
        }
        return SaleView.ItemForm.builder()
                .itemId(itemId)
                .quantity(quantity)
                .focused(!options.contains(ENTER_ITEM_AT_MANUAL_PRICE))
                .build();
    }

    // the form is there because the option is; the Manager it names is read from the
    // sale, and a sale which holds no override names none
    private SaleView.ManualPriceForm manualPriceForm(Sale sale, Set<ProcessSaleOption> options,
                                                     String description, String price, String quantity) {
        if (!options.contains(ENTER_ITEM_AT_MANUAL_PRICE)) {
            return null;
        }
        UserId overrideGrantedBy = sale.getOverrideGrantedBy();
        return SaleView.ManualPriceForm.builder()
                .authorizedBy(overrideGrantedBy == null ? null : overrideGrantedBy.getValue())
                .description(description)
                .price(price)
                .quantity(quantity)
                .build();
    }

    // an amount as it is shown: always with its two decimals
    private String text(Money money) {
        return money.getAmount().toPlainString();
    }

    // the URL of a sale is written once, in the mapping of the controller method
    private String urlOf(Sale sale) {
        return MvcUriComponentsBuilder
                .fromMethodName(ProcessSaleController.class, "cashierRequestsRecovery", sale.getId().getValue())
                .build()
                .getPath();
    }

}
