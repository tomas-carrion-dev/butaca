package com.butaca.core;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/** For a context that sends or receives messages. Without this, what it publishes for Kafka does not leave. */
@Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
@TestPropertySource(properties = KafkaTestConfiguration.WITH_MESSAGING)
@Import(KafkaTestConfiguration.class)
public @interface KafkaTest {}
