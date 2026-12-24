package com.butaca.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.file.Files;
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
@AutoConfigureMockMvc
@Import(OpenApiConfiguration.class)
class OpenApiSnapshotTest {

    /** To accept a change of the API, run this test with {@code -Dopenapi.update=true}. */
    @Test
    void theSnapshotMatchesTheCode(@Autowired MockMvc api) throws Exception {
        String generated = generate(api);
        if (Boolean.getBoolean("openapi.update")) {
            Files.writeString(OpenApiSnapshot.FILE, generated);
        }

        assertThat(OpenApiSnapshot.FILE)
                .as("The API changed. If it is on purpose, update the snapshot as AGENTS.md explains")
                .hasContent(generated);
    }

    private static String generate(MockMvc api) throws Exception {
        var response = api.perform(get("/v3/api-docs")).andReturn().getResponse();
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        // The printer uses the line endings of the system
        return response.getContentAsString().replace("\r\n", "\n") + "\n";
    }
}
