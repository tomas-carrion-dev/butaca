package com.butaca.core.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.SqlArrayValue;

/**
 * Recalculates the invariants of {@code docs/architecture/invariants.md} from the data, with the queries of
 * {@code src/test/resources/invariants}. What the provider says is in {@link LedgerCheck}.
 */
public final class Invariants {

    /** The ones that a test runs for real. The queries that need another one are left out. */
    public enum Module {
        BOOKING,
        PAYMENTS,
        TICKETING
    }

    private static final int SHOWN_ROWS = 20;

    private final JdbcClient jdbc;
    private final Set<Module> modules;

    private Invariants(JdbcClient jdbc, Set<Module> modules) {
        this.jdbc = jdbc;
        this.modules = modules;
    }

    public static Invariants of(JdbcClient jdbc, Module... modules) {
        return new Invariants(jdbc, Set.of(modules));
    }

    /** A rule that does not hold, with the rows that prove it. */
    record Violation(InvariantQuery query, List<Map<String, Object>> rows) {

        @Override
        public String toString() {
            return rows.stream()
                    .limit(SHOWN_ROWS)
                    .map(Map::toString)
                    .collect(Collectors.joining(
                            "\n  ", query.fileName() + " found " + rows.size() + " wrong rows:\n  ", "\n"));
        }
    }

    /** At any moment, also in the middle of a purchase. */
    public void assertHold(CheckedShow... shows) {
        assertThat(broken(List.of(shows))).isEmpty();
    }

    /** When nothing is on its way. */
    public void assertHoldOnceSettled(CheckedShow... shows) {
        assertThat(brokenOnceSettled(List.of(shows))).isEmpty();
    }

    List<Violation> broken(List<CheckedShow> shows) {
        return run(InvariantQuery::holdsAlways, shows);
    }

    /** Of all the queries. */
    List<Violation> brokenOnceSettled(List<CheckedShow> shows) {
        return run(_ -> true, shows);
    }

    private List<Violation> run(Predicate<InvariantQuery> which, List<CheckedShow> shows) {
        return Arrays.stream(InvariantQuery.values())
                .filter(which)
                .filter(query -> query.needsOnly(modules))
                .map(query -> new Violation(query, query.wrongRows(jdbc, shows)))
                .filter(violation -> !violation.rows().isEmpty())
                .toList();
    }

    /** For {@code = ANY(...)}. */
    static SqlArrayValue uuids(Stream<UUID> ids) {
        return new SqlArrayValue("uuid", ids.toArray());
    }
}
