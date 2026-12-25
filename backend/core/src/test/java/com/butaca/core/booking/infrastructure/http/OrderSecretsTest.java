package com.butaca.core.booking.infrastructure.http;

import static com.butaca.core.Accounts.buyer;
import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.core.booking.BookingScenario;
import com.butaca.core.booking.BookingTest;
import com.butaca.core.booking.OrderScenario;
import com.butaca.core.booking.SentMessages;
import com.butaca.core.booking.application.Orders.NewOrder;
import com.butaca.core.booking.application.PaidOrder;
import com.butaca.core.booking.application.StartOrder;
import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.domain.OrderMessage;
import com.butaca.shared.BuyerId;
import com.butaca.shared.OrderId;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

/** Where the payment token and the names can go. The logs of Spring write each request and message at DEBUG. */
@BookingTest
@ExtendWith(OutputCaptureExtension.class)
class OrderSecretsTest {

    private static final String[] VERBOSE = {"com.butaca", "org.springframework"};
    private static final String NAME = "Fictional Attendee";
    private static final String TOKEN = "tok_never_seen";

    @Autowired
    private MockMvc api;

    @Autowired
    private BookingScenario booking;

    @Autowired
    private OrderScenario orders;

    @Autowired
    private SentMessages sent;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private LoggingSystem logging;

    @BeforeEach
    void logMore() {
        for (String logger : VERBOSE) {
            logging.setLogLevel(logger, LogLevel.DEBUG);
        }
    }

    @AfterEach
    void logAsBefore() {
        for (String logger : VERBOSE) {
            logging.setLogLevel(logger, null);
        }
    }

    @Test
    void aWholePurchaseNeverLogsThemAndOnlyPaymentsGetsTheToken(CapturedOutput output) throws Exception {
        var hold = request(booking.create(aShow().generalAdmission(10)), 1);
        var body = """
                {"holdId": "%s", "attendees": [{"name": "%s"}], "paymentToken": "%s"}""".formatted(booking.hold(hold).value(), NAME, TOKEN);
        var key = UUID.randomUUID();

        String answer = send(hold.buyer(), 202, pay(key, body));
        send(hold.buyer(), 422, pay(key, body.replace(NAME, NAME + " Junior")));
        var order = new OrderId(UUID.fromString(
                JsonMapper.shared().readTree(answer).at("/orderId").asString()));
        orders.answer(order, OrderMessage.PAYMENT_AUTHORIZED, OrderMessage.PAYMENT_CAPTURED);
        send(hold.buyer(), 200, get("/api/v1/orders"));

        assertThat(orders.statusOf(order)).isEqualTo("COMPLETED");
        assertThat(sent.of(order, AuthorizePayment.class))
                .singleElement()
                .satisfies(message -> assertThat(message.paymentToken()).isEqualTo(TOKEN));
        assertThat(output.getAll())
                .contains("StartOrderRequest[", "Registering publication of " + AuthorizePayment.class.getName())
                .doesNotContain(TOKEN, NAME);
        assertThat(rowsWith("booking", NAME)).containsExactly("attendee");
        assertThat(rowsWith("booking", TOKEN)).isEmpty();
        assertThat(rowsWith("events", TOKEN)).isEmpty();
    }

    /** Spring describes a rejected request with its rejected values. */
    @Test
    void aRejectedRequestDoesNotLogThemEither(CapturedOutput output) throws Exception {
        var hold = request(booking.create(aShow().generalAdmission(10)), 1);
        var body = """
                {"holdId": "%s", "attendees": [{"name": "%s\\u0000"}], "paymentToken": "%s"}""".formatted(booking.hold(hold).value(), NAME, TOKEN.repeat(20));

        send(hold.buyer(), 422, pay(UUID.randomUUID(), body));

        assertThat(output.getAll()).contains("StartOrderRequest[").doesNotContain(TOKEN, NAME);
    }

    /** The name of each table of the schema, once for each row that has the text. */
    private List<String> rowsWith(String schema, String text) {
        var tables = jdbc.sql("SELECT tablename FROM pg_tables WHERE schemaname = ?")
                .param(schema)
                .query(String.class)
                .list();
        assertThat(tables).isNotEmpty();
        return tables.stream()
                .flatMap(table -> jdbc
                        .sql("SELECT '" + table + "' FROM " + schema + "." + table + " t WHERE strpos(t::text, ?) > 0")
                        .param(text)
                        .query(String.class)
                        .list()
                        .stream())
                .toList();
    }

    @Test
    void noTextFormHasThem() {
        var hold = new HoldId(UUID.randomUUID());
        var buyer = new BuyerId(UUID.randomUUID());
        var names = List.of(NAME);

        assertThat(List.of(
                        new StartOrder.Request(buyer, UUID.randomUUID(), hold, names, TOKEN),
                        new NewOrder(buyer, UUID.randomUUID(), hold, "hash", names, Duration.ofMinutes(2))))
                .allSatisfy(text -> assertThat(text.toString())
                        .contains(hold.value().toString())
                        .doesNotContain(NAME, TOKEN));
        assertThat(new PaidOrder("Example Show", "Example Venue", Instant.EPOCH, "Floor", names, List.of()).toString())
                .contains("Example Show")
                .doesNotContain(NAME);
    }

    private static MockHttpServletRequestBuilder pay(UUID key, String body) {
        return post("/api/v1/orders")
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private String send(BuyerId buyer, int status, MockHttpServletRequestBuilder request) throws Exception {
        var response = api.perform(request.with(buyer(buyer.value().toString())))
                .andReturn()
                .getResponse();
        assertThat(response.getStatus()).isEqualTo(status);
        return response.getContentAsString();
    }
}
