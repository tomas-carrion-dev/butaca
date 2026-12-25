package com.butaca.core.payments;

import com.butaca.core.PostgresTestConfiguration;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * The whole application against the real simulator, with one context for every test that uses this
 * annotation. The reconciliation only runs when a test asks for it. The dispatch margin is long, so a
 * slow computer does not change the result of a test.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(
        properties = {
            "butaca.payments.read-timeout=1s",
            "butaca.payments.dispatch-margin=10s",
            "butaca.payments.max-concurrent-calls=" + PaymentsTest.MAX_CONCURRENT_CALLS,
            "butaca.payments.reconciliation-interval=1h"
        })
@Import({PostgresTestConfiguration.class, SimulatorConfiguration.class, PaymentsScenario.class, ReceivedResults.class})
public @interface PaymentsTest {

    int MAX_CONCURRENT_CALLS = 4;
}
