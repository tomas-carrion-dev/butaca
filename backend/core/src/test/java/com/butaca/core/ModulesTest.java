package com.butaca.core;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModulesTest {

    private final ApplicationModules modules = ApplicationModules.of(ButacaApplication.class);

    @Test
    void hasTheModulesOfTheContextMap() {
        assertThat(modules.stream().map(module -> module.getIdentifier().toString()))
                .containsExactlyInAnyOrder("catalog", "booking", "payments", "ticketing");
    }

    @Test
    void modulesRespectTheirBoundaries() {
        modules.verify();
    }
}
