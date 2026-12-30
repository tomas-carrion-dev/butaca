package com.butaca.core.catalog;

import static com.butaca.core.Accounts.organizer;
import static com.butaca.core.programs.ButacaModule.BOOKING;
import static com.butaca.core.programs.ButacaModule.CATALOG;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.butaca.core.programs.ModuleDatabases;
import java.time.Instant;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Sends the requests of an organizer and reads what they left in the database. */
@TestComponent
public class CatalogScenario {

    public static final UUID ORGANIZER = UUID.fromString("9c2d1b7a-3e4f-4a86-8b1e-2d7c9e5f7a02");

    private final MockMvc api;
    private final ModuleDatabases databases;

    CatalogScenario(MockMvc api, ModuleDatabases databases) {
        this.api = api;
        this.databases = databases;
    }

    public UUID draft(ShowJson show) throws Exception {
        var response = create(show.build());
        assertThat(response.getStatus()).isEqualTo(201);
        return UUID.fromString(json(response).at("/showId").asString());
    }

    public UUID published(ShowJson show) throws Exception {
        var id = draft(show);
        assertThat(publish(id, ORGANIZER).getStatus()).isEqualTo(204);
        return id;
    }

    public MockHttpServletResponse create(String show) throws Exception {
        return send(post("/api/v1/shows")
                .with(organizer(ORGANIZER.toString()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(show));
    }

    public MockHttpServletResponse publish(UUID show, UUID organizer) throws Exception {
        return send(post("/api/v1/shows/" + show + "/publication").with(organizer(organizer.toString())));
    }

    public MockHttpServletResponse changePolicy(UUID show, UUID organizer, Instant salesOpenAt, int limit)
            throws Exception {
        return send(put("/api/v1/shows/" + show + "/sales-policy")
                .with(organizer(organizer.toString()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"salesOpenAt": "%s", "maxTicketsPerBuyer": %d}""".formatted(salesOpenAt, limit)));
    }

    public MockHttpServletResponse open(UUID show) throws Exception {
        return send(get("/api/v1/shows/" + show));
    }

    public MockHttpServletResponse availability(UUID show) throws Exception {
        return send(get("/api/v1/shows/" + show + "/availability"));
    }

    public MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        return api.perform(request).andReturn().getResponse();
    }

    public static JsonNode json(MockHttpServletResponse response) throws Exception {
        return JsonMapper.shared().readTree(response.getContentAsString());
    }

    /** What Catalog or Booking saved of a policy. */
    public record SavedPolicy(long version, int maxTicketsPerBuyer) {}

    public SavedPolicy policyInCatalog(UUID show) {
        return databases
                .of(CATALOG)
                .sql("SELECT policy_version AS version, max_tickets_per_buyer FROM catalog.show WHERE id = ?")
                .param(show)
                .query(SavedPolicy.class)
                .single();
    }

    public SavedPolicy policyInBooking(UUID show) {
        return databases
                .of(BOOKING)
                .sql("SELECT version, max_tickets_per_buyer FROM booking.sales_policy WHERE show_id = ?")
                .param(show)
                .query(SavedPolicy.class)
                .single();
    }

    public boolean isPublished(UUID show) {
        return databases
                .of(CATALOG)
                .sql("SELECT published_at IS NOT NULL FROM catalog.show WHERE id = ?")
                .param(show)
                .query(Boolean.class)
                .single();
    }

    public void startNow(UUID show) {
        databases
                .of(CATALOG)
                .sql("UPDATE catalog.show SET starts_at = now() WHERE id = ?")
                .param(show)
                .update();
    }
}
