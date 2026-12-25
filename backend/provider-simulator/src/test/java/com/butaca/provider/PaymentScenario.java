package com.butaca.provider;

import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.provider.ProviderClient.Answer;
import com.butaca.provider.ProviderClient.Request;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A payment taken to the point where one operation can be tried.
 *
 * @param operation authorize, or the last part of the path of the others
 * @param authorization unused for authorize, which creates its own
 * @param before the movements it already has
 */
record PaymentScenario(String operation, String reference, String token, UUID authorization, List<String> before) {

    static final String[] OPERATIONS = {"authorize", "capture", "void", "refund"};

    static PaymentScenario readyTo(String operation, String token, ProviderClient client) throws Exception {
        String reference = newReference();
        if (operation.equals("authorize")) {
            return new PaymentScenario(operation, reference, token, UUID.randomUUID(), List.of());
        }
        var authorized = client.authorize(UUID.randomUUID(), reference, token);
        assertThat(authorized.result()).isEqualTo("APPROVED");
        List<String> before = new ArrayList<>(List.of("HOLD"));
        if (operation.equals("refund")) {
            assertThat(client.followUp("capture", UUID.randomUUID(), authorized.authorizationId())
                            .result())
                    .isEqualTo("APPROVED");
            before.add("CHARGE");
        }
        return new PaymentScenario(operation, reference, token, authorized.authorizationId(), List.copyOf(before));
    }

    static String newReference() {
        return "order-" + UUID.randomUUID();
    }

    Answer send(ProviderClient client, UUID key) throws Exception {
        return operation.equals("authorize")
                ? client.authorize(key, reference, token)
                : client.followUp(operation, key, authorization);
    }

    Request with(UUID key) {
        return client -> send(client, key);
    }

    /** The movements once the operation is approved. */
    List<String> after() {
        List<String> movements = new ArrayList<>(before);
        movements.add(
                switch (operation) {
                    case "authorize" -> "HOLD";
                    case "capture" -> "CHARGE";
                    case "void" -> "RELEASE";
                    default -> "REFUND";
                });
        return movements;
    }
}
