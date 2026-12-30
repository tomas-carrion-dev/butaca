package com.butaca.core.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.programs.ModuleDatabases;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.jdbc.support.SqlArrayValue;

/**
 * Recalculates the invariants of {@code docs/architecture/invariants.md} from the data, with every
 * {@link InvariantRule}. What the provider says is in {@link LedgerCheck}.
 */
public final class Invariants {

    private static final int SHOWN_ROWS = 20;

    private final ModuleDatabases databases;

    /** The rules that need a module that is not in these databases are left out. */
    public Invariants(ModuleDatabases databases) {
        this.databases = databases;
    }

    /** A rule that does not hold, with the rows that prove it. */
    record Violation(InvariantRule rule, List<Map<String, Object>> rows) {

        @Override
        public String toString() {
            return rows.stream()
                    .limit(SHOWN_ROWS)
                    .map(Map::toString)
                    .collect(Collectors.joining(
                            "\n  ", rule.ruleName() + " found " + rows.size() + " wrong rows:\n  ", "\n"));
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
        return run(InvariantRule::holdsAlways, shows);
    }

    /** Of all the rules. */
    List<Violation> brokenOnceSettled(List<CheckedShow> shows) {
        return run(_ -> true, shows);
    }

    private List<Violation> run(Predicate<InvariantRule> which, List<CheckedShow> shows) {
        return Arrays.stream(InvariantRule.values())
                .filter(which)
                .filter(rule -> rule.needsOnly(databases.modules()))
                .map(rule -> new Violation(rule, rule.wrongRows(databases, shows)))
                .filter(violation -> !violation.rows().isEmpty())
                .toList();
    }

    /** For {@code = ANY(...)}. */
    static SqlArrayValue uuids(Stream<UUID> ids) {
        return new SqlArrayValue("uuid", ids.toArray());
    }
}
