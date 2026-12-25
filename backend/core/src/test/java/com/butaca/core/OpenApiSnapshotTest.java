package com.butaca.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.file.Files;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
        properties = {
            "springdoc.default-produces-media-type=application/json",
            "springdoc.writer-with-default-pretty-printer=true",
            "springdoc.writer-with-order-by-keys=true"
        })
// The application never publishes the description, so its permissions deny it
@AutoConfigureMockMvc(addFilters = false)
@Import({OpenApiConfiguration.class, PostgresTestConfiguration.class})
class OpenApiSnapshotTest {

    private String generated = "";

    /** To accept a change of the API, run this test with {@code -Dopenapi.update=true}. */
    @BeforeEach
    void generateTheDescription(@Autowired MockMvc api) throws Exception {
        generated = generate(api);
        if (Boolean.getBoolean("openapi.update")) {
            Files.writeString(OpenApiSnapshot.FILE, generated);
        }
    }

    @Test
    void theSnapshotMatchesTheCode() {
        assertThat(OpenApiSnapshot.FILE)
                .as("The API changed. If it is on purpose, update the snapshot as AGENTS.md explains")
                .hasContent(generated);
    }

    /** The endpoints of stage 1 in docs/architecture/contracts.md. */
    @Test
    void theSnapshotCoversStage1() {
        assertThat(new OpenApiSnapshot().operations())
                .containsExactlyInAnyOrder(
                        "GET /shows 200",
                        "GET /shows/{showId} 200",
                        "POST /shows 201",
                        "PUT /shows/{showId}/sales-policy 204",
                        "POST /shows/{showId}/publication 204",
                        "GET /shows/{showId}/availability 200",
                        "GET /shows/{showId}/allowance 200",
                        "POST /holds 201",
                        "GET /holds/{holdId} 200",
                        "DELETE /holds/{holdId} 204",
                        "POST /orders 202",
                        "GET /orders/{orderId} 200",
                        "GET /orders 200",
                        "GET /tickets 200",
                        "GET /tickets/{ticketId}/credential 200",
                        "POST /check-ins 201");
    }

    private static String generate(MockMvc api) throws Exception {
        var response = api.perform(get("/v3/api-docs")).andReturn().getResponse();
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        // The printer uses the line endings of the system
        return response.getContentAsString().replace("\r\n", "\n") + "\n";
    }
}
