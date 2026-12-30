package com.butaca.core.programs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;

/** What happens to whoever waits for a program that does not come back. */
class ProgramTest {

    private final List<ConfigurableApplicationContext> started = new ArrayList<>();

    private ConfigurableApplicationContext start() {
        var application = new GenericApplicationContext();
        application.refresh();
        started.add(application);
        return application;
    }

    @Test
    void aStartThatFailsIsNotWaitedFor() {
        var program = new Program(this::start);
        program.stop();

        assertThatThrownBy(() -> program.startAgain(_ -> {
                    throw new IllegalStateException("Fails on purpose");
                }))
                .hasMessage("Fails on purpose");

        assertThatThrownBy(program::application).hasRootCauseMessage("Fails on purpose");
        assertThat(started).noneMatch(ConfigurableApplicationContext::isActive);
    }

    @Test
    void nothingStaysOpenAfterAProgramIsClosed() {
        var program = new Program(this::start);
        program.stop();
        program.close();

        assertThatThrownBy(program::startAgain).isInstanceOf(IllegalStateException.class);

        assertThat(started).hasSize(2).noneMatch(ConfigurableApplicationContext::isActive);
    }
}
