package com.github.posclean.infrastructure.adapter.security;

import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.model.user.UserId;
import com.github.posclean.core.port.security.AuthenticationRequiredError;
import com.github.posclean.core.port.security.InsufficientPrivilegesError;
import com.github.posclean.core.port.security.OverrideCodeNotAcceptedError;
import com.github.posclean.core.port.security.SaleBelongsToAnotherCashierError;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class SpringSecurityAdapterTest {

    SpringSecurityAdapter adapter = new SpringSecurityAdapter(
            new ManagerOverrideCodes(Map.of("4711", "manager")));

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void cashierIsRecognisedByRoleAndIdentifiedByUsername() {
        authenticated("cashier", "ROLE_CASHIER");

        assertThat(adapter.userUniqueId()).isEqualTo(new UserId("cashier"));
        assertThat(adapter.hasRole("CASHIER")).isTrue();
        assertThatCode(adapter::assertThatUserIsCashier).doesNotThrowAnyException();
    }

    @Test
    void managerIsNotCashier() {
        authenticated("manager", "ROLE_MANAGER");

        assertThat(adapter.hasRole("CASHIER")).isFalse();
        assertThatThrownBy(adapter::assertThatUserIsCashier)
                .isInstanceOfSatisfying(InsufficientPrivilegesError.class,
                        error -> assertThat(error.isUserAuthenticated()).isTrue());
    }

    @Test
    void cashierIsCashierOfTheSaleTheyStartedAndOfNoOther() {
        authenticated("cashier", "ROLE_CASHIER");
        Sale ownSale = Sale.builder().id(new SaleId("7K3QWD")).cashierId(new UserId("cashier")).build();
        Sale saleOfAnotherCashier = Sale.builder().id(new SaleId("B9XM2P")).cashierId(new UserId("another")).build();

        assertThatCode(() -> adapter.assertThatUserIsCashierOfSale(ownSale)).doesNotThrowAnyException();
        assertThatThrownBy(() -> adapter.assertThatUserIsCashierOfSale(saleOfAnotherCashier))
                .isInstanceOfSatisfying(SaleBelongsToAnotherCashierError.class,
                        error -> assertThat(error.isUserAuthenticated()).isTrue());
    }

    @Test
    void withoutAuthenticationEveryQuestionIsRefused() {
        assertThatThrownBy(adapter::userUniqueId).isInstanceOf(AuthenticationRequiredError.class);
        assertThatThrownBy(() -> adapter.hasRole("CASHIER")).isInstanceOf(AuthenticationRequiredError.class);
        assertThatThrownBy(adapter::assertThatUserIsCashier)
                .isInstanceOfSatisfying(AuthenticationRequiredError.class,
                        error -> assertThat(error.isUserAuthenticated()).isFalse());
    }

    @Test
    void anonymousVisitorIsNotAuthenticated() {
        Authentication anonymous = new AnonymousAuthenticationToken("key", "anonymousUser",
                AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"));
        SecurityContextHolder.getContext().setAuthentication(anonymous);

        assertThatThrownBy(adapter::userUniqueId).isInstanceOf(AuthenticationRequiredError.class);
    }

    /*
        A Manager at the register of a Cashier: known by the override code, whoever the
        user of the session is, and without becoming that user.
     */

    @Test
    void managerIsKnownByTheirOverrideCodeWhileTheCashierStaysTheUserOfTheSession() {
        authenticated("cashier", "ROLE_CASHIER");

        assertThat(adapter.findManagerByOverrideCode("4711")).contains(new UserId("manager"));
        assertThat(adapter.assertThatOverrideCodeIsOfManager("4711")).isEqualTo(new UserId("manager"));

        assertThat(adapter.userUniqueId()).isEqualTo(new UserId("cashier"));
        assertThat(adapter.hasRole("CASHIER")).isTrue();
        assertThat(adapter.hasRole("MANAGER")).isFalse();
    }

    @Test
    void whatIsTheCodeOfNoManagerIsNotAccepted() {
        authenticated("cashier", "ROLE_CASHIER");

        for (String code : new String[]{null, "", "  ", "0000", "47 11", "manager", " 4711"}) {
            assertThat(adapter.findManagerByOverrideCode(code))
                    .as("code given as <%s>", code)
                    .isEmpty();
            assertThatThrownBy(() -> adapter.assertThatOverrideCodeIsOfManager(code))
                    .as("code given as <%s>", code)
                    .isInstanceOfSatisfying(OverrideCodeNotAcceptedError.class, error -> {
                        assertThat(error.isUserAuthenticated()).isTrue();
                        // the refusal does not repeat what was typed
                        if (code != null && !code.isBlank()) {
                            assertThat(error.getMessage()).doesNotContain(code.strip());
                        }
                    });
        }
    }

    private void authenticated(String username, String authority) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(username, null,
                        AuthorityUtils.createAuthorityList(authority)));
    }

}
