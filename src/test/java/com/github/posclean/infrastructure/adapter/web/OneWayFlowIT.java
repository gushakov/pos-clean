package com.github.posclean.infrastructure.adapter.web;

import com.github.posclean.infrastructure.AbstractPostgresIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.view.FragmentsRendering;

import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * The response of a request is written on the way down — Controller → Use Case →
 * Presenter → view — and never on the way back up through the {@code DispatcherServlet}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser
class OneWayFlowIT extends AbstractPostgresIT {

    @Autowired
    MockMvc mockMvc;

    @Test
    void useCaseOutcomeIsRenderedByItsPresenter() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("POS with Clean DDD")))
                .andExpect(content().string(containsString("/css/bootstrap.min.css")));
    }

    @Test
    void modelReachesTheTemplate() throws Exception {
        mockMvc.perform(get("/test/model"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Hello, Cashier")));
    }

    @Test
    void severalFragmentsAndHeadersGoOutInOneResponse() throws Exception {
        mockMvc.perform(get("/test/fragments"))
                .andExpect(status().isOk())
                .andExpect(header().string("HX-Trigger", "sale-updated"))
                .andExpect(content().string(containsString("Hello, Cashier")))
                .andExpect(content().string(containsString("Hello, Manager")));
    }

    @Test
    void secondPresentationIsIgnored() throws Exception {
        mockMvc.perform(get("/test/twice"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Hello, Cashier")))
                .andExpect(content().string(not(containsString("Hello, Manager"))));
    }

    @Test
    void templateWhichFailsIsReplacedByTheErrorView() throws Exception {
        mockMvc.perform(get("/test/broken"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(containsString("Something went wrong")))
                .andExpect(content().string(not(containsString("BEFORE THE FAILURE"))));
    }

    @Test
    void catchAllErrorIsRenderedWithoutItsDetails() throws Exception {
        mockMvc.perform(get("/test/error"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(containsString("Something went wrong")))
                .andExpect(content().string(not(containsString("secret detail"))));
    }

    @TestConfiguration
    static class Config {

        @Bean
        RendererProbeController rendererProbeController(ViewRenderer renderer) {
            return new RendererProbeController(renderer);
        }

    }

    /**
     * Drives the renderer directly, where a presenter would: the cases below have no use
     * case to produce them yet.
     */
    @WebController
    static class RendererProbeController {

        private final ViewRenderer renderer;

        RendererProbeController(ViewRenderer renderer) {
            this.renderer = renderer;
        }

        @GetMapping("/test/model")
        public void model() {
            renderer.render("test/hello", Map.of("name", "Cashier"));
        }

        @GetMapping("/test/fragments")
        public void fragments() {
            renderer.render(FragmentsRendering
                    .fragment("test/hello", Map.of("name", "Cashier"))
                    .fragment("test/hello", Map.of("name", "Manager"))
                    .header("HX-Trigger", "sale-updated")
                    .status(HttpStatus.OK)
                    .build());
        }

        @GetMapping("/test/twice")
        public void twice() {
            renderer.render("test/hello", Map.of("name", "Cashier"));
            renderer.render("test/hello", Map.of("name", "Manager"));
        }

        @GetMapping("/test/broken")
        public void broken() {
            renderer.render("test/broken");
        }

        @GetMapping("/test/error")
        public void error() {
            renderer.renderError(new IllegalStateException("secret detail"));
        }

    }

}
