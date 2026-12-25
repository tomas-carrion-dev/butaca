package com.butaca.provider;

import static com.butaca.provider.PaymentScenario.newReference;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RestartTest {

    private static final Duration IMPATIENT = Duration.ofMillis(500);

    private final UUID authorizeKey = UUID.randomUUID();
    private final UUID captureKey = UUID.randomUUID();
    private final UUID lostKey = UUID.randomUUID();
    private final UUID lateKey = UUID.randomUUID();
    private final String reference = newReference();

    @Test
    void remembersTheLedgerTheKeysAndWhatWasLost() throws Exception {
        try (var database = Simulator.startDatabase()) {
            ProviderClient.Answer authorized;
            ProviderClient.Answer captured;
            try (var application = Simulator.start(database, "--provider-simulator.late-processing=10s")) {
                var client = Simulator.client(application);
                authorized = client.authorize(authorizeKey, reference, "tok_capture_lose_answer");
                assertGetsNoAnswer(client, sender -> captureWith(sender, authorized));
                assertGetsNoAnswer(client, this::losesTheRequest);
                assertGetsNoAnswer(client, this::isLate);
                captured = client.find(captureKey);
            }

            try (var application = Simulator.start(database)) {
                var client = Simulator.client(application);
                assertThat(client.movements(reference)).containsExactly("HOLD", "CHARGE");
                assertThat(client.find(authorizeKey)).isEqualTo(authorized);
                assertThat(captured.result()).isEqualTo("APPROVED");
                assertThat(client.find(captureKey)).isEqualTo(captured);

                assertThat(captureWith(client, authorized)).isEqualTo(captured);
                assertThat(client.movements(reference)).containsExactly("HOLD", "CHARGE");
                // Neither was processed, and each key already lost its first request
                assertThat(client.find(lostKey).status()).isEqualTo(404);
                assertThat(client.find(lateKey).status()).isEqualTo(404);
                assertThat(losesTheRequest(client).result()).isEqualTo("APPROVED");
                assertThat(isLate(client).result()).isEqualTo("APPROVED");
            }
        }
    }

    private static void assertGetsNoAnswer(ProviderClient client, ProviderClient.Request request) throws Exception {
        assertThat(client.withTimeout(IMPATIENT).getsNoAnswer(request)).isTrue();
    }

    private ProviderClient.Answer captureWith(ProviderClient client, ProviderClient.Answer authorized)
            throws Exception {
        return client.followUp("capture", captureKey, authorized.authorizationId());
    }

    private ProviderClient.Answer losesTheRequest(ProviderClient client) throws Exception {
        return client.authorize(lostKey, "lost-" + reference, "tok_authorize_lose_request");
    }

    private ProviderClient.Answer isLate(ProviderClient client) throws Exception {
        return client.authorize(lateKey, "late-" + reference, "tok_authorize_late");
    }
}
