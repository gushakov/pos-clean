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
import org.springframework.test.web.servlet.MockMvc;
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
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(containsString("You have not started a sale yet.")));
    }

    @Test
    void managerIsRefusedAtTheCheckoutAndOfferedNoControl() throws Exception {
        mockMvc.perform(get("/checkout").with(manager()))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("The checkout is for cashiers")))
                .andExpect(content().string(not(containsString("<form"))));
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
                .andExpect(content().string(not(containsString("<form"))))
                .andReturn().getResponse().getContentAsString();

        Matcher matcher = SALE_ID.matcher(startedSale);
        assertThat(matcher.find()).as("a sale id in: %s", startedSale).isTrue();
        String saleId = matcher.group(1);

        mockMvc.perform(get("/checkout").with(cashier("cashier-starting")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sale <span>" + saleId + "</span>")));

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
    void saleIsNotStartedWithoutTheCsrfTokenOfTheForm() throws Exception {
        mockMvc.perform(post("/sales").with(cashier("cashier-without-token")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/checkout").with(cashier("cashier-without-token")))
                .andExpect(content().string(containsString("You have not started a sale yet.")));
    }

    // the presenter renders the options it is handed, and no other control

    @Test
    void checkoutPresentedWithoutOptionsShowsNoControl() throws Exception {
        mockMvc.perform(get("/test/checkout-without-options").with(cashier("cashier-probing")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sale <span>PRB424</span>")))
                .andExpect(content().string(not(containsString("<form"))))
                .andExpect(content().string(not(containsString("hx-"))));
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
