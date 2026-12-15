package com.github.posclean.infrastructure.config;

import com.github.posclean.infrastructure.AbstractPostgresIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityConfigIT extends AbstractPostgresIT {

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

}
