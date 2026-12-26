package com.butaca.provider.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PaymentTokenTest {

    @ParameterizedTest
    @CsvSource({
        "tok_authorize_decline, AUTHORIZE, DECLINE",
        "tok_capture_slow, CAPTURE, SLOW",
        "tok_void_late, VOID, LATE",
        "tok_refund_lose_answer, REFUND, LOSE_ANSWER",
        "tok_capture_lose_request, CAPTURE, LOSE_REQUEST"
    })
    void changesOnlyItsOperation(String value, OperationType special, Behaviour behaviour) {
        var token = new PaymentToken(value);

        assertThat(token.isKnown()).isTrue();
        assertThat(OperationType.values())
                .allSatisfy(type ->
                        assertThat(token.behaviourOf(type)).isEqualTo(type == special ? behaviour : Behaviour.APPROVE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"tok_ok", "tok_capture_approve", "tok_capture", "TOK_OK", ""})
    void onlyTheDocumentedNamesAreKnown(String value) {
        assertThat(new PaymentToken(value).isKnown()).isEqualTo(value.equals("tok_ok"));
    }
}
