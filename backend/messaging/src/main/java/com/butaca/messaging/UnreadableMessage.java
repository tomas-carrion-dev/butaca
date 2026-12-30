package com.butaca.messaging;

/**
 * No attempt can read this message. It carries only the name of the error, never the text of the original
 * exception, which can have a part of the message.
 */
final class UnreadableMessage extends RuntimeException {

    UnreadableMessage(String error) {
        super(error);
    }
}
