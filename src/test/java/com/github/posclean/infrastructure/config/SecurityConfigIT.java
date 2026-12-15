package com.github.posclean.infrastructure.config;

import com.github.posclean.infrastructure.AbstractPostgresIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityConfigIT extends AbstractPostgresIT {

    /**
     * The one header in the {@code hx-headers} of a control: its name, then its value.
     */
    static final Pattern CSRF_HEADER = Pattern.compile(
            "hx-headers=\"\\{(?:&quot;|')([^&']+)(?:&quot;|')\\s*:\\s*(?:&quot;|')([^&']+)(?:&quot;|')}\"");

    static final Pattern LOGIN_FORM_TOKEN = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"");

    @Autowired
    MockMvc mockMvc;

    @Test
    void welcomePageIsOpenToAnonymousVisitors() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk());
    }

    @Test
    void staticAssetsOfTheWelcomePageAreOpen() throws Exception {
        mockMvc.perform(get("/webjars/bootstrap/css/bootstrap.min.css"))
                .andExpect(status().isOk());
    }

    @Test
    void anyOtherPageSendsAnonymousVisitorsToTheLoginForm() throws Exception {
        mockMvc.perform(get("/anything-else"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void cashierSignsInWithTheRoleOfCashier() throws Exception {
        mockMvc.perform(formLogin().user("cashier").password("cashier"))
                .andExpect(authenticated().withUsername("cashier").withRoles("CASHIER"));
    }

    @Test
    void secondCashierSignsInWithTheRoleOfCashier() throws Exception {
        mockMvc.perform(formLogin().user("cashier2").password("cashier2"))
                .andExpect(authenticated().withUsername("cashier2").withRoles("CASHIER"));
    }

    @Test
    void managerSignsInWithTheRoleOfManager() throws Exception {
        mockMvc.perform(formLogin().user("manager").password("manager"))
                .andExpect(authenticated().withUsername("manager").withRoles("MANAGER"));
    }

    @Test
    void wrongPasswordSignsNobodyIn() throws Exception {
        mockMvc.perform(formLogin().user("cashier").password("not-the-password"))
                .andExpect(unauthenticated());
    }

    /*
        A control of a page which no longer belongs to the session of its browser. The
        filter chain refuses its request before any controller; a request made by htmx is
        told to load the page again, and the answer has nothing to swap.
     */

    @Test
    void htmxRequestWithTokenWhichIsNotTheSessionsIsToldToReloadThePage() throws Exception {
        mockMvc.perform(post("/sales").with(user("cashier-with-old-token").roles("CASHIER"))
                        .with(csrf().useInvalidToken())
                        .header("HX-Request", "true"))
                .andExpect(status().isForbidden())
                .andExpect(header().string("HX-Refresh", "true"))
                .andExpect(content().string(""));
    }

    @Test
    void htmxRequestInSessionWhichHoldsNoTokenIsToldToReloadThePage() throws Exception {
        mockMvc.perform(post("/sales").with(user("cashier-without-token").roles("CASHIER"))
                        .header("HX-Request", "true"))
                .andExpect(status().isForbidden())
                .andExpect(header().string("HX-Refresh", "true"));
    }

    // the session has expired: the reload it is told to make is what leads to the login form
    @Test
    void htmxRequestOfVisitorWhoIsNoLongerSignedInIsToldToReloadThePage() throws Exception {
        mockMvc.perform(post("/sales").header("HX-Request", "true"))
                .andExpect(status().isForbidden())
                .andExpect(header().string("HX-Refresh", "true"));
    }

    @Test
    void requestWhichHtmxDidNotMakeIsRefusedWithoutBeingToldAnything() throws Exception {
        mockMvc.perform(post("/sales").with(user("cashier-posting-plainly").roles("CASHIER"))
                        .with(csrf().useInvalidToken()))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("HX-Refresh"));
    }

    /*
        As it happens in a browser: a tab shows the checkout of one Cashier, another
        Cashier signs in from a second tab, and the control of the first tab is used.
        Signing in gives the session another token, so the one the control carries is
        no longer the session's.
     */
    @Test
    void controlOfPageRenderedBeforeAnotherCashierSignedInIsToldToReloadThePage() throws Exception {
        MockHttpSession session = new MockHttpSession();
        signIn("cashier", session);
        String[] tokenOfFirstTab = csrfHeaderOfTheControlAt("/checkout", session);

        // as long as the session is the same, the control works
        mockMvc.perform(post("/sales").session(session)
                        .header(tokenOfFirstTab[0], tokenOfFirstTab[1])
                        .header("HX-Request", "true"))
                .andExpect(status().isOk());

        signIn("cashier2", session);
        String[] tokenOfSecondTab = csrfHeaderOfTheControlAt("/checkout", session);
        assertThat(tokenOfSecondTab[1]).isNotEqualTo(tokenOfFirstTab[1]);

        mockMvc.perform(post("/sales").session(session)
                        .header(tokenOfFirstTab[0], tokenOfFirstTab[1])
                        .header("HX-Request", "true"))
                .andExpect(status().isForbidden())
                .andExpect(header().string("HX-Refresh", "true"));

        // the reload is a plain request of the page, answered for who is signed in now
        mockMvc.perform(get("/checkout").session(session))
                .andExpect(status().isOk())
                .andExpect(authenticated().withUsername("cashier2"));
    }

    // through the login form, as a browser does: its token first, then the credentials
    private void signIn(String username, MockHttpSession session) throws Exception {
        String loginForm = mockMvc.perform(get("/login").session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Matcher token = LOGIN_FORM_TOKEN.matcher(loginForm);
        assertThat(token.find()).as("a CSRF token in: %s", loginForm).isTrue();

        mockMvc.perform(post("/login").session(session)
                        .param("username", username)
                        .param("password", username)
                        .param("_csrf", token.group(1)))
                .andExpect(status().is3xxRedirection())
                .andExpect(authenticated().withUsername(username));
    }

    // the name and the value of the header which the first control of the page sends
    private String[] csrfHeaderOfTheControlAt(String url, MockHttpSession session) throws Exception {
        String page = mockMvc.perform(get(url).session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Matcher header = CSRF_HEADER.matcher(page);
        assertThat(header.find()).as("a CSRF header in: %s", page).isTrue();
        return new String[]{header.group(1), header.group(2)};
    }

}
