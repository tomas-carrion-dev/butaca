package com.butaca.provider.infrastructure.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

class ProviderErrorHandlerTest {

    @Test
    void anUnexpectedErrorSaysNothingAboutItsCause() throws Exception {
        var api = MockMvcBuilders.standaloneSetup(new FailingController())
                .setControllerAdvice(new ProviderErrorHandler())
                .build();

        var response = api.perform(get("/failure")).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
        assertThat(response.getContentAsString()).doesNotContain("internal detail");
    }

    @RestController
    static class FailingController {

        @GetMapping("/failure")
        void fail() {
            throw new IllegalStateException("internal detail");
        }
    }
}
