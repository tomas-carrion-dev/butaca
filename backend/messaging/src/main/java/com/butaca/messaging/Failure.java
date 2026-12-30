package com.butaca.messaging;

import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.sql.SQLException;
import java.sql.SQLRecoverableException;
import java.sql.SQLTransientException;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.kafka.listener.ListenerExecutionFailedException;

/** Why a message was not handled. What to do with each one is in docs/engineering/data-messaging.md. */
enum Failure {
    TRANSIENT,
    OF_THE_MESSAGE,
    UNREADABLE;

    /**
     * SQL states of a database that does not answer or cannot take more work now, or of a lock that
     * another transaction has: connection, resources, stopped by a person, system error, and conflicts.
     */
    private static final List<String> TRANSIENT_SQL_STATES = List.of("08", "53", "57", "58", "40", "55P03");

    /** An error that nobody knows is of the message. Otherwise, it would stop the ones behind it for ever. */
    static Failure of(Throwable error) {
        if (causes(error).anyMatch(UnreadableMessage.class::isInstance)) {
            return UNREADABLE;
        }
        return causes(error).anyMatch(Failure::isTransient) ? TRANSIENT : OF_THE_MESSAGE;
    }

    /**
     * The types of an error and the place in our code, without any text: the one of an exception can have
     * a part of the message.
     */
    static String describe(Throwable error) {
        var types = causes(error)
                .filter(cause -> !(cause instanceof ListenerExecutionFailedException))
                .map(cause -> cause instanceof UnreadableMessage
                        ? "unreadable message: " + cause.getMessage()
                        : cause.getClass().getName())
                .collect(Collectors.joining(", caused by "));
        return causes(error)
                .flatMap(cause -> Stream.of(cause.getStackTrace()))
                .filter(place -> place.getClassName().startsWith("com.butaca."))
                .findFirst()
                .map(place -> types + ", at " + place)
                .orElse(types);
    }

    private static boolean isTransient(Throwable cause) {
        return switch (cause) {
            case SQLTransientException _, SQLRecoverableException _ -> true;
            case SQLException e
            when e.getSQLState() != null -> TRANSIENT_SQL_STATES.stream().anyMatch(e.getSQLState()::startsWith);
            case SocketException _, SocketTimeoutException _, UnknownHostException _, HttpTimeoutException _ -> true;
            default -> false;
        };
    }

    private static Stream<Throwable> causes(Throwable error) {
        return Stream.iterate(error, Objects::nonNull, Throwable::getCause);
    }
}
