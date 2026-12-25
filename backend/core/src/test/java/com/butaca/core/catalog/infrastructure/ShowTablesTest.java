package com.butaca.core.catalog.infrastructure;

import static com.butaca.core.catalog.ShowJson.aShow;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.butaca.core.catalog.CatalogScenario;
import com.butaca.core.catalog.CatalogTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** What the database rejects even if the application is wrong. */
@CatalogTest
class ShowTablesTest {

    @Autowired
    private CatalogScenario scenario;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void twoRowsOfASectionCannotHaveTheSameLabel() throws Exception {
        var show = scenario.draft(aShow().numbered("Stalls", 4500, 1, 3));

        assertThatThrownBy(() -> jdbc.sql("""
                                INSERT INTO catalog.seat_row (section_id, position, label, seat_ids)
                                SELECT section_id, 2, label, ARRAY[uuidv7()]
                                FROM catalog.seat_row JOIN catalog.section ON id = section_id
                                WHERE show_id = ?
                                """).param(show).update()).hasMessageContaining("seat_row_section_label_key");
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "show_lowest_price_positive          | show    | lowest_price_minor_units = 0",
                "show_max_tickets_per_buyer_positive | show    | max_tickets_per_buyer = 0",
                "show_policy_version_positive        | show    | policy_version = 0",
                "show_sales_open_before_start        | show    | sales_open_at = starts_at",
                "section_position_positive           | section | position = 0",
                "section_price_positive              | section | price_minor_units = 0",
                "section_capacity_positive           | section | capacity = 0",
            })
    void rejectsImpossibleValues(String constraint, String table, String change) throws Exception {
        var show = scenario.draft(aShow());
        String key = table.equals("show") ? "id" : "show_id";

        assertThatThrownBy(() -> jdbc.sql("UPDATE catalog.%s SET %s WHERE %s = ?".formatted(table, change, key))
                        .param(show)
                        .update())
                .hasMessageContaining(constraint);
    }
}
