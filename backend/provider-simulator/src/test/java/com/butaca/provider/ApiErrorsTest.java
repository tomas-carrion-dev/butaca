package com.butaca.provider;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ApiErrorsTest {

    private final ProviderClient client = Simulator.client(Simulator.shared());
    private final UUID key = UUID.randomUUID();

    @ParameterizedTest
    @ValueSource(strings = {"capture", "void", "refund"})
    void anUnknownAuthorizationIsNotFound(String operation) throws Exception {
        var answer = client.followUp(operation, key, UUID.randomUUID());

        assertThat(answer.status()).isEqualTo(404);
        assertThat(answer.problem()).isEqualTo("/problems/authorization-not-found");
        assertThat(client.find(key).problem()).isEqualTo("/problems/operation-not-found");
    }

    @ParameterizedTest
    @ValueSource(strings = {"not json", "{}", """
                {"reference": "with space", "amountMinorUnits": 1, "currency": "ARS", "paymentToken": "tok_ok"}""", """
                {"reference": "r", "amountMinorUnits": 0, "currency": "ARS", "paymentToken": "tok_ok"}""", """
                {"reference": "r", "amountMinorUnits": 10.5, "currency": "ARS", "paymentToken": "tok_ok"}""", """
                {"reference": "r", "amountMinorUnits": 1, "currency": "ars", "paymentToken": "tok_ok"}""", """
                {"reference": "r", "amountMinorUnits": 1, "currency": "ARS", "paymentToken": ""}""", """
                {"reference": "r", "amountMinorUnits": 1, "currency": "ARS"}"""})
    void anInvalidAuthorizationIsRejected(String json) throws Exception {
        assertThat(client.authorizeWith(key, json).status()).isEqualTo(400);
        assertThat(client.find(key).status()).isEqualTo(404);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "?reference=r&limit=0", "?reference=r&limit=101", "?reference=r&cursor=x"})
    void anInvalidLedgerPageIsRejected(String query) throws Exception {
        assertThat(client.get("/v1/ledger" + query).status()).isEqualTo(400);
    }

    /** PostgreSQL rejects the zero character, which no validation expects here. */
    @Test
    void anUnexpectedErrorSaysNothingAboutItsCause() throws Exception {
        var answer = client.get("/v1/ledger?reference=%00");

        assertThat(answer.status()).isEqualTo(500);
        assertThat(answer.body().toString()).doesNotContain("SQL", "0x00", "Exception");
    }
}
