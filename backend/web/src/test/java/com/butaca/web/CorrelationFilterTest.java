package com.butaca.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@InventedServiceTest
class CorrelationFilterTest {

    private static final String HEADER = "X-Correlation-Id";

    @Autowired
    private MockMvc api;

    @Test
    void eachAnswerHasTheIdOfItsLogs() throws Exception {
        var first = send(get("/books"));
        var second = send(get("/books"));

        assertThat(first.getContentAsString()).isEqualTo(idOf(first).toString());
        assertThat(idOf(second)).isNotEqualTo(idOf(first));
        assertThat(MDC.get("correlationId")).isNull();
    }

    @Test
    void aRejectedRequestHasAnId() throws Exception {
        var response = send(get("/loans"));

        assertThat(response.getStatus()).isEqualTo(401);
        idOf(response);
    }

    @Test
    void theIdOfTheClientIsIgnored() throws Exception {
        var chosen = UUID.randomUUID();

        assertThat(idOf(send(get("/books").header(HEADER, chosen)))).isNotEqualTo(chosen);
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        return api.perform(request).andReturn().getResponse();
    }

    private static UUID idOf(MockHttpServletResponse response) {
        assertThat(response.getHeaders(HEADER)).hasSize(1);
        return UUID.fromString(response.getHeader(HEADER));
    }
}
