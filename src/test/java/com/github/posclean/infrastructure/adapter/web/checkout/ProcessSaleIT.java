package com.github.posclean.infrastructure.adapter.web.checkout;

import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.model.user.UserId;
import com.github.posclean.infrastructure.AbstractPostgresIT;
import com.github.posclean.infrastructure.adapter.web.WebController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * <em>Process Sale</em> through the whole application: HTTP request, use case, PostgreSQL,
 * rendered HTML. Each test signs in a cashier of its own, since the sales it starts are
 * committed.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ProcessSaleIT extends AbstractPostgresIT {

    static final Pattern SALE_ID = Pattern.compile("Sale <span>([2-9A-Z]{6})</span>");

    /**
     * The one header in the {@code hx-headers} of a control: its name, then its value.
     */
    static final Pattern CSRF_HEADER = Pattern.compile(
            "hx-headers=\"\\{(?:&quot;|')([^&']+)(?:&quot;|')\\s*:\\s*(?:&quot;|')([^&']+)(?:&quot;|')}\"");

    @Autowired
    MockMvc mockMvc;

    // cashierVisitsCheckout

    @Test
    void anonymousVisitorIsSentToTheLoginForm() throws Exception {
        mockMvc.perform(get("/checkout"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void cashierSeesTheCheckoutWithTheControlToStartNewSale() throws Exception {
        mockMvc.perform(get("/checkout").with(cashier("cashier-visiting")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("Start a new sale")))
                .andExpect(content().string(containsString("hx-post=\"/sales\"")))
                // the control is no form: its CSRF token travels as a request header
                .andExpect(content().string(containsString("hx-headers=")))
                .andExpect(content().string(not(containsString("<form"))))
                .andExpect(content().string(containsString("You have not started a sale yet.")));
    }

    @Test
    void controlToStartNewSaleCarriesTheCsrfTokenWhichThePostAccepts() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String checkout = mockMvc.perform(get("/checkout").session(session).with(cashier("cashier-clicking")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        Matcher header = CSRF_HEADER.matcher(checkout);
        assertThat(header.find()).as("a CSRF header in: %s", checkout).isTrue();

        // what htmx sends when the Cashier clicks: the headers of the control, no parameter
        mockMvc.perform(post("/sales").session(session).with(cashier("cashier-clicking"))
                        .header(header.group(1), header.group(2)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No items yet.")));
    }

    @Test
    void managerIsRefusedAtTheCheckoutAndOfferedNoControl() throws Exception {
        mockMvc.perform(get("/checkout").with(manager()))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("The checkout is for cashiers")))
                .andExpect(content().string(not(containsString("hx-"))));
    }

    // cashierStartsNewSale

    @Test
    void cashierStartsNewSaleWhichIsPresentedThenListedAtTheCheckout() throws Exception {
        String startedSale = mockMvc.perform(post("/sales").with(cashier("cashier-starting")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No items yet.")))
                // the outcome is a fragment for the page which is already there
                .andExpect(content().string(not(containsString("<html"))))
                // no interaction acts on a started sale yet: it shows no control
                .andExpect(content().string(not(containsString("hx-"))))
                .andReturn().getResponse().getContentAsString();

        String saleId = saleIdIn(startedSale);

        // the sale is listed as a link to itself
        mockMvc.perform(get("/checkout").with(cashier("cashier-starting")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "<a href=\"/sales/" + saleId + "\">Sale <span>" + saleId + "</span></a>")));

        // a sale is listed for its own cashier only
        mockMvc.perform(get("/checkout").with(cashier("cashier-visiting-later")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Sale <span>" + saleId + "</span>"))));
    }

    @Test
    void managerCannotStartSale() throws Exception {
        mockMvc.perform(post("/sales").with(manager()).with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("The checkout is for cashiers")));
    }

    @Test
    void saleIsNotStartedWithoutTheCsrfTokenOfTheControl() throws Exception {
        mockMvc.perform(post("/sales").with(cashier("cashier-without-token")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/checkout").with(cashier("cashier-without-token")))
                .andExpect(content().string(containsString("You have not started a sale yet.")));
    }

    // cashierRequestsRecovery

    @Test
    void startingSalePushesItsUrlAtWhichTheSaleIsRecoveredAsPage() throws Exception {
        MvcResult started = mockMvc.perform(post("/sales").with(cashier("cashier-recovering")).with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        String saleId = saleIdIn(started.getResponse().getContentAsString());

        // what htmx puts in the address bar, so what a reload requests
        assertThat(started.getResponse().getHeader("HX-Push-Url")).isEqualTo("/sales/" + saleId);

        mockMvc.perform(get("/sales/" + saleId).with(cashier("cashier-recovering")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                // a page of its own, with the element later outcomes are swapped into
                .andExpect(content().string(containsString("<html")))
                .andExpect(content().string(containsString("id=\"register\"")))
                .andExpect(content().string(containsString("Sale <span>" + saleId + "</span>")))
                .andExpect(content().string(containsString("No items yet.")))
                // no interaction acts on a sale yet: it shows no control
                .andExpect(content().string(not(containsString("hx-"))));
    }

    @Test
    void saleOfAnotherCashierIsRefusedAndNotShown() throws Exception {
        String startedSale = mockMvc.perform(post("/sales").with(cashier("cashier-owning")).with(csrf()))
                .andReturn().getResponse().getContentAsString();
        String saleId = saleIdIn(startedSale);

        mockMvc.perform(get("/sales/" + saleId).with(cashier("cashier-intruding")))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("was started by another cashier")))
                .andExpect(content().string(not(containsString("No items yet."))));
    }

    @Test
    void saleWhichDoesNotExistIsNotFound() throws Exception {
        mockMvc.perform(get("/sales/NOSALE").with(cashier("cashier-mistyping")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("There is no sale <strong>NOSALE</strong>.")));
    }

    @Test
    void managerCannotRecoverSale() throws Exception {
        mockMvc.perform(get("/sales/NOSALE").with(manager()))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("The checkout is for cashiers")));
    }

    // the presenter renders the options it is handed, and no other control

    @Test
    void checkoutPresentedWithoutOptionsShowsNoControl() throws Exception {
        mockMvc.perform(get("/test/checkout-without-options").with(cashier("cashier-probing")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sale <span>PRB424</span>")))
                .andExpect(content().string(not(containsString("<form"))))
                .andExpect(content().string(not(containsString("hx-"))))
                // the sale is listed, but not as a link
                .andExpect(content().string(not(containsString("href=\"/sales"))));
    }

    private static String saleIdIn(String html) {
        Matcher matcher = SALE_ID.matcher(html);
        assertThat(matcher.find()).as("a sale id in: %s", html).isTrue();
        return matcher.group(1);
    }

    private static RequestPostProcessor cashier(String username) {
        return user(username).roles("CASHIER");
    }

    private static RequestPostProcessor manager() {
        return user("manager").roles("MANAGER");
    }

    @TestConfiguration
    static class Config {

        @Bean
        PresenterProbeController presenterProbeController(ProcessSalePresenter presenter) {
            return new PresenterProbeController(presenter);
        }

    }

    /**
     * Drives the presenter directly, with a set of options no interaction produces yet.
     */
    @WebController
    static class PresenterProbeController {

        private final ProcessSalePresenter presenter;

        PresenterProbeController(ProcessSalePresenter presenter) {
            this.presenter = presenter;
        }

        @GetMapping("/test/checkout-without-options")
        public void checkoutWithoutOptions() {
            Sale sale = Sale.builder().id(new SaleId("PRB424")).cashierId(new UserId("cashier-probing")).build();
            presenter.presentCheckout(List.of(sale), Set.of());
        }

    }

}
