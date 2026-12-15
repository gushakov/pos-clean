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
import org.springframework.test.web.servlet.ResultActions;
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
                // a started sale offers the entry of an item
                .andExpect(content().string(containsString("Enter item")))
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
                // a recovered sale offers the entry of an item, into this sale
                .andExpect(content().string(containsString("hx-post=\"/sales/" + saleId + "/lines\"")));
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

    // cashierEntersItem

    @Test
    void cashierEntersItemsWhichAreRecordedPresentedWithRunningTotalAndStillThereOnReload() throws Exception {
        String saleId = startSaleAs("cashier-entering");

        enterItem(saleId, "1001", "1", "cashier-entering")
                .andExpect(status().isOk())
                // the outcome is a fragment for the page which is already there
                .andExpect(content().string(not(containsString("<html"))))
                .andExpect(content().string(containsString("Tofu, 400 g")))
                .andExpect(content().string(containsString("Running total")))
                .andExpect(content().string(containsString(">2.50</td>")))
                .andExpect(content().string(not(containsString("No items yet."))))
                // the Cashier repeats the step: the control is there again, without
                // what was entered and with a quantity of one
                .andExpect(content().string(containsString("hx-post=\"/sales/" + saleId + "/lines\"")))
                .andExpect(content().string(not(containsString("value=\"1001\""))))
                .andExpect(content().string(containsString("value=\"1\"")));

        // extension 3b: several of the same item, as one line
        String afterSecondEntry = enterItem(saleId, "1005", "3", "cashier-entering")
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(afterSecondEntry)
                .contains("Tofu, 400 g", "Apples, 1 kg", ">8.97</td>")
                // 2.50 + 3 x 2.99
                .contains("<td class=\"text-end fw-bold\">11.47</td>");
        assertThat(afterSecondEntry.indexOf("Tofu, 400 g"))
                .as("lines in the order of their entry")
                .isLessThan(afterSecondEntry.indexOf("Apples, 1 kg"));

        // the sale is stored: a reload shows the same lines and the same total
        mockMvc.perform(get("/sales/" + saleId).with(cashier("cashier-entering")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<html")))
                .andExpect(content().string(containsString("Tofu, 400 g")))
                .andExpect(content().string(containsString("Apples, 1 kg")))
                .andExpect(content().string(containsString("<td class=\"text-end fw-bold\">11.47</td>")));
    }

    @Test
    void sameItemEnteredTwiceMakesTwoLines() throws Exception {
        String saleId = startSaleAs("cashier-entering-twice");
        enterItem(saleId, "1002", "1", "cashier-entering-twice");

        String afterSecondEntry = enterItem(saleId, "1002", "1", "cashier-entering-twice")
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(afterSecondEntry.split("Veggie burger", -1)).hasSize(3);
        assertThat(afterSecondEntry).contains("<td class=\"text-end fw-bold\">8.50</td>");
    }

    @Test
    void controlToEnterItemCarriesTheCsrfTokenWhichThePostAccepts() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String saleId = saleIdIn(mockMvc.perform(post("/sales").session(session)
                        .with(cashier("cashier-typing")).with(csrf()))
                .andReturn().getResponse().getContentAsString());
        String salePage = mockMvc.perform(get("/sales/" + saleId).session(session).with(cashier("cashier-typing")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        Matcher header = CSRF_HEADER.matcher(salePage);
        assertThat(header.find()).as("a CSRF header in: %s", salePage).isTrue();

        // what htmx sends when the Cashier submits: the inputs of the form, the headers
        // of the control
        mockMvc.perform(post("/sales/" + saleId + "/lines").session(session).with(cashier("cashier-typing"))
                        .header(header.group(1), header.group(2))
                        .param("itemId", "1003").param("quantity", "2"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Oat milk, 1 l")));
    }

    @Test
    void itemWhichTheCatalogDoesNotKnowIsRejectedAndNothingIsRecorded() throws Exception {
        String saleId = startSaleAs("cashier-mistyping-item");

        // extension 3a: the Cashier stays on the sale, with what was typed
        enterItem(saleId, "9999", "2", "cashier-mistyping-item")
                .andExpect(status().is(422))
                .andExpect(content().string(not(containsString("<html"))))
                .andExpect(content().string(containsString("There is no item <strong>9999</strong>.")))
                .andExpect(content().string(containsString("value=\"9999\"")))
                .andExpect(content().string(containsString("value=\"2\"")))
                .andExpect(content().string(containsString("hx-post=\"/sales/" + saleId + "/lines\"")));

        mockMvc.perform(get("/sales/" + saleId).with(cashier("cashier-mistyping-item")))
                .andExpect(content().string(containsString("No items yet.")))
                .andExpect(content().string(not(containsString("There is no item"))));
    }

    @Test
    void entryWhichIsNoItemIdWithQuantityIsRejectedAndNothingIsRecorded() throws Exception {
        String saleId = startSaleAs("cashier-fumbling");

        enterItem(saleId, "1001", "none", "cashier-fumbling")
                .andExpect(status().isBadRequest())
                .andExpect(content().string(not(containsString("<html"))))
                .andExpect(content().string(containsString("Enter an item identifier and a quantity of 1 or more.")))
                .andExpect(content().string(containsString("value=\"1001\"")))
                .andExpect(content().string(containsString("value=\"none\"")));

        enterItem(saleId, " ", "1", "cashier-fumbling")
                .andExpect(status().isBadRequest());

        // a control which sends nothing at all is answered the same way
        mockMvc.perform(post("/sales/" + saleId + "/lines").with(cashier("cashier-fumbling")).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("Enter an item identifier and a quantity of 1 or more.")));

        mockMvc.perform(get("/sales/" + saleId).with(cashier("cashier-fumbling")))
                .andExpect(content().string(containsString("No items yet.")));
    }

    @Test
    void itemIsNotEnteredIntoTheSaleOfAnotherCashier() throws Exception {
        String saleId = startSaleAs("cashier-owning-lines");

        enterItem(saleId, "1001", "1", "cashier-intruding-lines")
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("was started by another cashier")))
                .andExpect(content().string(not(containsString("Tofu"))));

        mockMvc.perform(get("/sales/" + saleId).with(cashier("cashier-owning-lines")))
                .andExpect(content().string(containsString("No items yet.")));
    }

    @Test
    void itemIsNotEnteredIntoSaleWhichDoesNotExist() throws Exception {
        enterItem("NOSALE", "1001", "1", "cashier-entering-nowhere")
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("There is no sale <strong>NOSALE</strong>.")));
    }

    @Test
    void managerCannotEnterItem() throws Exception {
        String saleId = startSaleAs("cashier-watched");

        mockMvc.perform(post("/sales/" + saleId + "/lines").with(manager()).with(csrf())
                        .param("itemId", "1001").param("quantity", "1"))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("The checkout is for cashiers")));
    }

    @Test
    void itemIsNotEnteredWithoutTheCsrfTokenOfTheControl() throws Exception {
        String saleId = startSaleAs("cashier-entering-without-token");

        mockMvc.perform(post("/sales/" + saleId + "/lines").with(cashier("cashier-entering-without-token"))
                        .param("itemId", "1001").param("quantity", "1"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/sales/" + saleId).with(cashier("cashier-entering-without-token")))
                .andExpect(content().string(containsString("No items yet.")));
    }

    // cashierEndsItemEntry

    @Test
    void saleOffersTheEndOfItemEntryOnceItHasLine() throws Exception {
        String saleId = startSaleAs("cashier-about-to-end");

        // nothing to pay for yet: the sale offers the entry of an item only
        mockMvc.perform(get("/sales/" + saleId).with(cashier("cashier-about-to-end")))
                .andExpect(content().string(containsString("hx-post=\"/sales/" + saleId + "/lines\"")))
                .andExpect(content().string(not(containsString("end-of-item-entry"))));

        enterItem(saleId, "1001", "1", "cashier-about-to-end")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("hx-post=\"/sales/" + saleId + "/lines\"")))
                .andExpect(content().string(containsString("hx-post=\"/sales/" + saleId + "/end-of-item-entry\"")))
                .andExpect(content().string(containsString("End item entry")));
    }

    @Test
    void cashierEndsItemEntryAndIsPresentedTheTotalWithTaxesWhichIsStillThereOnReload() throws Exception {
        String saleId = startSaleAs("cashier-ending");
        enterItem(saleId, "1001", "1", "cashier-ending");
        enterItem(saleId, "1005", "3", "cashier-ending");

        // step 5: 2.50 + 3 x 2.99 = 11.47, the stub calculator takes 8 %, 0.92
        endItemEntry(saleId, "cashier-ending")
                .andExpect(status().isOk())
                // the outcome is a fragment for the page which is already there
                .andExpect(content().string(not(containsString("<html"))))
                .andExpect(content().string(containsString("Tofu, 400 g")))
                .andExpect(content().string(containsString("Apples, 1 kg")))
                .andExpect(content().string(containsString("Subtotal")))
                .andExpect(content().string(not(containsString("Running total"))))
                .andExpect(content().string(containsString("<td class=\"text-end fw-bold\">11.47</td>")))
                .andExpect(content().string(containsString("<td class=\"text-end\">0.92</td>")))
                .andExpect(content().string(containsString("<td class=\"text-end fw-bold fs-5\">12.39</td>")))
                .andExpect(content().string(containsString("The sale awaits payment.")))
                // no payment interaction exists yet: a sale which awaits payment offers
                // nothing, so the fragment carries no control at all
                .andExpect(content().string(not(containsString("<form"))))
                .andExpect(content().string(not(containsString("hx-"))));

        // status and tax are stored: a reload shows the same sale, and no control
        mockMvc.perform(get("/sales/" + saleId).with(cashier("cashier-ending")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<html")))
                .andExpect(content().string(containsString("<td class=\"text-end\">0.92</td>")))
                .andExpect(content().string(containsString("<td class=\"text-end fw-bold fs-5\">12.39</td>")))
                .andExpect(content().string(containsString("The sale awaits payment.")))
                .andExpect(content().string(not(containsString("<form"))))
                .andExpect(content().string(not(containsString("hx-"))));
    }

    @Test
    void controlToEndItemEntryCarriesTheCsrfTokenWhichThePostAccepts() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String saleId = saleIdIn(mockMvc.perform(post("/sales").session(session)
                        .with(cashier("cashier-clicking-end")).with(csrf()))
                .andReturn().getResponse().getContentAsString());
        mockMvc.perform(post("/sales/" + saleId + "/lines").session(session)
                        .with(cashier("cashier-clicking-end")).with(csrf())
                        .param("itemId", "1004").param("quantity", "1"))
                .andExpect(status().isOk());
        // the page as a browser gets it, with the token of the session
        String salePage = mockMvc.perform(get("/sales/" + saleId).session(session)
                        .with(cashier("cashier-clicking-end")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // the control is a button and no form: its token travels as a request header
        String control = salePage.substring(salePage.indexOf("<button type=\"button\""));
        assertThat(control).contains("end-of-item-entry");
        Matcher header = CSRF_HEADER.matcher(control);
        assertThat(header.find()).as("a CSRF header in: %s", control).isTrue();

        // what htmx sends when the Cashier clicks: the headers of the control, no parameter
        mockMvc.perform(post("/sales/" + saleId + "/end-of-item-entry").session(session)
                        .with(cashier("cashier-clicking-end"))
                        .header(header.group(1), header.group(2)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The sale awaits payment.")));
    }

    /*
        A page which shows a sale as it no longer is: a second tab, still with the form
        of an item entry, on a sale whose item entry has ended in the first. The step is
        not done, and the answer is the sale as it is, with the controls it has now: the
        stale page heals itself.
     */
    @Test
    void itemEnteredFromStalePageAfterItemEntryHasEndedIsRefusedAndTheSaleIsShownAsItIs() throws Exception {
        String saleId = startSaleAs("cashier-with-stale-page");
        enterItem(saleId, "1001", "1", "cashier-with-stale-page");
        endItemEntry(saleId, "cashier-with-stale-page").andExpect(status().isOk());

        enterItem(saleId, "1005", "1", "cashier-with-stale-page")
                .andExpect(status().isConflict())
                // a fragment, swapped where the answer of the step would have gone
                .andExpect(content().string(not(containsString("<html"))))
                .andExpect(content().string(containsString("That step is not available for this sale.")))
                .andExpect(content().string(containsString("Tofu, 400 g")))
                .andExpect(content().string(not(containsString("Apples"))))
                .andExpect(content().string(containsString("The sale awaits payment.")))
                .andExpect(content().string(not(containsString("<form"))))
                .andExpect(content().string(not(containsString("hx-"))));

        // the guard comes before what was typed is read: no "malformed entry" here
        enterItem(saleId, " ", "none", "cashier-with-stale-page")
                .andExpect(status().isConflict())
                .andExpect(content().string(not(containsString("Enter an item identifier"))));

        // nothing was recorded, and the message does not outlive its answer
        mockMvc.perform(get("/sales/" + saleId).with(cashier("cashier-with-stale-page")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Apples"))))
                .andExpect(content().string(not(containsString("That step is not available"))));
    }

    @Test
    void itemEntryIsNotEndedTwice() throws Exception {
        String saleId = startSaleAs("cashier-ending-twice");
        enterItem(saleId, "1002", "2", "cashier-ending-twice");
        endItemEntry(saleId, "cashier-ending-twice").andExpect(status().isOk());

        // 2 x 4.25 = 8.50, and 8 % of it once
        endItemEntry(saleId, "cashier-ending-twice")
                .andExpect(status().isConflict())
                .andExpect(content().string(containsString("That step is not available for this sale.")))
                .andExpect(content().string(containsString("<td class=\"text-end\">0.68</td>")))
                .andExpect(content().string(containsString("<td class=\"text-end fw-bold fs-5\">9.18</td>")));
    }

    @Test
    void itemEntryIsNotEndedOnSaleWithoutLineWhichStillTakesItems() throws Exception {
        String saleId = startSaleAs("cashier-ending-nothing");

        // no control offers this: the request did not come from the page
        endItemEntry(saleId, "cashier-ending-nothing")
                .andExpect(status().isConflict())
                .andExpect(content().string(containsString("That step is not available for this sale.")))
                .andExpect(content().string(containsString("No items yet.")))
                // the sale is presented with the option it does have
                .andExpect(content().string(containsString("hx-post=\"/sales/" + saleId + "/lines\"")))
                .andExpect(content().string(not(containsString("end-of-item-entry"))));

        // still in item entry
        enterItem(saleId, "1003", "1", "cashier-ending-nothing")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Oat milk, 1 l")));
    }

    @Test
    void itemEntryIsNotEndedOnTheSaleOfAnotherCashierNorByManagerNorOnSaleWhichDoesNotExist() throws Exception {
        String saleId = startSaleAs("cashier-owning-end");
        enterItem(saleId, "1001", "1", "cashier-owning-end");

        endItemEntry(saleId, "cashier-intruding-end")
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("was started by another cashier")));

        mockMvc.perform(post("/sales/" + saleId + "/end-of-item-entry").with(manager()).with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("The checkout is for cashiers")));

        endItemEntry("NOSALE", "cashier-owning-end")
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("There is no sale <strong>NOSALE</strong>.")));

        // the sale is still in item entry
        mockMvc.perform(get("/sales/" + saleId).with(cashier("cashier-owning-end")))
                .andExpect(content().string(containsString("Running total")))
                .andExpect(content().string(containsString("hx-post=\"/sales/" + saleId + "/end-of-item-entry\"")));
    }

    /*
        A refusal is a page. Reached from a control, it must not land inside the element
        the control targets: the answer tells htmx to replace the <main> of the page with
        its own. Reached by navigation, the same answer is the page the browser shows.
     */
    @Test
    void refusalsAreWholePagesWhichTellHtmxToReplaceThePageWhereverTheyAreReachedFrom() throws Exception {
        String saleId = startSaleAs("cashier-owning-page");

        List<MvcResult> refusals = List.of(
                // not found, from a control and by navigation
                enterItem("NOSALE", "1001", "1", "cashier-refused").andReturn(),
                mockMvc.perform(get("/sales/NOSALE").with(cashier("cashier-refused"))).andReturn(),
                // the sale of another cashier, from a control and by navigation
                enterItem(saleId, "1001", "1", "cashier-refused").andReturn(),
                mockMvc.perform(get("/sales/" + saleId).with(cashier("cashier-refused"))).andReturn(),
                // not a cashier
                mockMvc.perform(post("/sales").with(manager()).with(csrf())).andReturn(),
                mockMvc.perform(get("/checkout").with(manager())).andReturn());

        assertThat(refusals).allSatisfy(refusal -> {
            assertThat(refusal.getResponse().getStatus()).isBetween(403, 404);
            assertThat(refusal.getResponse().getContentAsString()).contains("<html", "<main");
            assertThat(refusal.getResponse().getHeader("HX-Retarget")).isEqualTo("main");
            assertThat(refusal.getResponse().getHeader("HX-Reselect")).isEqualTo("main");
            assertThat(refusal.getResponse().getHeader("HX-Reswap")).isEqualTo("outerHTML");
        });
    }

    // the presenter renders the options it is handed, and no other control

    @Test
    void salePresentedWithoutOptionsShowsNoControl() throws Exception {
        mockMvc.perform(get("/test/sale-without-options").with(cashier("cashier-probing")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sale <span>PRB424</span>")))
                .andExpect(content().string(containsString("No items yet.")))
                .andExpect(content().string(not(containsString("<form"))))
                .andExpect(content().string(not(containsString("hx-"))));
    }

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

    private String startSaleAs(String username) throws Exception {
        return saleIdIn(mockMvc.perform(post("/sales").with(cashier(username)).with(csrf()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private ResultActions enterItem(String saleId, String itemId, String quantity, String username) throws Exception {
        return mockMvc.perform(post("/sales/" + saleId + "/lines").with(cashier(username)).with(csrf())
                .param("itemId", itemId).param("quantity", quantity));
    }

    private ResultActions endItemEntry(String saleId, String username) throws Exception {
        return mockMvc.perform(post("/sales/" + saleId + "/end-of-item-entry").with(cashier(username)).with(csrf()));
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
     * Drives the presenter directly, with a set of options no interaction produces.
     */
    @WebController
    static class PresenterProbeController {

        private final ProcessSalePresenter presenter;

        PresenterProbeController(ProcessSalePresenter presenter) {
            this.presenter = presenter;
        }

        @GetMapping("/test/checkout-without-options")
        public void checkoutWithoutOptions() {
            presenter.presentCheckout(List.of(probedSale()), Set.of());
        }

        @GetMapping("/test/sale-without-options")
        public void saleWithoutOptions() {
            presenter.presentSuccessfulRecovery(probedSale(), Set.of());
        }

        private static Sale probedSale() {
            return Sale.builder().id(new SaleId("PRB424")).cashierId(new UserId("cashier-probing")).build();
        }

    }

}
