package com.github.posclean.infrastructure.adapter.web.checkout;

import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.money.Money;
import com.github.posclean.core.model.sale.*;
import com.github.posclean.core.model.user.UserId;
import com.github.posclean.infrastructure.adapter.web.ViewRenderer;
import lombok.Value;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.FragmentsRendering;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.github.posclean.core.usecase.checkout.ProcessSaleOption.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * What the presenter hands to a template, outcome by outcome: the view, and with it the
 * name of the template, the status and the headers of the response. Nothing is rendered
 * here; that the template shows what the view says is for {@code ProcessSaleIT}.
 */
class ProcessSalePresenterTest {

    static final String SALE_FRAGMENT = "checkout/sale :: sale";

    static final UserId MANAGER = new UserId("manager");

    static final SaleLine TOFU_TWICE = SaleLine.builder()
            .itemId(new ItemId("1001"))
            .description("Tofu, 400 g")
            .unitPrice(money("2.50"))
            .quantity(new Quantity(2))
            .build();

    static final SaleLine MUG_AT_MANUAL_PRICE = SaleLine.builder()
            .description("Mug, blue")
            .unitPrice(money("4.5"))
            .quantity(new Quantity(1))
            .priceAuthorizedBy(MANAGER)
            .build();

    ViewRenderer renderer;

    ProcessSalePresenter presenter;

