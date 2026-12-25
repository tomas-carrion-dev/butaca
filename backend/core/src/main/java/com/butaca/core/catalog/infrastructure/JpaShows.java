package com.butaca.core.catalog.infrastructure;

import com.butaca.core.catalog.application.NewShow;
import com.butaca.core.catalog.application.NewShow.NewSeatRow;
import com.butaca.core.catalog.application.SalesPolicy;
import com.butaca.core.catalog.application.Show;
import com.butaca.core.catalog.application.ShowSummary;
import com.butaca.core.catalog.application.Shows;
import com.butaca.shared.Money;
import com.butaca.shared.OrganizerId;
import com.butaca.shared.ShowId;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaShows implements Shows {

    private final ShowRepository repository;
    private final EntityManager entities;

    JpaShows(ShowRepository repository, EntityManager entities) {
        this.repository = repository;
        this.entities = entities;
    }

    /** With persist, because the ids are already set and the repository would look for them first. */
    @Override
    public Show createDraft(OrganizerId organizer, NewShow newShow) {
        var newIds = repository.newIds(idsOf(newShow)).iterator();
        var show = new ShowEntity(newIds.next(), organizer, newShow);
        var sections = new ArrayList<SectionEntity>();
        newShow.numberedSections()
                .forEach(section -> sections.add(new SectionEntity(show, sections.size() + 1, section, newIds::next)));
        newShow.generalAdmissionSections()
                .forEach(section -> sections.add(new SectionEntity(show, sections.size() + 1, section, newIds::next)));
        entities.persist(show);
        sections.forEach(entities::persist);
        return withSections(show, sections);
    }

    /** One for the show, one for each section and one for each seat. */
    private static int idsOf(NewShow show) {
        int seats = show.numberedSections().stream()
                .flatMap(section -> section.rows().stream())
                .mapToInt(NewSeatRow::seatCount)
                .sum();
        return 1 + Math.toIntExact(show.prices().count()) + seats;
    }

    @Override
    public Optional<LockedShow> lock(ShowId id, OrganizerId organizer) {
        return repository.findByIdAndOrganizerId(id.value(), organizer.value()).map(ShowEntity::locked);
    }

    @Override
    public Show publish(ShowId id) {
        var show = locked(id);
        show.publish(repository.now());
        return withSections(show, repository.findSections(id.value()));
    }

    @Override
    public void changePolicy(ShowId id, SalesPolicy policy) {
        locked(id).changePolicy(policy);
    }

    /** Hibernate already has it, so this sends no query. */
    private ShowEntity locked(ShowId id) {
        return entities.getReference(ShowEntity.class, id.value());
    }

    @Override
    public Optional<Show> findPublished(ShowId id) {
        return repository
                .findByIdAndPublishedAtIsNotNull(id.value())
                .map(show -> withSections(show, repository.findSections(id.value())));
    }

    private static Show withSections(ShowEntity show, List<SectionEntity> sections) {
        return show.with(sections.stream().map(SectionEntity::toSection).toList());
    }

    @Override
    public List<ShowSummary> findUpcoming(Search search) {
        var pattern = search.text() == null ? null : SearchText.patternOf(search.text());
        var after = search.after();
        var query = entities.createNativeQuery(
                        """
                        SELECT id, title, venue, starts_at, sales_open_at, lowest_price_minor_units, currency
                        FROM catalog.show
                        WHERE published_at IS NOT NULL AND starts_at > now() %s %s
                        ORDER BY starts_at, id
                        LIMIT :limit
                        """.formatted(
                                        pattern == null ? "" : "AND search_text LIKE :pattern",
                                        after == null ? "" : "AND (starts_at, id) > (:startsAt, :id)"),
                        Tuple.class)
                .setParameter("limit", search.limit());
        if (pattern != null) {
            query.setParameter("pattern", pattern);
        }
        if (after != null) {
            query.setParameter("startsAt", after.startsAt())
                    .setParameter("id", after.id().value());
        }
        List<?> rows = query.getResultList();
        return rows.stream().map(Tuple.class::cast).map(JpaShows::summary).toList();
    }

    private static ShowSummary summary(Tuple row) {
        return new ShowSummary(
                new ShowId(row.get("id", UUID.class)),
                row.get("title", String.class),
                row.get("venue", String.class),
                row.get("starts_at", Instant.class),
                row.get("sales_open_at", Instant.class),
                new Money(
                        row.get("lowest_price_minor_units", Long.class),
                        Currency.getInstance(row.get("currency", String.class))));
    }

    @Override
    public boolean isEmpty() {
        return repository.isEmpty();
    }
}
