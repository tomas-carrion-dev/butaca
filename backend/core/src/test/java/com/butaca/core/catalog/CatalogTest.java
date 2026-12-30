package com.butaca.core.catalog;

import com.butaca.core.KafkaTest;
import com.butaca.core.PostgresTestConfiguration;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/** The whole application, with one context for every test that uses this annotation. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = "butaca.events.resubmission-interval=1h")
@AutoConfigureMockMvc
@KafkaTest
@Import({PostgresTestConfiguration.class, CatalogScenario.class, PublishedMessages.class})
public @interface CatalogTest {}
