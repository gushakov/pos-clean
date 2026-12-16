package com.github.posclean.infrastructure.config;

import com.github.posclean.core.port.security.SecurityOperationsOutputPort;
import com.github.posclean.infrastructure.adapter.security.ManagerOverrideCodes;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

import java.util.Map;

@Configuration
public class SecurityConfig {

    static final String ROLE_MANAGER = "MANAGER";

    static final String MANAGER_USERNAME = "manager";
    static final String MANAGER_OVERRIDE_CODE = "4711";

    /**
     * The welcome page and the static assets it needs are open to everyone; anything
     * else requires an authenticated user, who is sent to the login form.
     *
     * <p>Only authentication is decided here. Which actor may perform an interaction is
     * asserted by the use case.
     *
     * <p>A request the chain refuses never reaches a use case. The one refusal a Cashier
     * meets in ordinary use is that of a control whose CSRF token is no longer the
     * session's: see {@link StalePageAccessDeniedHandler}. The CSRF filter takes its
     * handler from the exception handling configured here.
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/", "/webjars/**").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .accessDeniedHandler(new StalePageAccessDeniedHandler()))
                .formLogin(Customizer.withDefaults());
        return http.build();
    }

    /**
     * The users of the demo: two Cashiers, so that a sale started by one can be asked for
     * by the other, and one Manager. The passwords are those of a demo which keeps its
     * users in memory, not secrets: each user's password is its name.
     */
    @Bean
    public UserDetailsService userDetailsService() {
        UserDetails cashier = User.withUsername("cashier")
                .password("{noop}cashier")
                .roles(SecurityOperationsOutputPort.ROLE_CASHIER)
                .build();
        UserDetails secondCashier = User.withUsername("cashier2")
                .password("{noop}cashier2")
                .roles(SecurityOperationsOutputPort.ROLE_CASHIER)
                .build();
        UserDetails manager = User.withUsername(MANAGER_USERNAME)
                .password("{noop}manager")
                .roles(ROLE_MANAGER)
                .build();
        return new InMemoryUserDetailsManager(cashier, secondCashier, manager);
    }

    /**
     * The code with which the Manager authorizes an override at the register of a
     * Cashier, without signing in there. Like the passwords above, it is the code of a
     * demo and not a secret.
     */
    @Bean
    public ManagerOverrideCodes managerOverrideCodes() {
        return new ManagerOverrideCodes(Map.of(MANAGER_OVERRIDE_CODE, MANAGER_USERNAME));
    }

}
