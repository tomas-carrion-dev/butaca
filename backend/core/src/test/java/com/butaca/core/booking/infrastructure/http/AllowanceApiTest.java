package com.butaca.core.booking.infrastructure.http;

import static com.butaca.core.Accounts.buyer;
import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.butaca.core.OpenApiSnapshot;
import com.butaca.core.booking.BookingScenario;
import com.butaca.core.booking.BookingTest;
import com.butaca.core.booking.application.ChangeSalesPolicy;
import com.butaca.core.booking.domain.SalesPolicy;
import com.butaca.shared.BuyerId;
import com.butaca.shared.ShowId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Each answer of the allowance endpoint, compared with the snapshot. */
@BookingTest
class AllowanceApiTest {

    private final OpenApiSnapshot snapshot = new OpenApiSnapshot();
    private final BuyerId buyer = new BuyerId(UUID.randomUUID());

    @Autowired
    private MockMvc api;

    @Autowired
    private BookingScenario scenario;

    @Autowired
    private ChangeSalesPolicy changeSalesPolicy;

    @Test
    void aBuyerWithoutTicketsCanGetTheWholeLimit() throws Exception {
        var show = scenario.create(aShow().generalAdmission(10).maxTicketsPerBuyer(4));
        scenario.hold(request(show, 3));

        assertAllowance(show.id(), 4, 4);
    }

    @Test
    void theTicketsOfTheBuyerNoLongerRemain() throws Exception {
        var show = scenario.create(aShow().generalAdmission(10).maxTicketsPerBuyer(4));
        scenario.hold(request(buyer, show, 3));

        assertAllowance(show.id(), 4, 1);
    }

    @Test
    void doesNotFindAnUnknownShow() throws Exception {
        assertNotFound(new ShowId(UUID.randomUUID()));
    }

    @Test
    void doesNotFindAShowWhenOnlyItsPolicyArrived() throws Exception {
        var show = new ShowId(UUID.randomUUID());
        changeSalesPolicy.change(show, new SalesPolicy(2, Instant.now(), 4));

        assertNotFound(show);
    }

    private void assertAllowance(ShowId show, int limit, int remaining) throws Exception {
        var allowance = allowance(show, 200);
        snapshot.assertDescribes("AllowanceDetails", allowance);
        assertThat(allowance.at("/maxTicketsPerBuyer").asInt()).isEqualTo(limit);
        assertThat(allowance.at("/remaining").asInt()).isEqualTo(remaining);
    }

    private void assertNotFound(ShowId show) throws Exception {
        snapshot.assertDescribes("ProblemDetail", allowance(show, 404));
    }

    private JsonNode allowance(ShowId show, int status) throws Exception {
        var response = api.perform(get("/api/v1/shows/" + show.value() + "/allowance")
                        .with(buyer(buyer.value().toString())))
                .andReturn()
                .getResponse();
        assertThat(response.getStatus()).isEqualTo(status);
        return JsonMapper.shared().readTree(response.getContentAsString());
    }
}
