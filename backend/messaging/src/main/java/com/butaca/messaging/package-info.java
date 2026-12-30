/**
 * Sends and receives the messages between services without losing them. A service declares what it sends
 * with {@link com.butaca.messaging.OutgoingMessages} and what it receives with {@link
 * com.butaca.messaging.IncomingMessages}. Without any of them, nothing here connects to Kafka.
 */
@NullMarked
package com.butaca.messaging;

import org.jspecify.annotations.NullMarked;
