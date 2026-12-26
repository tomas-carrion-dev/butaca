package com.butaca.core.catalog.infrastructure.http;

import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.OpenApiSnapshot;
import com.butaca.core.catalog.infrastructure.http.ShowDetails.SalesPolicyDetails;
import com.butaca.core.catalog.infrastructure.http.ShowDetails.SeatRow;
import com.butaca.core.catalog.infrastructure.http.ShowDetails.SectionDetails;
import com.butaca.core.catalog.infrastructure.http.ShowDetails.SectionKind;
import com.butaca.core.catalog.infrastructure.http.ShowDetails.ShowSeat;
import com.butaca.core.catalog.infrastructure.http.ShowPage.ShowSummary;
import com.butaca.shared.Money;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The snapshot comes from the types. This checks that Jackson writes them the same way. */
@JsonTest
class ShowJsonTest {

    private static final UUID ID = new UUID(0, 1);
    private static final Instant DATE = Instant.parse("2027-03-20T21:00:00Z");
    private static final Money PRICE = new Money(4500, Currency.getInstance("EUR"));

    private final OpenApiSnapshot snapshot = new OpenApiSnapshot();

    @Autowired
    private JsonMapper json;

    @Test
    void writesAPageAsTheSnapshotSays() {
        var show = new ShowSummary(ID, "Example Show", "Example Hall", DATE, DATE, PRICE);

        JsonNode middle = json.valueToTree(new ShowPage(List.of(show), "next"));
        JsonNode last = json.valueToTree(new ShowPage(List.of(show), null));

        snapshot.assertDescribes("ShowPage", middle);
        snapshot.assertDescribes("ShowPage", last);
        assertThat(middle.has("nextCursor")).isTrue();
        assertThat(last.has("nextCursor")).isFalse();
    }

    @Test
    void writesAShowAsTheSnapshotSays() {
        var rows = List.of(new SeatRow("A", List.of(new ShowSeat(ID, 1))));
        var show = new ShowDetails(
                ID,
                "Example Show",
                "Example Hall",
                DATE,
                new SalesPolicyDetails(DATE, 4),
                List.of(
                        new SectionDetails(ID, "Stalls", SectionKind.NUMBERED, PRICE, 1, rows),
                        new SectionDetails(ID, "Floor", SectionKind.GENERAL_ADMISSION, PRICE, 500, List.of())));

        JsonNode written = json.valueToTree(show);

        snapshot.assertDescribes("ShowDetails", written);
        assertThat(written.at("/startsAt").asString()).isEqualTo("2027-03-20T21:00:00Z");
        assertThat(written.at("/sections/0/price/currency").asString()).isEqualTo("EUR");
    }
}
