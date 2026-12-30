package com.butaca.core.catalog.infrastructure;

import static com.butaca.core.catalog.CatalogScenario.json;
import static com.butaca.core.programs.ButacaModule.BOOKING;
import static com.butaca.core.programs.ButacaModule.CATALOG;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.butaca.core.KafkaTest;
import com.butaca.core.PostgresTestConfiguration;
import com.butaca.core.catalog.CatalogScenario;
import com.butaca.core.catalog.CatalogTest;
import com.butaca.core.programs.ButacaModule;
import com.butaca.core.programs.ModuleDatabases;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;

class SampleShowsTest {

    @Nested
    @SpringBootTest(properties = "butaca.catalog.sample-data=true")
    @AutoConfigureMockMvc
    @KafkaTest
    @Import({PostgresTestConfiguration.class, CatalogScenario.class})
    class WithSampleData {

        @Autowired
        private SampleShows sampleShows;

        @Autowired
        private CatalogScenario scenario;

        @Autowired
        private ModuleDatabases databases;

        @Test
        void publishesThemOnceWithTheCasesThatTheSiteShows() throws Exception {
            long shows = count(CATALOG, "SELECT count(*) FROM catalog.show WHERE published_at IS NOT NULL");

            // What the next start does
            sampleShows.run(new DefaultApplicationArguments());

            assertThat(count(CATALOG, "SELECT count(*) FROM catalog.show")).isEqualTo(shows);
            var page = json(scenario.send(get("/api/v1/shows")));
            assertThat(page.at("/items")).hasSize(20);
            assertThat(page.has("nextCursor")).isTrue();
            assertThat(json(scenario.send(get("/api/v1/shows?limit=100")))
                            .at("/items")
                            .findValuesAsString("salesOpenAt"))
                    .anyMatch(opening -> Instant.parse(opening).isAfter(Instant.now()));
            assertThat(count(CATALOG, "SELECT count(*) FROM catalog.section WHERE capacity = 1"))
                    .isOne();
            await().atMost(Duration.ofSeconds(20))
                    .untilAsserted(() -> assertThat(count(BOOKING, "SELECT count(*) FROM booking.show"))
                            .isEqualTo(shows));
        }

        private long count(ButacaModule module, String sql) {
            return databases.of(module).sql(sql).query(Long.class).single();
        }
    }

    @Nested
    @CatalogTest
    class ByDefault {

        @Autowired
        private ApplicationContext application;

        @Test
        void createsNothing() {
            assertThat(application.getBeanNamesForType(SampleShows.class)).isEmpty();
        }
    }
}
