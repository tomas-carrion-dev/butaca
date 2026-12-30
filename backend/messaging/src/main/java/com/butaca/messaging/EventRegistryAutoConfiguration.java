package com.butaca.messaging;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Import;

/** Every service has an event registry, also before it uses Kafka. */
@AutoConfiguration
@Import({FailedMessagesJob.class, LogContextDecorator.class})
class EventRegistryAutoConfiguration {}
