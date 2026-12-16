package com.github.posclean.infrastructure.adapter.web;

import com.github.posclean.infrastructure.AbstractPostgresIT;
import lombok.Value;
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

    /*
        What a template is handed, and what a mistyped name costs. A template tests the
        flags of a typed view model: these three cases are why the model is an object
        and not loose entries of the map.
     */

    @Test
    void flagOfTypedViewReachesTheTemplate() throws Exception {
        mockMvc.perform(get("/test/view"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("SHOWN BY THE VIEW")))
                .andExpect(content().string(not(containsString("HIDDEN BY THE VIEW"))));
    }

    // a name which is in no model is not an error: what depends on it is left out,
    // and nothing says so
    @Test
    void variableWhichNoModelHoldsIsSilentlyFalse() throws Exception {
        mockMvc.perform(get("/test/unknown-variable"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("RENDERED ALL THE SAME")))
                .andExpect(content().string(not(containsString("SHOWN FOR A VARIABLE NOBODY SET"))));
    }

    // a name which the view does not have fails the rendering, so a mistyped flag
    // cannot make a control disappear quietly
    @Test
    void propertyWhichTheViewDoesNotHaveFailsTheRendering() throws Exception {
        mockMvc.perform(get("/test/unknown-property"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(containsString("Something went wrong")))
                .andExpect(content().string(not(containsString("BEFORE THE UNKNOWN PROPERTY"))));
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

        @GetMapping("/test/view")
        public void view() {
            renderer.render("test/view", Map.of("view", new ProbeView(true, false)));
        }

        @GetMapping("/test/unknown-variable")
        public void unknownVariable() {
            renderer.render("test/unknown-variable", Map.of());
        }

        @GetMapping("/test/unknown-property")
        public void unknownProperty() {
            renderer.render("test/unknown-property", Map.of("view", new ProbeView(true, false)));
        }

    }

    /**
     * A view model as a presenter builds one: a typed object whose flags a template
     * tests, and nothing else.
     */
    @Value
    public static class ProbeView {

        boolean shown;
        boolean hidden;

    }

}
