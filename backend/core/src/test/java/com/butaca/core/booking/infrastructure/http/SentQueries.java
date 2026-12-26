package com.butaca.core.booking.infrastructure.http;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;

/** Counts the queries of a request, so that a list or a read never grows with its content. */
final class SentQueries {

    private SentQueries() {}

    interface Request {
        MockHttpServletResponse send() throws Exception;
    }

    /** Spring logs each statement that it sends. Only this thread counts: MockMvc answers in it. */
    static long count(Request request) throws Exception {
        var logger = (Logger) LoggerFactory.getLogger(JdbcTemplate.class);
        var statements = new ListAppender<ILoggingEvent>();
        var level = logger.getLevel();
        statements.start();
        logger.setLevel(Level.DEBUG);
        logger.addAppender(statements);
        try {
            assertThat(request.send().getStatus()).isEqualTo(200);
        } finally {
            logger.detachAppender(statements);
            logger.setLevel(level);
        }
        return statements.list.stream()
                .filter(event ->
                        event.getThreadName().equals(Thread.currentThread().getName()))
                .filter(event -> event.getFormattedMessage().startsWith("Executing prepared SQL statement"))
                .count();
    }
}