    @BeforeEach
    void setUp() {
        renderer = mock(ViewRenderer.class);
        // the short form of render() ends in the one which takes a rendering: left
        // real, it brings every outcome to the one place where this test looks
        doCallRealMethod().when(renderer).render(anyString(), anyMap());
        presenter = new ProcessSalePresenter(renderer);
        // the URL of a sale is built from the mapping of the controller, which asks for
        // the request of the current thread
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    /*
        The sale as it is stored: what its view says is the same whatever the outcome.
     */

    @Test
    void saleWithoutLineIsViewedWithNoLineAndRunningTotalOfZero() {
        presenter.presentSuccessfulRecovery(sale().build(), Set.of());

        SaleView view = rendered().saleView();
        assertThat(view.getSaleId()).isEqualTo("7K3QWD");
        assertThat(view.isWithLines()).isFalse();
        assertThat(view.getLines()).isEmpty();
        assertThat(view.getSubtotal()).isEqualTo("0.00");
        assertThat(view.isTaxed()).isFalse();
        assertThat(view.getTax()).isNull();
        assertThat(view.getTotal()).isNull();
        assertThat(view.isAwaitingPayment()).isFalse();
    }

    @Test
    void lineOfTheCatalogIsViewedWithItsItemAndItsFiguresAsText() {
        presenter.presentSuccessfulRecovery(sale().lines(List.of(TOFU_TWICE)).build(), Set.of());

        SaleView view = rendered().saleView();
        assertThat(view.isWithLines()).isTrue();
        assertThat(view.getLines()).containsExactly(SaleLineView.builder()
                .withItemId(true)
                .itemId("1001")
                .description("Tofu, 400 g")
                .unitPrice("2.50")
                .quantity("2")
                .total("5.00")
                .priceAuthorized(false)
                .build());
        assertThat(view.getSubtotal()).isEqualTo("5.00");
    }

    // an amount is shown with its two decimals, however it was written
    @Test
    void lineAtManualPriceIsViewedWithoutItemAndWithTheManagerWhoAuthorizedItsPrice() {
        presenter.presentSuccessfulRecovery(sale().lines(List.of(MUG_AT_MANUAL_PRICE)).build(), Set.of());

        assertThat(rendered().saleView().getLines()).containsExactly(SaleLineView.builder()
                .withItemId(false)
                .description("Mug, blue")
                .unitPrice("4.50")
                .quantity("1")
                .total("4.50")
                .priceAuthorized(true)
                .priceAuthorizedBy("manager")
                .build());
    }

    @Test
    void saleAwaitingPaymentIsViewedWithItsTaxAndItsTotalWithTaxes() {
        Sale awaitingPayment = sale()
                .lines(List.of(TOFU_TWICE))
                .status(SaleStatus.AWAITING_PAYMENT)
                .tax(money("0.40"))
                .build();

        presenter.presentSuccessfulRecovery(awaitingPayment, Set.of());

        SaleView view = rendered().saleView();
        assertThat(view.isAwaitingPayment()).isTrue();
        assertThat(view.isTaxed()).isTrue();
        assertThat(view.getSubtotal()).isEqualTo("5.00");
        assertThat(view.getTax()).isEqualTo("0.40");
        assertThat(view.getTotal()).isEqualTo("5.40");
    }

    /*
        The controls: one per option handed over, and the options alone decide.
     */

    @Test
    void saleHandedNoOptionIsViewedWithoutControl() {
        presenter.presentSuccessfulRecovery(sale().build(), Set.of());

        SaleView view = rendered().saleView();
        assertThat(view.getItemForm()).isNull();
        assertThat(view.getManualPriceForm()).isNull();
        assertThat(view.isEndItemEntryOffered()).isFalse();
        assertThat(view.isOverrideOffered()).isFalse();
    }

    @Test
    void optionToEnterItemIsTheItemFormWithNothingTypedQuantityOfOneAndTheFocus() {
        presenter.presentSuccessfulRecovery(sale().build(), Set.of(ENTER_ITEM));

        SaleView view = rendered().saleView();
        assertThat(view.getItemForm()).isEqualTo(itemForm("", "1", true));
        assertThat(view.getManualPriceForm()).isNull();
        assertThat(view.isEndItemEntryOffered()).isFalse();
        assertThat(view.isOverrideOffered()).isFalse();
    }

    @Test
    void optionToEnterItemAtManualPriceIsItsFormWhichNamesTheManagerAndTakesTheFocus() {
        Sale withOverride = sale().overrideGrantedBy(MANAGER).build();

        presenter.presentSuccessfulRecovery(withOverride, Set.of(ENTER_ITEM, ENTER_ITEM_AT_MANUAL_PRICE));

        SaleView view = rendered().saleView();
        assertThat(view.getManualPriceForm()).isEqualTo(manualPriceForm("manager", "", "", "1"));
        assertThat(view.getItemForm()).isEqualTo(itemForm("", "1", false));
    }

    @Test
    void optionsToEndItemEntryAndToAuthorizeOverrideAreFlags() {
        presenter.presentSuccessfulRecovery(sale().build(), Set.of(END_ITEM_ENTRY, AUTHORIZE_OVERRIDE));

        SaleView view = rendered().saleView();
        assertThat(view.isEndItemEntryOffered()).isTrue();
        assertThat(view.isOverrideOffered()).isTrue();
        assertThat(view.getItemForm()).isNull();
        assertThat(view.getManualPriceForm()).isNull();
    }

    // the presenter does not ask the sale what it accepts: a sale which takes no item
    // any more is shown the item form all the same, if that is what it was handed
    @Test
    void controlIsThereBecauseItsOptionIsWhateverTheSaleSays() {
        Sale awaitingPayment = sale()
                .lines(List.of(TOFU_TWICE))
                .status(SaleStatus.AWAITING_PAYMENT)
                .tax(money("0.40"))
                .build();

        presenter.presentSuccessfulRecovery(awaitingPayment, Set.of(ENTER_ITEM, ENTER_ITEM_AT_MANUAL_PRICE));

        SaleView view = rendered().saleView();
        assertThat(view.getItemForm()).isNotNull();
        // the form names the Manager of the override, and this sale holds none
        assertThat(view.getManualPriceForm()).isEqualTo(manualPriceForm(null, "", "", "1"));
    }

    /*
        The outcomes which present a sale: where the answer goes, and what it says
        beyond the sale.
     */

    @Test
    void startOfNewSaleIsTheSaleFragmentWhichPushesTheUrlOfTheSale() {
        presenter.presentSuccessfulStartOfNewSale(sale().build(), Set.of(ENTER_ITEM));

        Rendered rendered = rendered();
        assertThat(rendered.getViewName()).isEqualTo(SALE_FRAGMENT);
        assertThat(rendered.getStatus()).isNull();
        assertThat(rendered.getHeaders().getFirst("HX-Push-Url")).isEqualTo("/sales/7K3QWD");
        assertThat(outcomeFlags(rendered.saleView())).isEmpty();
    }

    @Test
    void recoveryIsThePageOfTheSale() {
        presenter.presentSuccessfulRecovery(sale().build(), Set.of(ENTER_ITEM));

        Rendered rendered = rendered();
        assertThat(rendered.getViewName()).isEqualTo("checkout/sale-page");
        assertThat(rendered.getStatus()).isNull();
        assertThat(rendered.getHeaders().isEmpty()).isTrue();
        assertThat(outcomeFlags(rendered.saleView())).isEmpty();
    }

    @Test
    void entryOfItemIsTheSaleFragmentAndSaysNothingMore() {
        presenter.presentSuccessfulEntryOfItem(sale().lines(List.of(TOFU_TWICE)).build(), Set.of(ENTER_ITEM));

        assertIsTheSaleFragmentWhichSaysNothingMore(rendered());
    }

    @Test
    void endOfItemEntryIsTheSaleFragmentAndSaysNothingMore() {
        presenter.presentSuccessfulEndOfItemEntry(sale().lines(List.of(TOFU_TWICE)).build(), Set.of());

        assertIsTheSaleFragmentWhichSaysNothingMore(rendered());
    }

    @Test
    void authorizationOfOverrideIsTheSaleFragmentAndSaysNothingMore() {
        presenter.presentSuccessfulAuthorizationOfOverride(sale().overrideGrantedBy(MANAGER).build(),
                Set.of(ENTER_ITEM, ENTER_ITEM_AT_MANUAL_PRICE));

        assertIsTheSaleFragmentWhichSaysNothingMore(rendered());
    }

    @Test
    void entryOfItemAtManualPriceIsTheSaleFragmentAndSaysNothingMore() {
        presenter.presentSuccessfulEntryOfItemAtManualPrice(sale().lines(List.of(MUG_AT_MANUAL_PRICE)).build(),
                Set.of(ENTER_ITEM));

        assertIsTheSaleFragmentWhichSaysNothingMore(rendered());
    }

    @Test
    void itemWhichIsNotFoundIsTheSaleAgainWithWhatWasTypedAndTheIdentifierWhichNamesNoItem() {
        presenter.presentErrorIfItemIsNotFound(sale().build(), new ItemId("9999"), new Quantity(3),
                Set.of(ENTER_ITEM));

        Rendered rendered = rendered();
        assertThat(rendered.getViewName()).isEqualTo(SALE_FRAGMENT);
        assertThat(rendered.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        SaleView view = rendered.saleView();
        assertThat(outcomeFlags(view)).containsExactly("itemNotFound");
        assertThat(view.getRejectedItemId()).isEqualTo("9999");
        assertThat(view.getItemForm()).isEqualTo(itemForm("9999", "3", true));
    }

    // what the message names does not depend on the form being there
    @Test
    void identifierWhichNamesNoItemIsSaidEvenWithoutTheItemForm() {
        presenter.presentErrorIfItemIsNotFound(sale().build(), new ItemId("9999"), new Quantity(3), Set.of());

        SaleView view = rendered().saleView();
        assertThat(view.getRejectedItemId()).isEqualTo("9999");
        assertThat(view.getItemForm()).isNull();
    }

    @Test
    void malformedItemEntryIsTheSaleAgainWithWhatWasTyped() {
        presenter.presentErrorIfItemEntryIsMalformed(sale().build(), null, "two", Set.of(ENTER_ITEM));

        Rendered rendered = rendered();
        assertThat(rendered.getViewName()).isEqualTo(SALE_FRAGMENT);
        assertThat(rendered.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        SaleView view = rendered.saleView();
        assertThat(outcomeFlags(view)).containsExactly("itemEntryMalformed");
        assertThat(view.getRejectedItemId()).isNull();
        // a field which was not sent at all is shown empty
        assertThat(view.getItemForm()).isEqualTo(itemForm("", "two", true));
    }

    @Test
    void optionWhichIsNotOfferedIsTheSaleAsItIsWithTheControlsItHasNow() {
        Sale awaitingPayment = sale()
                .lines(List.of(TOFU_TWICE))
                .status(SaleStatus.AWAITING_PAYMENT)
                .tax(money("0.40"))
                .build();

        presenter.presentErrorIfOptionIsNotOffered(awaitingPayment, ENTER_ITEM, Set.of());

        Rendered rendered = rendered();
        assertThat(rendered.getViewName()).isEqualTo(SALE_FRAGMENT);
        assertThat(rendered.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        SaleView view = rendered.saleView();
        assertThat(outcomeFlags(view)).containsExactly("optionNotOffered");
        assertThat(view.getItemForm()).isNull();
        assertThat(view.isAwaitingPayment()).isTrue();
    }

    @Test
    void overrideCodeWhichIsNotAcceptedIsTheSaleAgainWithTheControlToGiveCodeAgain() {
        presenter.presentErrorIfOverrideCodeIsNotAccepted(sale().build(), Set.of(ENTER_ITEM, AUTHORIZE_OVERRIDE));

        Rendered rendered = rendered();
        assertThat(rendered.getViewName()).isEqualTo(SALE_FRAGMENT);
        assertThat(rendered.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        SaleView view = rendered.saleView();
        assertThat(outcomeFlags(view)).containsExactly("overrideCodeNotAccepted");
        assertThat(view.isOverrideOffered()).isTrue();
    }

    @Test
    void malformedEntryAtManualPriceIsTheSaleAgainWithWhatWasTyped() {
        Sale withOverride = sale().overrideGrantedBy(MANAGER).build();

        presenter.presentErrorIfManualPriceEntryIsMalformed(withOverride, "Mug, blue", "four", null,
                Set.of(ENTER_ITEM, ENTER_ITEM_AT_MANUAL_PRICE));

        Rendered rendered = rendered();
        assertThat(rendered.getViewName()).isEqualTo(SALE_FRAGMENT);
        assertThat(rendered.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        SaleView view = rendered.saleView();
        assertThat(outcomeFlags(view)).containsExactly("manualPriceEntryMalformed");
        assertThat(view.getManualPriceForm()).isEqualTo(manualPriceForm("manager", "Mug, blue", "four", ""));
        // the other form is as it is before anything is typed
        assertThat(view.getItemForm()).isEqualTo(itemForm("", "1", false));
    }

    /*
        The checkout.
     */

    @Test
    void checkoutIsPageWithTheSalesOfTheCashierAndFlagPerOption() {
        Sale other = Sale.builder().id(new SaleId("8M4RXE")).cashierId(new UserId("cashier")).build();

        presenter.presentCheckout(List.of(sale().build(), other), Set.of(START_NEW_SALE, REQUEST_RECOVERY));

        Rendered rendered = rendered();
        assertThat(rendered.getViewName()).isEqualTo("checkout/checkout");
        assertThat(rendered.getStatus()).isNull();
        assertThat(rendered.checkoutView()).isEqualTo(CheckoutView.builder()
                .startOfNewSaleOffered(true)
                .withSales(true)
                .saleIds(List.of("7K3QWD", "8M4RXE"))
                .recoveryOffered(true)
                .build());
    }

    @Test
    void checkoutHandedNoSaleAndNoOptionIsViewedWithoutSaleAndWithoutControl() {
        presenter.presentCheckout(List.of(), Set.of());

        assertThat(rendered().checkoutView()).isEqualTo(CheckoutView.builder()
                .startOfNewSaleOffered(false)
                .withSales(false)
                .saleIds(List.of())
                .recoveryOffered(false)
                .build());
    }

    /*
        The refusals: pages, which tell htmx to replace the page they are reached from.
     */

    @Test
    void userWhoIsNoCashierIsRefusedWithPage() {
        presenter.presentErrorIfUserIsNotCashier();

        assertIsRefusalPage(rendered(), "checkout/not-cashier", HttpStatus.FORBIDDEN);
    }

    @Test
    void saleWhichIsNotFoundIsRefusedWithPageWhichNamesWhatWasAskedFor() {
        presenter.presentErrorIfSaleIsNotFound("NO-SUCH");

        Rendered rendered = rendered();
        assertIsRefusalPage(rendered, "checkout/sale-not-found", HttpStatus.NOT_FOUND);
        assertThat(rendered.getModel()).containsEntry("saleId", "NO-SUCH");
    }

    @Test
    void saleOfAnotherCashierIsRefusedWithPageWhichNamesTheSale() {
        presenter.presentErrorIfSaleBelongsToAnotherCashier(new SaleId("7K3QWD"));

        Rendered rendered = rendered();
        assertIsRefusalPage(rendered, "checkout/sale-of-another-cashier", HttpStatus.FORBIDDEN);
        assertThat(rendered.getModel()).containsEntry("saleId", "7K3QWD");
    }

    private void assertIsTheSaleFragmentWhichSaysNothingMore(Rendered rendered) {
        assertThat(rendered.getViewName()).isEqualTo(SALE_FRAGMENT);
        assertThat(rendered.getStatus()).isNull();
        assertThat(rendered.getHeaders().isEmpty()).isTrue();
        assertThat(outcomeFlags(rendered.saleView())).isEmpty();
        assertThat(rendered.saleView().getRejectedItemId()).isNull();
    }

    private void assertIsRefusalPage(Rendered rendered, String viewName, HttpStatus status) {
        assertThat(rendered.getViewName()).isEqualTo(viewName);
        assertThat(rendered.getStatus()).isEqualTo(status);
        assertThat(rendered.getHeaders().getFirst("HX-Retarget")).isEqualTo("main");
        assertThat(rendered.getHeaders().getFirst("HX-Reselect")).isEqualTo("main");
        assertThat(rendered.getHeaders().getFirst("HX-Reswap")).isEqualTo("outerHTML");
    }

    /**
     * The one rendering the presenter asked for: an outcome is presented once, as one
     * fragment or one page.
     */
    private Rendered rendered() {
        ArgumentCaptor<FragmentsRendering> captor = ArgumentCaptor.forClass(FragmentsRendering.class);
        verify(renderer).render(captor.capture());
        FragmentsRendering rendering = captor.getValue();
        assertThat(rendering.fragments()).hasSize(1);
        ModelAndView fragment = rendering.fragments().iterator().next();
        return new Rendered(fragment.getViewName(), fragment.getModel(), rendering.status(), rendering.headers());
    }

    // the flags which say something of the outcome, by name: an outcome raises one at most
    private static List<String> outcomeFlags(SaleView view) {
        List<String> flags = new ArrayList<>();
        if (view.isOptionNotOffered()) {
            flags.add("optionNotOffered");
        }
        if (view.isItemNotFound()) {
            flags.add("itemNotFound");
        }
        if (view.isItemEntryMalformed()) {
            flags.add("itemEntryMalformed");
        }
        if (view.isOverrideCodeNotAccepted()) {
            flags.add("overrideCodeNotAccepted");
        }
        if (view.isManualPriceEntryMalformed()) {
            flags.add("manualPriceEntryMalformed");
        }
        return flags;
    }

    private static Sale.SaleBuilder sale() {
        return Sale.builder().id(new SaleId("7K3QWD")).cashierId(new UserId("cashier"));
    }

    private static Money money(String amount) {
        return new Money(new BigDecimal(amount));
    }

    private static SaleView.ItemForm itemForm(String itemId, String quantity, boolean focused) {
        return SaleView.ItemForm.builder().itemId(itemId).quantity(quantity).focused(focused).build();
    }

    private static SaleView.ManualPriceForm manualPriceForm(String authorizedBy, String description,
                                                           String price, String quantity) {
        return SaleView.ManualPriceForm.builder()
                .authorizedBy(authorizedBy)
                .description(description)
                .price(price)
                .quantity(quantity)
                .build();
    }

    @Value
    static class Rendered {

        String viewName;
        Map<String, Object> model;
        HttpStatusCode status;
        HttpHeaders headers;

        // the view is all the template of a sale is handed: neither the sale nor the
        // options are within its reach
        SaleView saleView() {
            assertThat(model).containsOnlyKeys("view");
            return (SaleView) model.get("view");
        }

        CheckoutView checkoutView() {
            assertThat(model).containsOnlyKeys("view");
            return (CheckoutView) model.get("view");
        }

    }

}
