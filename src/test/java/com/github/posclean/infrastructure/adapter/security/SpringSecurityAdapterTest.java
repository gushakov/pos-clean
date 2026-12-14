package com.github.posclean.infrastructure.adapter.security;

import com.github.posclean.core.model.sale.Sale;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.model.user.UserId;
import com.github.posclean.core.port.security.AuthenticationRequiredError;
import com.github.posclean.core.port.security.InsufficientPrivilegesError;
import com.github.posclean.core.port.security.SaleBelongsToAnotherCashierError;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.*;

class SpringSecurityAdapterTest {

    SpringSecurityAdapter adapter = new SpringSecurityAdapter();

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

    private void authenticated(String username, String authority) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(username, null,
                        AuthorityUtils.createAuthorityList(authority)));
    }

}
