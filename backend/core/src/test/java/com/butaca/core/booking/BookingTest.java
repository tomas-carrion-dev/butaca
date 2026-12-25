package com.butaca.core.booking;

import com.butaca.core.PostgresTestConfiguration;
import com.butaca.core.WithoutPayments;
import com.butaca.core.ticketing.TicketingScenario;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.filter.annotation.TypeExcludeFilters;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/**
 * The whole application except Payments, whose answers each test gives, with one context for every
 * test that uses this annotation. The expiry job only runs when a test asks for it, in small batches
 * that find each other more often.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {"butaca.booking.sweep-interval=1h", "butaca.booking.sweep-batch-size=10"})
@AutoConfigureMockMvc
@TypeExcludeFilters(WithoutPayments.class)
@Import({
    PostgresTestConfiguration.class,
    BookingScenario.class,
    OrderScenario.class,
    SentMessages.class,
    TicketingScenario.class
})
public @interface BookingTest {}
