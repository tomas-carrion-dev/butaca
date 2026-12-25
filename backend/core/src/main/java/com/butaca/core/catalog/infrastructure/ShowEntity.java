package com.butaca.core.catalog.infrastructure;

import com.butaca.core.catalog.application.NewShow;
import com.butaca.core.catalog.application.SalesPolicy;
import com.butaca.core.catalog.application.Section;
import com.butaca.core.catalog.application.Show;
import com.butaca.core.catalog.application.Shows.LockedShow;
import com.butaca.shared.Money;
import com.butaca.shared.OrganizerId;
import com.butaca.shared.ShowId;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@Entity
@Table(schema = "catalog", name = "show")
class ShowEntity {

    @Id
    private UUID id;

    private UUID organizerId;
    private String title;
    private String venue;
    private String searchText;
    private Instant startsAt;
    private Currency currency;
    private long lowestPriceMinorUnits;
    private Instant salesOpenAt;
    private int maxTicketsPerBuyer;
    private long policyVersion;
    private @Nullable Instant publishedAt;

    /** For Hibernate, which fills the fields. */
    protected ShowEntity() {}

    /** A draft. */
    ShowEntity(UUID id, OrganizerId organizer, NewShow show) {
        this.id = id;
        this.organizerId = organizer.value();
        this.title = show.title();
        this.venue = show.venue();
        this.searchText = SearchText.of(show);
        this.startsAt = show.startsAt();
        this.currency = show.prices().findFirst().orElseThrow().currency();
        this.lowestPriceMinorUnits =
                show.prices().mapToLong(Money::minorUnits).min().orElseThrow();
        changePolicy(show.salesPolicy());
    }

    void publish(Instant now) {
        publishedAt = now;
    }

    final void changePolicy(SalesPolicy policy) {
        salesOpenAt = policy.salesOpenAt();
        maxTicketsPerBuyer = policy.maxTicketsPerBuyer();
        policyVersion = policy.version();
    }

    LockedShow locked() {
        return new LockedShow(startsAt, salesPolicy(), publishedAt != null);
    }

    Show with(List<Section> sections) {
        return new Show(new ShowId(id), title, venue, startsAt, salesPolicy(), sections);
    }

    Money price(long minorUnits) {
        return new Money(minorUnits, currency);
    }

    private SalesPolicy salesPolicy() {
        return new SalesPolicy(policyVersion, salesOpenAt, maxTicketsPerBuyer);
    }
}
