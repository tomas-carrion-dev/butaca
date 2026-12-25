package com.butaca.core.payments;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;

/** The simulator starts with the classpath of core, which has Spring Security, JPA and Modulith. */
@PaymentsTest
class ProviderSimulatorTest {

    @Test
    void answersWithoutAPassword(@Autowired ProviderSimulator simulator) {
        var answer = RestClient.create(simulator.url())
                .get()
                .uri("/v1/ledger?reference=nobody")
                .retrieve()
                .toEntity(String.class);

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(answer.getBody()).contains("\"items\":[]");
    }
}
