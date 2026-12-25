package com.butaca.core.ticketing.infrastructure;

import static com.butaca.core.Accounts.gateStaff;
import static com.butaca.core.ticketing.OrderBuilder.anOrder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.butaca.core.OpenApiSnapshot;
import com.butaca.core.ticketing.TicketingScenario;
import com.butaca.core.ticketing.TicketingTest;
import com.butaca.core.ticketing.application.CheckInResult.Accepted;
import com.butaca.core.ticketing.application.CheckInResult.InvalidCredential;
import com.butaca.core.ticketing.application.CheckInTicket;
import com.butaca.core.ticketing.application.ConfirmedOrder;
import com.butaca.core.ticketing.application.TicketCredential;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;
import org.assertj.core.api.ThrowingConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

/** Invariant 4: only the codes that Ticketing signs let someone enter. */
@TicketingTest
class ForgedCredentialTest {

    private static final String BASE64_URL = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
    private static final String OTHER_KEY = "/".repeat(43) + "=";
    private static final int LONGEST_QR_CONTENT = 7_089;

    private final OpenApiSnapshot snapshot = new OpenApiSnapshot();

    @Autowired
    private MockMvc api;

    @Autowired
    private TicketingScenario scenario;

    @Autowired
    private CheckInTicket checkInTicket;

    @Autowired
    private HmacCredentialSigner signer;

    private ConfirmedOrder order;
    private String code;

    @BeforeEach
    void issueATicket() {
        order = scenario.issue(anOrder().withoutSeats(1));
        code = scenario.codeOf(order);
    }

    /** Every other character in every position: some changes only touch bits that Base64 ignores. */
    @Test
    void rejectsACodeWithAnyCharacterChanged() {
        var accepted = new ArrayList<String>();
        for (int position = 0; position < code.length(); position++) {
            for (char other : (BASE64_URL + ".=+/ é").toCharArray()) {
                String altered = code.substring(0, position) + other + code.substring(position + 1);
                if (!altered.equals(code) && !(scan(altered) instanceof InvalidCredential)) {
                    accepted.add(altered);
                }
            }
        }

        assertThat(accepted).isEmpty();
        assertThat(scan(code)).isInstanceOf(Accepted.class);
    }

    @Test
    void rejectsACodeThatIsNotOurs() throws Exception {
        var ticket = scenario.ticketsOf(order.id()).getFirst();
        var otherSigner = new HmacCredentialSigner(new TicketingProperties(OTHER_KEY));

        assertInvalid(otherSigner.sign(new TicketCredential(ticket, 1)));
        assertInvalid(signer.sign(new TicketCredential(ticket, 2)));
        assertInvalid(code.replace("BT1.", "BT2."));
        assertInvalid(code.substring("BT1.".length()));
        assertInvalid(code.substring(0, code.length() - 1));
        assertInvalid(code.substring(0, code.lastIndexOf('.')));
        assertInvalid(code + "A");
        assertInvalid(code + "=");
        assertInvalid(code + " ");
        assertInvalid(" " + code);
        assertThat(scan(code)).isInstanceOf(Accepted.class);
    }

    @Test
    void rejectsAnyOtherText() throws Exception {
        long seed = new Random().nextLong();
        var random = new Random(seed);
        var texts = new ArrayList<>(List.of(
                "x",
                "BT1..",
                ".".repeat(75),
                "=".repeat(75),
                "BT1." + "=".repeat(71),
                "BT1." + "A".repeat(26) + "=" + "." + "A".repeat(43),
                "\u0000".repeat(75),
                "BT1." + "ñ".repeat(71),
                "https://example.com/tickets/1",
                "1".repeat(LONGEST_QR_CONTENT)));
        for (int text = 0; text < 100; text++) {
            int length = text % 2 == 0 ? 75 : 1 + random.nextInt(LONGEST_QR_CONTENT);
            // From '!', because a blank text is an invalid request
            texts.add(random.ints(length, '!', Character.MIN_SURROGATE)
                    .mapToObj(Character::toString)
                    .collect(Collectors.joining()));
        }

        ThrowingConsumer<String> isInvalid = this::assertInvalid;
        assertThat(texts).as("Seed " + seed).allSatisfy(isInvalid);
    }

    private Object scan(String content) {
        return checkInTicket.checkIn(content, order.show().id(), UUID.randomUUID());
    }

    private void assertInvalid(String content) throws Exception {
        var body = Map.of("showId", order.show().id().value(), "deviceId", UUID.randomUUID(), "credential", content);
        var response = api.perform(post("/api/v1/check-ins")
                        .with(gateStaff(UUID.randomUUID().toString()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JsonMapper.shared().writeValueAsBytes(body)))
                .andReturn()
                .getResponse();

        assertThat(response.getStatus()).as(content).isEqualTo(422);
        snapshot.assertDescribesProblem(
                "CredentialInvalidProblem", JsonMapper.shared().readTree(response.getContentAsString()));
    }
}
