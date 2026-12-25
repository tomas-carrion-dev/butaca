package com.butaca.core.catalog.infrastructure;

import com.butaca.contracts.MessageHeaders;
import com.butaca.contracts.Seat;
import com.butaca.contracts.catalog.GeneralAdmissionSection;
import com.butaca.contracts.catalog.NumberedSection;
import com.butaca.contracts.catalog.SalesPolicyChanged;
import com.butaca.contracts.catalog.ShowPublished;
import com.butaca.core.catalog.application.SalesPolicy;
import com.butaca.core.catalog.application.Section;
import com.butaca.core.catalog.application.Section.SeatRow;
import com.butaca.core.catalog.application.Show;
import com.butaca.core.catalog.application.ShowMessages;
import com.butaca.shared.ShowId;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
class PublishedShowMessages implements ShowMessages {

    private final ApplicationEventPublisher events;
    private final EntityManager entities;

    PublishedShowMessages(ApplicationEventPublisher events, EntityManager entities) {
        this.events = events;
        this.entities = entities;
    }

    @Override
    public void published(Show show) {
        var numbered = new ArrayList<NumberedSection>();
        var generalAdmission = new ArrayList<GeneralAdmissionSection>();
        for (Section section : show.sections()) {
            switch (section) {
                case Section.NumberedSection(var id, var name, var price, var rows) ->
                    numbered.add(new NumberedSection(id, name, price, seatsOf(rows)));
                case Section.GeneralAdmissionSection(var id, var name, var price, var capacity) ->
                    generalAdmission.add(new GeneralAdmissionSection(id, name, price, capacity));
            }
        }
        events.publishEvent(new ShowPublished(
                headers(),
                show.id(),
                show.title(),
                show.venue(),
                show.startsAt(),
                message(show.salesPolicy()),
                numbered,
                generalAdmission));
    }

    private static List<Seat> seatsOf(List<SeatRow> rows) {
        return rows.stream().flatMap(PublishedShowMessages::seatsOf).toList();
    }

    private static Stream<Seat> seatsOf(SeatRow row) {
        return IntStream.range(0, row.seats().size())
                .mapToObj(index -> new Seat(row.seats().get(index), row.label(), index + 1));
    }

    @Override
    public void policyChanged(ShowId show, SalesPolicy policy) {
        events.publishEvent(new SalesPolicyChanged(headers(), show, message(policy)));
    }

    private static com.butaca.contracts.catalog.SalesPolicy message(SalesPolicy policy) {
        return new com.butaca.contracts.catalog.SalesPolicy(
                policy.version(), policy.salesOpenAt(), policy.maxTicketsPerBuyer());
    }

    /** The correlation is the one of the request. Without a request, each message starts its own. */
    private MessageHeaders headers() {
        var row = (Tuple) entities.createNativeQuery(
                        "SELECT uuidv7() AS message_id, now() AS occurred_at, uuidv7() AS correlation_id", Tuple.class)
                .getSingleResult();
        String request = MDC.get("correlationId");
        return new MessageHeaders(
                row.get("message_id", UUID.class),
                row.get("occurred_at", Instant.class),
                request == null ? row.get("correlation_id", UUID.class) : UUID.fromString(request));
    }
}
